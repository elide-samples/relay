use rusqlite::{OptionalExtension, Transaction, params};
use serde_json::json;

use super::{Fail, Result, checked_kind, checked_name, ids, invalid, messages, quiet, users};
use crate::seam::Status;
use crate::wire::{Envelope, Room, User};

const PICTURES: &[&str] = &["leaf", "trio", "hill", "door", "stripes", "fan"];

pub(super) fn list(tx: &Transaction, token: Option<String>) -> Result<Envelope> {
  let user = users::authenticate(tx, token)?;

  let pins: Vec<String> = tx
    .prepare(
      "SELECT r.pin FROM rooms r JOIN members m ON m.pin = r.pin AND m.user_id = ?1
       ORDER BY r.activity_at DESC, r.pin",
    )?
    .query_map([user.id], |row| row.get(0))?
    .collect::<rusqlite::Result<_>>()?;
  let rooms = pins
    .iter()
    .map(|pin| room(tx, pin, user.id))
    .collect::<Result<Vec<_>>>()?;
  Ok(quiet(json!({ "user": user, "rooms": rooms })))
}

pub(super) fn create(tx: &Transaction, token: Option<String>, name: &str, picture: Option<&str>, now: i64) -> Result<Envelope> {
  let user = users::authenticate(tx, token)?;
  let name = checked_name(name, 32)?;
  let picture = checked_kind(picture, PICTURES, "picture")?;
  let pin = insert_room(tx, &name, user.id, &picture, now)?;
  add_member(tx, &pin, user.id, now)?;
  Ok(quiet(json!({ "room": room(tx, &pin, user.id)? })))
}

fn insert_room(tx: &Transaction, name: &str, owner: i64, picture: &str, now: i64) -> Result<String> {
  let count: i64 = tx.query_row("SELECT count(*) FROM rooms", [], |row| row.get(0))?;
  if count >= i64::from(ids::PIN_COUNT) {
    return Err(Fail(Status::FULL.0, "every pin is taken".into()));
  }

  let pin = ids::free_pin(tx)?;
  tx.execute(
    "INSERT INTO rooms(pin, name, owner_id, created_at, last_seq, activity_at, picture) VALUES (?1, ?2, ?3, ?4, 0, ?4, ?5)",
    params![pin, name, owner, now, picture],
  )?;
  Ok(pin)
}

pub(super) fn machine_start(tx: &Transaction, now: i64) -> Result<Envelope> {
  // The server holds the directory lock; no live machine sessions can own these memberships.
  tx.execute("DELETE FROM members WHERE (pin, user_id) IN (SELECT pin, user_id FROM machine_agents)", [])?;
  let (pin, name) = ensure_machine_room(tx, now)?;
  Ok(quiet(json!({ "pin": pin, "name": name })))
}

fn ensure_machine_room(tx: &Transaction, now: i64) -> Result<(String, String)> {
  let existing = tx
    .query_row(
      "SELECT r.pin, r.name FROM machine_room m JOIN rooms r ON r.pin = m.pin WHERE m.singleton = 1",
      [],
      |row| Ok((row.get(0)?, row.get(1)?)),
    )
    .optional()?;
  if let Some(room) = existing {
    return Ok(room);
  }

  // The schema requires an owner. Its credential stays private and it is not a participant.
  const NAME: &str = "Machine Room";
  let (owner, _) = users::new_user(tx, NAME, None, now)?;
  let pin = insert_room(tx, NAME, owner.id, PICTURES[0], now)?;
  tx.execute("INSERT INTO machine_room(singleton, pin) VALUES (1, ?1)", [&pin])?;
  Ok((pin, NAME.to_owned()))
}

pub(super) fn machine_join(tx: &Transaction, name: &str, now: i64) -> Result<Envelope> {
  let (pin, _) = ensure_machine_room(tx, now)?;
  let (user, token) = users::new_user(tx, name, None, now)?;
  add_member(tx, &pin, user.id, now)?;
  tx.execute("INSERT INTO machine_agents(pin, user_id) VALUES (?1, ?2)", params![pin, user.id])?;
  let reply = json!({ "pin": pin, "user": user, "token": token });
  joined(tx, &pin, &user, reply)
}

pub(super) fn join(tx: &Transaction, token: Option<String>, pin: &str, now: i64) -> Result<Envelope> {
  let user = users::authenticate(tx, token)?;
  if !ids::valid_pin(pin) {
    return Err(invalid("the pin must be four digits"));
  }

  let added = add_member(tx, pin, user.id, now)?;
  let reply = json!({ "room": room(tx, pin, user.id)? });
  if added {
    joined(tx, pin, &user, reply)
  } else {
    Ok(quiet(reply))
  }
}

fn add_member(tx: &Transaction, pin: &str, user_id: i64, now: i64) -> Result<bool> {
  let added = tx.execute(
    "INSERT INTO members(pin, user_id, joined_at, read_seq)
     SELECT pin, ?2, ?3, last_seq FROM rooms WHERE pin = ?1
     ON CONFLICT(pin, user_id) DO NOTHING",
    params![pin, user_id, now],
  )?;

  Ok(added != 0)
}

fn joined(tx: &Transaction, pin: &str, user: &User, reply: serde_json::Value) -> Result<Envelope> {
  let notify = others(tx, pin, user.id)?;
  let event = json!({ "type": "joined", "pin": pin, "user": user, "members": notify.len() + 1 });
  Ok(Envelope {
    reply,
    notify,
    event: Some(event),
  })
}

pub(super) fn leave(tx: &Transaction, token: Option<String>, pin: &str) -> Result<Envelope> {
  let user = users::authenticate(tx, token)?;
  if member(tx, pin, user.id)? == user.id {
    return Err(Fail(
      Status::FORBIDDEN.0,
      "the owner cannot leave their own room".into(),
    ));
  }

  tx.execute(
    "DELETE FROM members WHERE pin = ?1 AND user_id = ?2",
    params![pin, user.id],
  )?;

  let notify = others(tx, pin, user.id)?;
  let members = notify.len();
  let event = json!({ "type": "left", "pin": pin, "user": user, "members": members });
  Ok(Envelope {
    reply: json!({}),
    notify,
    event: Some(event),
  })
}

pub(super) fn delete(tx: &Transaction, token: Option<String>, pin: &str) -> Result<Envelope> {
  let user = users::authenticate(tx, token)?;
  if member(tx, pin, user.id)? != user.id {
    return Err(Fail(Status::FORBIDDEN.0, "only the owner can delete a room".into()));
  }

  let notify = others(tx, pin, user.id)?;
  tx.execute("DELETE FROM rooms WHERE pin = ?1", [pin])?;

  Ok(Envelope {
    reply: json!({}),
    notify,
    event: Some(json!({ "type": "deleted", "pin": pin })),
  })
}

/// Returns the owner's id. Non-members get NOT_FOUND, the same as for a room that doesn't exist.
pub(super) fn member(tx: &Transaction, pin: &str, user_id: i64) -> Result<i64> {
  tx.query_row(
    "SELECT r.owner_id FROM rooms r JOIN members m ON m.pin = r.pin AND m.user_id = ?2 WHERE r.pin = ?1",
    params![pin, user_id],
    |row| row.get(0),
  )
  .optional()?
  .ok_or_else(|| no_room(pin))
}

pub(super) fn others(tx: &Transaction, pin: &str, user_id: i64) -> Result<Vec<i64>> {
  Ok(
    tx.prepare("SELECT user_id FROM members WHERE pin = ?1 AND user_id != ?2 ORDER BY user_id")?
      .query_map(params![pin, user_id], |row| row.get(0))?
      .collect::<rusqlite::Result<_>>()?,
  )
}

fn room(tx: &Transaction, pin: &str, user_id: i64) -> Result<Room> {
  let mut room = tx
    .query_row(
      "SELECT r.name, r.picture, r.owner_id = ?2, r.last_seq, r.activity_at, m.read_seq,
              (SELECT count(*) FROM members WHERE pin = r.pin)
       FROM rooms r JOIN members m ON m.pin = r.pin AND m.user_id = ?2 WHERE r.pin = ?1",
      params![pin, user_id],
      |row| {
        Ok(Room {
          pin: pin.to_owned(),
          name: row.get(0)?,
          picture: row.get(1)?,
          owner: row.get(2)?,
          last_seq: row.get(3)?,
          activity_at: row.get(4)?,
          read_seq: row.get(5)?,
          members: row.get(6)?,
          last: None,
        })
      },
    )
    .optional()?
    .ok_or_else(|| no_room(pin))?;

  if room.last_seq > 0 {
    room.last = Some(messages::message(tx, pin, room.last_seq)?);
  }
  Ok(room)
}

fn no_room(pin: &str) -> Fail {
  Fail(Status::NOT_FOUND.0, format!("no room has pin {pin}"))
}
