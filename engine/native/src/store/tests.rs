use super::ids::{random_hex, valid_pin};
use super::{Outcome, Store};
use crate::seam::Status;
use rusqlite::Connection;
use serde_json::{Value, json};
use std::path::PathBuf;

const NOW: i64 = 1_800_000_000_000;

struct Scratch {
  dir: PathBuf,
  store: Option<Store>,
}

impl Scratch {
  fn new() -> Scratch {
    Self::open(Self::directory())
  }

  fn directory() -> PathBuf {
    std::env::temp_dir().join(format!("relay-test-{}", random_hex().unwrap()))
  }

  fn from_legacy(extra_sql: &str) -> Scratch {
    let dir = Self::directory();
    std::fs::create_dir_all(&dir).unwrap();

    let db = Connection::open(dir.join("relay.db")).unwrap();
    db.execute_batch(include_str!("fixtures/before_portraits.sql")).unwrap();
    db.execute_batch(extra_sql).unwrap();
    drop(db);

    Self::open(dir)
  }

  fn open(dir: PathBuf) -> Scratch {
    let store = Store::open(&dir).unwrap();
    Scratch {
      dir,
      store: Some(store),
    }
  }

  fn store(&self) -> &Store {
    self.store.as_ref().unwrap()
  }

  fn reopen(&mut self) {
    self.store = None;
    self.store = Some(Store::open(&self.dir).unwrap());
  }

  fn ask(&self, request: Value) -> Value {
    match self.store().request(request.to_string().as_bytes(), NOW) {
      Outcome::Json(bytes) => serde_json::from_slice(&bytes).unwrap(),
      Outcome::Image(..) => panic!("expected JSON for {request}, got an image"),
      Outcome::Error(status, reason) => panic!("status {status} for {request}: {reason}"),
    }
  }

  fn refused(&self, request: Value) -> i32 {
    match self.store().request(request.to_string().as_bytes(), NOW) {
      Outcome::Error(status, _) => status,
      _ => panic!("expected {request} to fail"),
    }
  }

  fn register(&self, name: &str) -> (String, i64) {
    let reply = self.ask(json!({ "op": "register", "name": name }));
    (
      reply["reply"]["token"].as_str().unwrap().to_string(),
      reply["reply"]["user"]["id"].as_i64().unwrap(),
    )
  }

  /// Ana creates a room and Jo joins it. Returns both tokens, Jo's id and the PIN.
  fn pair(&self) -> (String, String, i64, String) {
    let (ana, _) = self.register("Ana");
    let (jo, jo_id) = self.register("Jo");

    let created = self.ask(json!({ "op": "create", "token": ana, "name": "Weekend" }));
    let pin = created["reply"]["room"]["pin"].as_str().unwrap().to_string();
    self.ask(json!({ "op": "join", "token": jo, "pin": pin }));
    (ana, jo, jo_id, pin)
  }
}

impl Drop for Scratch {
  fn drop(&mut self) {
    self.store = None;
    let _ = std::fs::remove_dir_all(&self.dir);
  }
}

#[test]
fn create_room_and_join_by_pin() {
  let scratch = Scratch::new();
  let (ana, ana_id) = scratch.register("Ana");
  let (jo, _) = scratch.register("Jo");

  let created = scratch.ask(json!({ "op": "create", "token": ana, "name": " Weekend " }));
  let pin = created["reply"]["room"]["pin"].as_str().unwrap().to_string();
  assert!(valid_pin(&pin), "{pin}");
  assert_eq!(created["reply"]["room"]["name"], "Weekend");
  assert_eq!(created["reply"]["room"]["owner"], true);

  let joined = scratch.ask(json!({ "op": "join", "token": jo, "pin": pin }));
  assert_eq!(joined["reply"]["room"]["members"], 2);
  assert_eq!(joined["reply"]["room"]["owner"], false);
  assert_eq!(joined["notify"], json!([ana_id]));
  assert_eq!(joined["event"]["type"], "joined");
}

#[test]
fn joining_twice_notifies_nobody() {
  let scratch = Scratch::new();
  let (_, jo, _, pin) = scratch.pair();

  let again = scratch.ask(json!({ "op": "join", "token": jo, "pin": pin }));
  assert_eq!(again["notify"], json!([]));
  assert_eq!(again["event"], Value::Null);
  assert_eq!(again["reply"]["room"]["members"], 2);
}

#[test]
fn post_notifies_others_and_counts_as_unread() {
  let scratch = Scratch::new();
  let (ana, jo, jo_id, pin) = scratch.pair();

  let posted = scratch.ask(json!({ "op": "post", "token": ana, "pin": pin, "text": "hi" }));
  assert_eq!(posted["notify"], json!([jo_id]));
  assert_eq!(posted["event"]["message"]["seq"], 1);

  let rooms = scratch.ask(json!({ "op": "rooms", "token": jo }));
  let room = &rooms["reply"]["rooms"][0];
  assert_eq!(room["lastSeq"].as_i64().unwrap() - room["readSeq"].as_i64().unwrap(), 1);
  assert_eq!(room["last"]["text"], "hi");

  let mine = scratch.ask(json!({ "op": "rooms", "token": ana }));
  assert_eq!(mine["reply"]["rooms"][0]["readSeq"], 1);
}

#[test]
fn only_owner_can_delete_and_totals_survive() {
  let scratch = Scratch::new();
  let (ana, jo, jo_id, pin) = scratch.pair();

  scratch.ask(json!({ "op": "post", "token": jo, "pin": pin, "text": "hi" }));
  let meta = json!({ "token": jo, "pin": pin }).to_string();
  assert!(matches!(
    scratch.store().put_media(meta.as_bytes(), PNG, NOW),
    Outcome::Json(_)
  ));

  assert_eq!(
    scratch.refused(json!({ "op": "delete", "token": jo, "pin": pin })),
    Status::FORBIDDEN.0
  );

  let deleted = scratch.ask(json!({ "op": "delete", "token": ana, "pin": pin }));
  assert_eq!(deleted["notify"], json!([jo_id]));
  assert_eq!(deleted["event"], json!({ "type": "deleted", "pin": pin }));

  let stats = scratch.ask(json!({ "op": "stats" }))["reply"].clone();
  assert_eq!(
    stats,
    json!({ "rooms": 0, "messages": 2, "mediaBytes": PNG.len() })
  );

  assert_eq!(
    scratch.refused(json!({ "op": "messages", "token": ana, "pin": pin })),
    Status::NOT_FOUND.0
  );
}

#[test]
fn rooms_survive_reopen() {
  let mut scratch = Scratch::new();
  let (ana, _, _, pin) = scratch.pair();

  scratch.reopen();
  let rooms = scratch.ask(json!({ "op": "rooms", "token": ana }));
  assert_eq!(rooms["reply"]["rooms"][0]["pin"], pin);
  assert_eq!(rooms["reply"]["rooms"][0]["members"], 2);
}

#[test]
fn rejects_upload_that_is_not_an_image() {
  let scratch = Scratch::new();
  let (ana, _, _, pin) = scratch.pair();
  let meta = json!({ "token": ana, "pin": pin }).to_string();

  match scratch.store().put_media(meta.as_bytes(), &[7u8; 10], NOW) {
    Outcome::Error(status, _) => assert_eq!(status, Status::INVALID.0),
    _ => panic!("expected the upload to be rejected"),
  }
}

#[test]
fn missing_kinds_fall_back_to_defaults() {
  let scratch = Scratch::new();
  let registered = scratch.ask(json!({ "op": "register", "name": "Ana" }));
  assert_eq!(registered["reply"]["user"]["portrait"], "gem");

  let token = registered["reply"]["token"].as_str().unwrap();
  let created = scratch.ask(json!({ "op": "create", "token": token, "name": "Weekend" }));
  assert_eq!(created["reply"]["room"]["picture"], "leaf");

  let picked = scratch.ask(json!({ "op": "create", "token": token, "name": "Trip", "picture": "fan" }));
  assert_eq!(picked["reply"]["room"]["picture"], "fan");
}

#[test]
fn unknown_kind_is_rejected() {
  let scratch = Scratch::new();
  let (ana, _) = scratch.register("Ana");

  assert_eq!(
    scratch.refused(json!({ "op": "register", "name": "Jo", "portrait": "cat" })),
    Status::INVALID.0
  );
  assert_eq!(
    scratch.refused(json!({ "op": "create", "token": ana, "name": "Weekend", "picture": "cat" })),
    Status::INVALID.0
  );
  assert_eq!(
    scratch.refused(json!({ "op": "profile", "token": ana, "portrait": "cat" })),
    Status::INVALID.0
  );
  assert_eq!(
    scratch.refused(json!({ "op": "profile", "token": ana, "name": "  " })),
    Status::INVALID.0
  );
}

#[test]
fn profile_change_notifies_roommates_and_shows_in_messages() {
  let scratch = Scratch::new();
  let (ana, jo, jo_id, pin) = scratch.pair();
  let (_, stranger_id) = scratch.register("Kim");
  scratch.ask(json!({ "op": "post", "token": ana, "pin": pin, "text": "hi" }));

  let changed = scratch.ask(json!({ "op": "profile", "token": ana, "portrait": "moon" }));
  assert_eq!(changed["reply"]["user"]["portrait"], "moon");
  assert_eq!(changed["reply"]["user"]["name"], "Ana");
  assert_eq!(changed["notify"], json!([jo_id]));
  assert!(!changed["notify"].as_array().unwrap().contains(&json!(stranger_id)));
  assert_eq!(changed["event"]["type"], "profile");
  assert_eq!(changed["event"]["user"]["portrait"], "moon");

  let renamed = scratch.ask(json!({ "op": "profile", "token": ana, "name": " Anna " }));
  assert_eq!(
    renamed["reply"]["user"],
    json!({ "id": 1, "name": "Anna", "portrait": "moon" })
  );

  let messages = scratch.ask(json!({ "op": "messages", "token": jo, "pin": pin }));
  assert_eq!(messages["reply"]["messages"][0]["userPortrait"], "moon");
  assert_eq!(messages["reply"]["messages"][0]["userName"], "Anna");

  let alone = scratch.register("Lee").0;
  let quiet = scratch.ask(json!({ "op": "profile", "token": alone, "portrait": "arch" }));
  assert_eq!(quiet["notify"], json!([]));
  assert_eq!(quiet["event"], Value::Null);
}

#[test]
fn migrates_database_without_portraits() {
  let mut scratch = Scratch::from_legacy("");
  scratch.ask(json!({ "op": "join", "token": "old", "pin": "1234" }));

  let rooms = scratch.ask(json!({ "op": "rooms", "token": "old" }));
  assert_eq!(rooms["reply"]["user"]["portrait"], "gem");
  assert_eq!(rooms["reply"]["rooms"][0]["picture"], "leaf");

  scratch.reopen();
  let whoami = scratch.ask(json!({ "op": "whoami", "token": "old" }));
  assert_eq!(whoami["reply"]["user"]["portrait"], "gem");
}

#[test]
fn migrates_database_without_media_bytes() {
  let mut scratch = Scratch::from_legacy(include_str!("fixtures/before_media_bytes.sql"));
  let stats = json!({ "rooms": 1, "messages": 2, "mediaBytes": 345 });
  assert_eq!(scratch.ask(json!({ "op": "stats" }))["reply"], stats);

  scratch.reopen();
  assert_eq!(scratch.ask(json!({ "op": "stats" }))["reply"], stats);
}

/// A 1×1 PNG.
const PNG: &[u8] = &[
  0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52, 0x00, 0x00, 0x00,
  0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4, 0x89, 0x00, 0x00, 0x00, 0x0D, 0x49,
  0x44, 0x41, 0x54, 0x78, 0x9C, 0x63, 0xF8, 0xCF, 0xC0, 0xF0, 0x1F, 0x00, 0x05, 0x00, 0x01, 0xFF, 0x89, 0x99, 0x3D,
  0x1D, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, 0xAE, 0x42, 0x60, 0x82,
];
