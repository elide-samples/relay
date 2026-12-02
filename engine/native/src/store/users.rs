use rusqlite::{OptionalExtension, Transaction, params};
use serde_json::json;

use super::{Fail, Result, checked_kind, checked_name, ids::random_hex, quiet};
use crate::seam::Status;
use crate::wire::{Envelope, User};

const PORTRAITS: &[&str] = &["gem", "moon", "ring", "bloom", "pair", "arch"];

pub(super) fn register(tx: &Transaction, name: &str, portrait: Option<&str>, now: i64) -> Result<Envelope> {
  let (user, token) = new_user(tx, name, portrait, now)?;
  Ok(quiet(json!({ "token": token, "user": user })))
}

pub(super) fn new_user(tx: &Transaction, name: &str, portrait: Option<&str>, now: i64) -> Result<(User, String)> {
  let name = checked_name(name, 24)?;
  let portrait = checked_kind(portrait, PORTRAITS, "portrait")?;

  let token = random_hex()?;
  tx.execute(
    "INSERT INTO users(token, name, created_at, portrait) VALUES (?1, ?2, ?3, ?4)",
    params![token, name, now, portrait],
  )?;

  let user = User {
    id: tx.last_insert_rowid(),
    name,
    portrait,
  };
  Ok((user, token))
}

pub(super) fn profile(tx: &Transaction, token: Option<String>, name: Option<String>, portrait: Option<String>) -> Result<Envelope> {
  let mut user = authenticate(tx, token)?;
  if let Some(name) = name {
    user.name = checked_name(&name, 24)?;
  }
  if let Some(portrait) = portrait {
    user.portrait = checked_kind(Some(&portrait), PORTRAITS, "portrait")?;
  }

  tx.execute(
    "UPDATE users SET name = ?2, portrait = ?3 WHERE id = ?1",
    params![user.id, user.name, user.portrait],
  )?;

  let notify: Vec<i64> = tx
    .prepare(
      "SELECT DISTINCT o.user_id FROM members m JOIN members o ON o.pin = m.pin
       WHERE m.user_id = ?1 AND o.user_id != ?1 ORDER BY o.user_id",
    )?
    .query_map([user.id], |row| row.get(0))?
    .collect::<rusqlite::Result<_>>()?;

  let event = (!notify.is_empty()).then(|| json!({ "type": "profile", "user": user }));
  Ok(Envelope {
    reply: json!({ "user": user }),
    notify,
    event,
  })
}

pub(super) fn authenticate(tx: &Transaction, token: Option<String>) -> Result<User> {
  let unknown = || Fail(Status::UNAUTHORIZED.0, "the token is not known".into());
  let token = token.ok_or_else(unknown)?;

  tx.query_row(
    "SELECT id, name, portrait FROM users WHERE token = ?1",
    [token],
    |row| {
      Ok(User {
        id: row.get(0)?,
        name: row.get(1)?,
        portrait: row.get(2)?,
      })
    },
  )
  .optional()?
  .ok_or_else(unknown)
}
