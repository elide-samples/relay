use rusqlite::{OptionalExtension, Transaction, params};

use super::{Fail, Result, ids::random_hex, messages::post, rooms::member, stats::bump, users::authenticate};
use crate::{media, seam::Status, wire::{Envelope, MediaMeta}};

pub(super) fn upload(tx: &Transaction, meta: MediaMeta, image: &[u8], now_ms: i64) -> Result<Envelope> {
  let user = authenticate(tx, meta.token)?;
  member(tx, &meta.pin, user.id)?;

  let (content, width, height) = media::inspect(image).map_err(|(status, reason)| Fail(status, reason))?;
  let id = random_hex()?;
  tx.execute(
    "INSERT INTO media(id, pin, content, width, height, bytes) VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
    params![id, meta.pin, content, width, height, image],
  )?;
  bump(tx, "mediaBytes", image.len() as i64)?;

  post(tx, &user, &meta.pin, "", Some(&id), now_ms)
}

pub(super) fn load(tx: &Transaction, token: Option<String>, id: &str) -> Result<(i32, Vec<u8>)> {
  let user = authenticate(tx, token)?;

  tx.query_row(
    "SELECT d.content, d.bytes FROM media d JOIN members m ON m.pin = d.pin AND m.user_id = ?2 WHERE d.id = ?1",
    params![id, user.id],
    |row| Ok((row.get(0)?, row.get(1)?)),
  )
  .optional()?
  .ok_or_else(|| Fail(Status::NOT_FOUND.0, format!("no media has id {id}")))
}
