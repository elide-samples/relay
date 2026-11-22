CREATE TABLE media (
  id TEXT PRIMARY KEY,
  pin TEXT NOT NULL REFERENCES rooms(pin) ON DELETE CASCADE,
  content INTEGER NOT NULL,
  width INTEGER NOT NULL,
  height INTEGER NOT NULL,
  bytes BLOB NOT NULL
);

CREATE TABLE totals (
  name TEXT PRIMARY KEY,
  value INTEGER NOT NULL
);

CREATE TABLE activity (
  hour INTEGER PRIMARY KEY,
  messages INTEGER NOT NULL
);

INSERT INTO media (id, pin, content, width, height, bytes) VALUES
  ('a', '1234', 0, 1, 1, zeroblob(300)),
  ('b', '1234', 0, 1, 1, zeroblob(45));

INSERT INTO totals (name, value) VALUES ('rooms', 1), ('messages', 2), ('images', 2);
