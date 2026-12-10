-- AITrendPilot PostgreSQL Schema (Production)

CREATE TABLE IF NOT EXISTS users (
  uid TEXT PRIMARY KEY,
  display_name TEXT NOT NULL,
  email TEXT,
  instagram_ig_user_id TEXT,
  instagram_handle TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS encrypted_user_secrets (
  id BIGSERIAL PRIMARY KEY,
  uid TEXT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
  provider TEXT NOT NULL,
  iv_hex TEXT NOT NULL,
  auth_tag_hex TEXT NOT NULL,
  ciphertext_hex TEXT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE(uid, provider)
);

CREATE TABLE IF NOT EXISTS video_jobs (
  job_id TEXT PRIMARY KEY,
  uid TEXT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
  prompt TEXT NOT NULL,
  aspect_ratio TEXT NOT NULL DEFAULT '9:16',
  duration_sec INTEGER NOT NULL CHECK (duration_sec IN (7, 15, 30, 60)),
  resolution TEXT NOT NULL CHECK (resolution IN ('1080p', '4K')),
  hindi_script TEXT,
  scenes_summary TEXT,
  audio_cue TEXT,
  provider_job_id TEXT,
  status TEXT NOT NULL,
  video_url TEXT,
  error_message TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS finance_transactions (
  id BIGSERIAL PRIMARY KEY,
  uid TEXT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
  account_type TEXT NOT NULL CHECK (account_type IN ('PERSONAL', 'BUSINESS')),
  tx_type TEXT NOT NULL CHECK (tx_type IN ('INCOME', 'EXPENSE')),
  category TEXT NOT NULL,
  amount NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
  note TEXT,
  entry_date DATE NOT NULL,
  approved_by_user BOOLEAN NOT NULL DEFAULT FALSE CHECK (approved_by_user = TRUE),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS audit_logs (
  id BIGSERIAL PRIMARY KEY,
  uid TEXT NOT NULL,
  action TEXT NOT NULL,
  team TEXT NOT NULL,
  detail TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_video_jobs_uid ON video_jobs(uid, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_finance_uid_date ON finance_transactions(uid, entry_date DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_uid ON audit_logs(uid, created_at DESC);
