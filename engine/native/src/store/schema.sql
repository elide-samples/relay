PRAGMA journal_mode=WAL;
PRAGMA foreign_keys=ON;

CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  token TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  portrait TEXT NOT NULL DEFAULT 'gem'
);

CREATE TABLE IF NOT EXISTS rooms (
  pin TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  owner_id INTEGER NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL,
  last_seq INTEGER NOT NULL DEFAULT 0,
  activity_at INTEGER NOT NULL,
  picture TEXT NOT NULL DEFAULT 'leaf'
);

-- Only this row identifies the machine room. A user-created room can have the same name.
CREATE TABLE IF NOT EXISTS machine_room (
  singleton INTEGER PRIMARY KEY CHECK (singleton = 1),
  pin TEXT NOT NULL REFERENCES rooms(pin)
);

CREATE TABLE IF NOT EXISTS members (
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id),
  joined_at INTEGER NOT NULL,
  read_seq INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (pin, user_id)
);

CREATE TABLE IF NOT EXISTS messages (
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  seq INTEGER NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(id),
  sent_at INTEGER NOT NULL,
  text TEXT NOT NULL,
  media_id TEXT,
  PRIMARY KEY (pin, seq)
);

-- Only native machine_join enrolls a member for session cleanup. Ordinary PIN joins stay durable.
CREATE TABLE IF NOT EXISTS machine_agents (
  pin TEXT NOT NULL,
  user_id INTEGER PRIMARY KEY,
  FOREIGN KEY (pin, user_id) REFERENCES members(pin, user_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS messages_by_user ON messages(user_id);
CREATE INDEX IF NOT EXISTS memberships_by_user ON members(user_id);
CREATE INDEX IF NOT EXISTS rooms_by_owner ON rooms(owner_id);

-- A departed machine agent with no history or other rooms needs no permanent account.
CREATE TRIGGER IF NOT EXISTS retire_machine_agent AFTER DELETE ON machine_agents BEGIN
  DELETE FROM users WHERE id = OLD.user_id
    AND NOT EXISTS (SELECT 1 FROM messages WHERE user_id = OLD.user_id)
    AND NOT EXISTS (SELECT 1 FROM members WHERE user_id = OLD.user_id)
    AND NOT EXISTS (SELECT 1 FROM rooms WHERE owner_id = OLD.user_id);
END;

CREATE TABLE IF NOT EXISTS media (
  id TEXT PRIMARY KEY,
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  content INTEGER NOT NULL,
  width INTEGER NOT NULL,
  height INTEGER NOT NULL,
  bytes BLOB NOT NULL
);

-- Lifetime counters for messages sent and photo bytes stored. Deleting a room doesn't lower them.
CREATE TABLE IF NOT EXISTS totals (
  name TEXT PRIMARY KEY,
  value INTEGER NOT NULL
);

-- Databases created before 'mediaBytes' existed get it seeded from the photos they still hold.
INSERT OR IGNORE INTO totals (name, value)
SELECT 'mediaBytes', coalesce(sum(length(bytes)), 0) FROM media;

DROP TABLE IF EXISTS activity;
