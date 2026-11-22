CREATE TABLE users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  token TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE rooms (
  pin TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  owner_id INTEGER NOT NULL REFERENCES users(id),
  created_at INTEGER NOT NULL,
  last_seq INTEGER NOT NULL DEFAULT 0,
  activity_at INTEGER NOT NULL
);

INSERT INTO users (token, name, created_at) VALUES ('old', 'Ana', 0);
INSERT INTO rooms (pin, name, owner_id, created_at, activity_at) VALUES ('1234', 'Weekend', 1, 0, 0);
