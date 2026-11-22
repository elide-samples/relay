use rusqlite::{Transaction, params};
use serde_json::json;

use super::{Result, invalid, quiet, rooms::{member, others}, stats::bump, users::authenticate};
use crate::wire::{Envelope, Media, Message, User};

pub(super) fn history(tx: &Transaction, token: Option<String>, pin: &str, before: Option<i64>, limit: Option<i64>) -> Result<Envelope> {
  let user = authenticate(tx, token)?;
  member(tx, pin, user.id)?;

  let limit = limit.unwrap_or(50).clamp(1, 100);
  let seqs: Vec<i64> = tx
    .prepare("SELECT seq FROM messages WHERE pin = ?1 AND seq < ?2 ORDER BY seq DESC LIMIT ?3")?
    .query_map(params![pin, before.unwrap_or(i64::MAX), limit + 1], |row| row.get(0))?
    .collect::<rusqlite::Result<_>>()?;

  let more = seqs.len() as i64 > limit;
  let mut messages = seqs
    .iter()
    .take(limit as usize)
    .map(|seq| message(tx, pin, *seq))
    .collect::<Result<Vec<_>>>()?;
  messages.reverse();
  Ok(quiet(json!({ "messages": messages, "more": more })))
}

pub(super) fn send(tx: &Transaction, token: Option<String>, pin: &str, text: &str, now: i64) -> Result<Envelope> {
  let user = authenticate(tx, token)?;
  member(tx, pin, user.id)?;

  let chars = text.chars().count();
  if !(1..=2000).contains(&chars) {
    return Err(invalid("the text must be 1 to 2000 characters"));
  }
  if text.chars().any(|c| c.is_control() && c != '\n') {
    return Err(invalid(
      "the text may not contain control characters other than newline",
    ));
  }

  post(tx, &user, pin, text, None, now)
}

pub(super) fn mark_read(tx: &Transaction, token: Option<String>, pin: &str, seq: i64) -> Result<Envelope> {
  let user = authenticate(tx, token)?;
  member(tx, pin, user.id)?;

  tx.execute(
    "UPDATE members SET read_seq = max(read_seq, min(?3, (SELECT last_seq FROM rooms WHERE pin = ?1)))
     WHERE pin = ?1 AND user_id = ?2",
    params![pin, user.id, seq],
  )?;
  Ok(quiet(json!({})))
}

pub(super) fn post(tx: &Transaction, user: &User, pin: &str, text: &str, media_id: Option<&str>, now: i64) -> Result<Envelope> {
  let seq: i64 = tx.query_row(
    "UPDATE rooms SET last_seq = last_seq + 1, activity_at = ?2 WHERE pin = ?1 RETURNING last_seq",
    params![pin, now],
    |row| row.get(0),
  )?;
  tx.execute(
    "INSERT INTO messages(pin, seq, user_id, sent_at, text, media_id) VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
    params![pin, seq, user.id, now, text, media_id],
  )?;

  tx.execute(
    "UPDATE members SET read_seq = ?3 WHERE pin = ?1 AND user_id = ?2",
    params![pin, user.id, seq],
  )?;
  bump(tx, "messages", 1)?;

  let message = message(tx, pin, seq)?;
  let event = json!({ "type": "message", "message": message });
  Ok(Envelope {
    reply: json!({ "message": message }),
    notify: others(tx, pin, user.id)?,
    event: Some(event),
  })
}

pub(super) fn message(tx: &Transaction, pin: &str, seq: i64) -> Result<Message> {
  Ok(tx.query_row(
    "SELECT m.user_id, u.name, m.sent_at, m.text, d.id, d.width, d.height, u.portrait
     FROM messages m JOIN users u ON u.id = m.user_id LEFT JOIN media d ON d.id = m.media_id
     WHERE m.pin = ?1 AND m.seq = ?2",
    params![pin, seq],
    |row| {
      let media = match row.get::<_, Option<String>>(4)? {
        Some(id) => Some(Media {
          id,
          width: row.get(5)?,
          height: row.get(6)?,
        }),
        None => None,
      };

      Ok(Message {
        pin: pin.to_string(),
        seq,
        user_id: row.get(0)?,
        user_name: row.get(1)?,
        user_portrait: row.get(7)?,
        sent_at: row.get(2)?,
        text: row.get(3)?,
        media,
      })
    },
  )?)
}
