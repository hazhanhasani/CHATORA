-- Additive: old clients and Worker deployments do not need this table.
CREATE TABLE IF NOT EXISTS account_recovery (
  user_id TEXT PRIMARY KEY NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  code_hash TEXT NOT NULL UNIQUE,
  created_at INTEGER NOT NULL
);
