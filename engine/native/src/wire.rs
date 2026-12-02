use serde::{Deserialize, Serialize};

#[derive(Deserialize)]
#[serde(tag = "op", rename_all = "camelCase")]
pub enum Request {
  Register {
    name: String,
    portrait: Option<String>,
  },
  /// Fields that are left out stay unchanged.
  Profile {
    token: Option<String>,
    name: Option<String>,
    portrait: Option<String>,
  },
  Whoami {
    token: Option<String>,
  },
  #[serde(rename = "machine_start")]
  MachineStart {},
  #[serde(rename = "machine_join")]
  MachineJoin {
    name: String,
  },
  Rooms {
    token: Option<String>,
  },
  Create {
    token: Option<String>,
    name: String,
    picture: Option<String>,
  },
  Join {
    token: Option<String>,
    pin: String,
  },
  Leave {
    token: Option<String>,
    pin: String,
  },
  Delete {
    token: Option<String>,
    pin: String,
  },
  Messages {
    token: Option<String>,
    pin: String,
    before: Option<i64>,
    limit: Option<i64>,
  },
  Post {
    token: Option<String>,
    pin: String,
    text: String,
  },
  Read {
    token: Option<String>,
    pin: String,
    seq: i64,
  },
  Media {
    token: Option<String>,
    id: String,
  },
  Stats {},
}

#[derive(Deserialize)]
pub struct MediaMeta {
  pub token: Option<String>,
  pub pin: String,
}

#[derive(Serialize, Clone, Debug, PartialEq)]
pub struct User {
  pub id: i64,
  pub name: String,
  pub portrait: String,
}

#[derive(Serialize, Clone, Debug, PartialEq)]
pub struct Media {
  pub id: String,
  pub width: u32,
  pub height: u32,
}

#[derive(Serialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Message {
  pub pin: String,
  pub seq: i64,
  pub user_id: i64,
  pub user_name: String,
  pub user_portrait: String,
  pub sent_at: i64,
  pub text: String,
  pub media: Option<Media>,
}

/// `owner` and `read_seq` are specific to the member the room is being returned to.
#[derive(Serialize, Clone, Debug, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct Room {
  pub pin: String,
  pub name: String,
  pub picture: String,
  pub owner: bool,
  pub members: i64,
  pub last_seq: i64,
  pub read_seq: i64,
  pub last: Option<Message>,
  pub activity_at: i64,
}

#[derive(Serialize, Debug)]
#[serde(rename_all = "camelCase")]
pub struct Stats {
  pub rooms: i64,
  pub messages: i64,
  pub media_bytes: i64,
}

/// `reply` goes back to the caller and `event` goes to every user id in `notify`.
#[derive(Serialize)]
pub struct Envelope {
  pub reply: serde_json::Value,
  pub notify: Vec<i64>,
  pub event: Option<serde_json::Value>,
}
