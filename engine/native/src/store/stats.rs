use rusqlite::{OptionalExtension, Transaction, params};

use super::Result;
use crate::wire::Stats;

pub(super) fn totals(tx: &Transaction) -> Result<Stats> {
  let total = |name: &str| -> Result<i64> {
    Ok(
      tx.query_row("SELECT value FROM totals WHERE name = ?1", [name], |row| row.get(0))
        .optional()?
        .unwrap_or(0),
    )
  };

  Ok(Stats {
    rooms: tx.query_row("SELECT count(*) FROM rooms", [], |row| row.get(0))?,
    messages: total("messages")?,
    media_bytes: total("mediaBytes")?,
  })
}

pub(super) fn bump(tx: &Transaction, name: &str, by: i64) -> Result<()> {
  tx.execute(
    "INSERT INTO totals(name, value) VALUES (?1, ?2) ON CONFLICT(name) DO UPDATE SET value = value + ?2",
    params![name, by],
  )?;
  Ok(())
}
