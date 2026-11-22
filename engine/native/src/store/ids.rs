use rusqlite::{OptionalExtension, Transaction};

use super::{Fail, Result};
use crate::seam::Status;

pub(super) const PIN_COUNT: u16 = 10_000;

pub(super) fn valid_pin(pin: &str) -> bool {
  pin.len() == 4 && pin.bytes().all(|b| b.is_ascii_digit())
}

/// Tries random PINs first. After 64 taken ones in a row it scans upward from the last try and returns the first free PIN.
pub(super) fn free_pin(tx: &Transaction) -> Result<String> {
  let taken = |pin: &str| -> Result<bool> {
    Ok(
      tx.query_row("SELECT 1 FROM rooms WHERE pin = ?1", [pin], |_| Ok(()))
        .optional()?
        .is_some(),
    )
  };

  let mut draw = 0;
  for _ in 0..64 {
    draw = uniform_pin()?;
    let pin = format!("{draw:04}");
    if !taken(&pin)? {
      return Ok(pin);
    }
  }

  for step in 1..PIN_COUNT {
    let pin = format!("{:04}", (draw + step) % PIN_COUNT);
    if !taken(&pin)? {
      return Ok(pin);
    }
  }

  Err(Fail(Status::FULL.0, "every pin is taken".into()))
}

/// Reject the incomplete final bucket to avoid modulo bias.
fn uniform_pin() -> Result<u16> {
  const LIMIT: u16 = PIN_COUNT * 6;
  loop {
    let mut bytes = [0u8; 2];
    getrandom::fill(&mut bytes).map_err(|e| Fail(Status::FAILED.0, format!("no randomness: {e}")))?;
    let value = u16::from_le_bytes(bytes);
    if value < LIMIT {
      return Ok(value % PIN_COUNT);
    }
  }
}

pub(super) fn random_hex() -> Result<String> {
  let mut bytes = [0u8; 16];
  getrandom::fill(&mut bytes).map_err(|e| Fail(Status::FAILED.0, format!("no randomness: {e}")))?;
  Ok(format!("{:032x}", u128::from_be_bytes(bytes)))
}
