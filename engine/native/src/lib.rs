mod media;
mod store;
mod wire;

#[allow(dead_code, non_snake_case, clippy::all)]
mod seam {
  include!(concat!(env!("SEAM_GENERATED"), "/seam.rs"));
}

use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::Path;

use seam::{Content, Status};
use store::{Outcome, Store};

pub struct Reply {
  status: i32,
  content: i32,
  bytes: Vec<u8>,
}

impl Reply {
  fn run(request: impl FnOnce() -> Outcome) -> Box<Self> {
    // Never unwind through the generated C entry points.
    let reply = match catch_unwind(AssertUnwindSafe(request)) {
      Ok(Outcome::Json(bytes)) => Reply {
        status: Status::OK.0,
        content: Content::JSON.0,
        bytes,
      },
      Ok(Outcome::Image(content, bytes)) => Reply {
        status: Status::OK.0,
        content,
        bytes,
      },
      Ok(Outcome::Error(status, message)) => Reply {
        status,
        content: Content::JSON.0,
        bytes: message.into_bytes(),
      },
      Err(_) => Reply {
        status: Status::FAILED.0,
        content: Content::JSON.0,
        bytes: b"the engine panicked".to_vec(),
      },
    };

    Box::new(reply)
  }
}

struct Engine;

#[allow(non_snake_case)]
impl seam::RelayEngineImplementation for Engine {
  type Reply = Reply;
  type Store = Store;

  fn open(directory: &[u8]) -> Option<Box<Store>> {
    let opened = std::str::from_utf8(directory)
      .map_err(|_| "the directory is not UTF-8".to_string())
      .and_then(|directory| Store::open(Path::new(directory)));

    match opened {
      Ok(store) => Some(Box::new(store)),
      Err(reason) => {
        eprintln!("relay-engine: {reason}");
        None
      }
    }
  }

  fn close(store: Box<Store>) {
    drop(store)
  }

  fn request(store: &Store, body: &[u8], nowMs: i64) -> Option<Box<Reply>> {
    Some(Reply::run(|| store.request(body, nowMs)))
  }

  fn putMedia(store: &Store, meta: &[u8], image: &[u8], nowMs: i64) -> Option<Box<Reply>> {
    Some(Reply::run(|| store.put_media(meta, image, nowMs)))
  }

  fn release(reply: Box<Reply>) {
    drop(reply)
  }

  fn replyStatus(reply: &Reply) -> Status {
    Status(reply.status)
  }

  fn replyContent(reply: &Reply) -> Content {
    Content(reply.content)
  }

  fn replyData(reply: &Reply) -> *mut u8 {
    reply.bytes.as_ptr().cast_mut()
  }

  fn replyLength(reply: &Reply) -> u64 {
    reply.bytes.len() as u64
  }
}

seam::define_implementations!(Engine, seam);
