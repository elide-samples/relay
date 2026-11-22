use rusqlite::{OptionalExtension, Transaction, params};
use serde_json::json;

use super::{Fail, Result, checked_kind, checked_name, ids, invalid, messages, quiet, users::authenticate};
use crate::seam::Status;
use crate::wire::{Envelope, Room};

const PICTURES: &[&str] = &["leaf", "trio", "hill", "door", "stripes", "fan"];

pub(super) fn list(tx: &Transaction, token: Option<String>) -> Result<Envelope> {
  let user = authenticate(tx, token)?;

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
  let user = authenticate(tx, token)?;
  let name = checked_name(name, 32)?;
  let picture = checked_kind(picture, PICTURES, "picture")?;

  let count: i64 = tx.query_row("SELECT count(*) FROM rooms", [], |row| row.get(0))?;
  if count >= i64::from(ids::PIN_COUNT) {
    return Err(Fail(Status::FULL.0, "every pin is taken".into()));
  }

  let pin = ids::free_pin(tx)?;
  tx.execute(
    "INSERT INTO rooms(pin, name, owner_id, created_at, last_seq, activity_at, picture) VALUES (?1, ?2, ?3, ?4, 0, ?4, ?5)",
    params![pin, name, user.id, now, picture],
  )?;
  tx.execute(
    "INSERT INTO members(pin, user_id, joined_at, read_seq) VALUES (?1, ?2, ?3, 0)",
    params![pin, user.id, now],
  )?;

  Ok(quiet(json!({ "room": room(tx, &pin, user.id)? })))
}

pub(super) fn join(tx: &Transaction, token: Option<String>, pin: &str, now: i64) -> Result<Envelope> {
  let user = authenticate(tx, token)?;
  if !ids::valid_pin(pin) {
    return Err(invalid("the pin must be four digits"));
  }

  let last_seq: i64 = tx
    .query_row("SELECT last_seq FROM rooms WHERE pin = ?1", [pin], |row| row.get(0))
    .optional()?
    .ok_or_else(|| no_room(pin))?;
  let added = tx.execute(
    "INSERT OR IGNORE INTO members(pin, user_id, joined_at, read_seq) VALUES (?1, ?2, ?3, ?4)",
    params![pin, user.id, now, last_seq],
  )?;

  let room = room(tx, pin, user.id)?;
  if added == 0 {
    return Ok(quiet(json!({ "room": room })));
  }

  let event = json!({ "type": "joined", "pin": pin, "user": user, "members": room.members });
  Ok(Envelope {
    reply: json!({ "room": room }),
    notify: others(tx, pin, user.id)?,
    event: Some(event),
  })
}

pub(super) fn leave(tx: &Transaction, token: Option<String>, pin: &str) -> Result<Envelope> {
  let user = authenticate(tx, token)?;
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
  let user = authenticate(tx, token)?;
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
