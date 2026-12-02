//! Each request gets a single SQLite transaction.
mod ids;
mod messages;
mod photos;
mod rooms;
mod stats;
mod users;

use std::path::Path;
use std::sync::Mutex;

use rusqlite::{Connection, Transaction, TransactionBehavior, params};
use serde_json::{Value, json};

use crate::seam::Status;
use crate::wire::{Envelope, MediaMeta, Request};

const SCHEMA: &str = include_str!("store/schema.sql");

const MIGRATIONS: &[(&str, &str, &str)] = &[
  ("users", "portrait", "TEXT NOT NULL DEFAULT 'gem'"),
  ("rooms", "picture", "TEXT NOT NULL DEFAULT 'leaf'"),
];

pub enum Outcome {
  Json(Vec<u8>),
  Image(i32, Vec<u8>),
  Error(i32, String),
}

#[derive(Debug)]
struct Fail(i32, String);

impl From<rusqlite::Error> for Fail {
  fn from(error: rusqlite::Error) -> Fail {
    Fail(Status::FAILED.0, format!("the store failed: {error}"))
  }
}

fn invalid(reason: impl Into<String>) -> Fail {
  Fail(Status::INVALID.0, reason.into())
}

type Result<T, E = Fail> = std::result::Result<T, E>;

fn quiet(reply: Value) -> Envelope {
  Envelope {
    reply,
    notify: Vec::new(),
    event: None,
  }
}

pub struct Store {
  db: Mutex<Connection>,
}

impl Store {
  pub fn open(dir: &Path) -> Result<Store, String> {
    std::fs::create_dir_all(dir).map_err(|e| format!("cannot create {}: {e}", dir.display()))?;
    let path = dir.join("relay.db");
    let db = Connection::open(&path).map_err(|e| format!("cannot open {}: {e}", path.display()))?;

    db.execute_batch(SCHEMA)
      .map_err(|e| format!("cannot prepare {}: {e}", path.display()))?;
    migrate(&db).map_err(|e| format!("cannot migrate {}: {e}", path.display()))?;

    Ok(Store { db: Mutex::new(db) })
  }

  pub fn request(&self, body: &[u8], now_ms: i64) -> Outcome {
    let request = match serde_json::from_slice::<Request>(body) {
      Ok(request) => request,
      Err(e) => return Outcome::Error(Status::INVALID.0, format!("the request is not valid JSON: {e}")),
    };

    match request {
      Request::Register { name, portrait } => self.command(|tx| users::register(tx, &name, portrait.as_deref(), now_ms)),
      Request::Profile { token, name, portrait } => self.command(|tx| users::profile(tx, token, name, portrait)),
      Request::Whoami { token } => self.command(|tx| Ok(quiet(json!({ "user": users::authenticate(tx, token)? })))),

      // Reserve the writer before looking up the singleton, including across open Store handles.
      Request::MachineStart {} => json(self.transaction(TransactionBehavior::Immediate, |tx| rooms::machine_start(tx, now_ms))),
      Request::MachineJoin { name } => json(self.transaction(TransactionBehavior::Immediate, |tx| {
        rooms::machine_join(tx, &name, now_ms)
      })),
      Request::Rooms { token } => self.command(|tx| rooms::list(tx, token)),
      Request::Create { token, name, picture } => self.command(|tx| rooms::create(tx, token, &name, picture.as_deref(), now_ms)),
      Request::Join { token, pin } => self.command(|tx| rooms::join(tx, token, &pin, now_ms)),
      Request::Leave { token, pin } => self.command(|tx| rooms::leave(tx, token, &pin)),
      Request::Delete { token, pin } => self.command(|tx| rooms::delete(tx, token, &pin)),

      Request::Messages { token, pin, before, limit } => self.command(|tx| messages::history(tx, token, &pin, before, limit)),
      Request::Post { token, pin, text } => self.command(|tx| messages::send(tx, token, &pin, &text, now_ms)),
      Request::Read { token, pin, seq } => self.command(|tx| messages::mark_read(tx, token, &pin, seq)),
      Request::Media { token, id } => match self.transaction(TransactionBehavior::Deferred, |tx| photos::load(tx, token, &id)) {
        Ok((content, bytes)) => Outcome::Image(content, bytes),
        Err(Fail(status, reason)) => Outcome::Error(status, reason),
      },
      Request::Stats {} => self.command(|tx| Ok(quiet(json!(stats::totals(tx)?)))),
    }
  }

  pub fn put_media(&self, meta: &[u8], image: &[u8], now_ms: i64) -> Outcome {
    let meta = match serde_json::from_slice::<MediaMeta>(meta) {
      Ok(meta) => meta,
      Err(e) => return Outcome::Error(Status::INVALID.0, format!("the request is not valid JSON: {e}")),
    };

    self.command(|tx| photos::upload(tx, meta, image, now_ms))
  }

  fn command(&self, work: impl FnOnce(&Transaction) -> Result<Envelope>) -> Outcome {
    json(self.transaction(TransactionBehavior::Deferred, work))
  }

  fn transaction<T>(&self, behavior: TransactionBehavior, work: impl FnOnce(&Transaction) -> Result<T>) -> Result<T> {
    // A poisoned lock is fine to reuse. The request that panicked had its transaction rolled back.
    let mut db = self.db.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let tx = db.transaction_with_behavior(behavior)?;
    let value = work(&tx)?;
    tx.commit()?;
    Ok(value)
  }
}

fn migrate(db: &Connection) -> rusqlite::Result<()> {
  for (table, column, definition) in MIGRATIONS {
    let present: bool = db.query_row(
      "SELECT count(*) > 0 FROM pragma_table_info(?1) WHERE name = ?2",
      params![table, column],
      |row| row.get(0),
    )?;

    if !present {
      db.execute_batch(&format!("ALTER TABLE {table} ADD COLUMN {column} {definition}"))?;
    }
  }

  Ok(())
}

fn json(result: Result<Envelope>) -> Outcome {
  match result {
    Ok(envelope) => match serde_json::to_vec(&envelope) {
      Ok(bytes) => Outcome::Json(bytes),
      Err(e) => Outcome::Error(Status::FAILED.0, format!("the reply could not be written: {e}")),
    },
    Err(Fail(status, reason)) => Outcome::Error(status, reason),
  }
}

fn checked_name(name: &str, max: usize) -> Result<String> {
  let name = name.trim();
  if !(1..=max).contains(&name.chars().count()) {
    return Err(invalid(format!("the name must be 1 to {max} characters")));
  }
  if name.chars().any(char::is_control) {
    return Err(invalid("the name may not contain control characters"));
  }

  Ok(name.to_string())
}

fn checked_kind(value: Option<&str>, allowed: &[&str], what: &str) -> Result<String> {
  match value {
    None => Ok(allowed[0].to_string()),
    Some(kind) if allowed.contains(&kind) => Ok(kind.to_string()),
    Some(kind) => Err(invalid(format!(
      "{kind} is not a valid {what}, expected one of {}",
      allowed.join(", ")
    ))),
  }
}

#[cfg(test)]
mod tests;
