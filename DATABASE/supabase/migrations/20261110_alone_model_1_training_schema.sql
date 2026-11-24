-- =============================================================================
-- ALONE Model 1 — Training Schema Migration
-- Version: 20261110
-- Schema: model_training
-- =============================================================================
-- Creates:
--   schema model_training
--   tables: model_versions, model_configs, datasets, dataset_versions,
--           dataset_language_stats, training_runs, training_run_datasets,
--           training_metrics, training_jobs, checkpoints, evaluations,
--           evaluation_results, tokenizer_versions, model_deployments, audit_logs
--   indexes, RLS policies, triggers, seed data
-- =============================================================================

BEGIN;

-- ---------------------------------------------------------------------------
-- Schema
-- ---------------------------------------------------------------------------

CREATE SCHEMA IF NOT EXISTS model_training;

-- ---------------------------------------------------------------------------
-- Named Roles
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'alone_model_reader') THEN
    CREATE ROLE alone_model_reader NOLOGIN;
  END IF;
END $$;

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'alone_training_worker') THEN
    CREATE ROLE alone_training_worker NOLOGIN;
  END IF;
END $$;

GRANT USAGE ON SCHEMA model_training TO alone_model_reader;
GRANT USAGE ON SCHEMA model_training TO alone_training_worker;

-- ---------------------------------------------------------------------------
-- Helper: updated_at trigger function
-- ---------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION model_training.set_updated_at()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
  NEW.updated_at = NOW();
  RETURN NEW;
END;
$$;

-- ---------------------------------------------------------------------------
-- Table: model_versions
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.model_versions (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  name              TEXT NOT NULL,
  version           TEXT NOT NULL,
  description       TEXT,
  architecture      TEXT NOT NULL DEFAULT 'undecided', -- 'dense' | 'moe' | 'undecided'
  target_parameters BIGINT,
  supported_languages TEXT[] NOT NULL DEFAULT ARRAY['en','te','hi','ta','kn','ml','bn','mr'],
  status            TEXT NOT NULL DEFAULT 'design',
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT model_versions_architecture_check
    CHECK (architecture IN ('dense', 'moe', 'undecided')),
  CONSTRAINT model_versions_status_check
    CHECK (status IN ('design','prototype','pretraining','conversation','reasoning','alignment','evaluation','production','deprecated'))
);

CREATE UNIQUE INDEX IF NOT EXISTS model_versions_name_version_idx
  ON model_training.model_versions (name, version);

CREATE TRIGGER model_versions_updated_at
  BEFORE UPDATE ON model_training.model_versions
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: model_configs
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.model_configs (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  model_version_id  UUID NOT NULL REFERENCES model_training.model_versions(id) ON DELETE CASCADE,
  config_type       TEXT NOT NULL DEFAULT 'full',  -- 'full' | 'override'
  config_json       JSONB NOT NULL,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS model_configs_model_version_idx
  ON model_training.model_configs (model_version_id);

CREATE TRIGGER model_configs_updated_at
  BEFORE UPDATE ON model_training.model_configs
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: tokenizer_versions
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.tokenizer_versions (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  model_version_id  UUID NOT NULL REFERENCES model_training.model_versions(id) ON DELETE CASCADE,
  tokenizer_type    TEXT NOT NULL DEFAULT 'bpe',   -- 'bpe' | 'unigram'
  vocab_size        INT NOT NULL DEFAULT 128000,
  model_file_path   TEXT,
  character_coverage FLOAT DEFAULT 0.9999,
  byte_fallback     BOOLEAN NOT NULL DEFAULT TRUE,
  special_tokens    JSONB,
  languages         TEXT[],
  notes             TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS tokenizer_versions_model_version_idx
  ON model_training.tokenizer_versions (model_version_id);

CREATE TRIGGER tokenizer_versions_updated_at
  BEFORE UPDATE ON model_training.tokenizer_versions
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: datasets
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.datasets (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  name              TEXT NOT NULL UNIQUE,
  source            TEXT,
  license           TEXT,
  dataset_type      TEXT NOT NULL DEFAULT 'pretraining',  -- 'pretraining'|'conversation'|'reasoning'|'evaluation'
  description       TEXT,
  languages         TEXT[] NOT NULL DEFAULT ARRAY['en'],
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT datasets_type_check
    CHECK (dataset_type IN ('pretraining','conversation','reasoning','evaluation','alignment','mixed'))
);

CREATE TRIGGER datasets_updated_at
  BEFORE UPDATE ON model_training.datasets
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: dataset_versions
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.dataset_versions (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  dataset_id        UUID NOT NULL REFERENCES model_training.datasets(id) ON DELETE CASCADE,
  version           TEXT NOT NULL,
  num_records       BIGINT,
  storage_path      TEXT,
  processing_version TEXT NOT NULL DEFAULT '1.0.0',
  collection_date   DATE,
  quality_threshold FLOAT DEFAULT 0.4,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS dataset_versions_dataset_idx
  ON model_training.dataset_versions (dataset_id);

CREATE TRIGGER dataset_versions_updated_at
  BEFORE UPDATE ON model_training.dataset_versions
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: dataset_language_stats
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.dataset_language_stats (
  id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  dataset_version_id  UUID NOT NULL REFERENCES model_training.dataset_versions(id) ON DELETE CASCADE,
  language            TEXT NOT NULL,
  num_records         BIGINT NOT NULL DEFAULT 0,
  num_tokens          BIGINT,
  fraction            FLOAT,
  mean_quality_score  FLOAT,
  created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS dataset_language_stats_version_idx
  ON model_training.dataset_language_stats (dataset_version_id);

CREATE INDEX IF NOT EXISTS dataset_language_stats_language_idx
  ON model_training.dataset_language_stats (language);

-- ---------------------------------------------------------------------------
-- Table: training_runs
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.training_runs (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  model_version_id  UUID NOT NULL REFERENCES model_training.model_versions(id) ON DELETE RESTRICT,
  stage             TEXT NOT NULL,
  status            TEXT NOT NULL DEFAULT 'pending',
  config            JSONB,
  notes             TEXT,
  started_at        TIMESTAMPTZ,
  completed_at      TIMESTAMPTZ,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT training_runs_status_check
    CHECK (status IN ('pending','running','completed','failed','paused','cancelled')),
  CONSTRAINT training_runs_stage_check
    CHECK (stage IN ('foundation_pretraining','conversation_training','reasoning_training',
                     'supervised_finetuning','preference_optimization','evaluation'))
);

CREATE INDEX IF NOT EXISTS training_runs_model_version_idx
  ON model_training.training_runs (model_version_id);

CREATE INDEX IF NOT EXISTS training_runs_status_idx
  ON model_training.training_runs (status);

CREATE INDEX IF NOT EXISTS training_runs_stage_idx
  ON model_training.training_runs (stage);

CREATE TRIGGER training_runs_updated_at
  BEFORE UPDATE ON model_training.training_runs
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: training_run_datasets
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.training_run_datasets (
  id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  training_run_id     UUID NOT NULL REFERENCES model_training.training_runs(id) ON DELETE CASCADE,
  dataset_version_id  UUID NOT NULL REFERENCES model_training.dataset_versions(id) ON DELETE RESTRICT,
  split               TEXT NOT NULL DEFAULT 'train',
  sampling_weight     FLOAT NOT NULL DEFAULT 1.0,
  created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (training_run_id, dataset_version_id, split)
);

CREATE INDEX IF NOT EXISTS training_run_datasets_run_idx
  ON model_training.training_run_datasets (training_run_id);

-- ---------------------------------------------------------------------------
-- Table: training_metrics
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.training_metrics (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  training_run_id   UUID NOT NULL REFERENCES model_training.training_runs(id) ON DELETE CASCADE,
  step              BIGINT NOT NULL,
  metric_name       TEXT NOT NULL,
  value             DOUBLE PRECISION NOT NULL,
  wall_time         DOUBLE PRECISION,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS training_metrics_run_step_idx
  ON model_training.training_metrics (training_run_id, step);

CREATE INDEX IF NOT EXISTS training_metrics_metric_name_idx
  ON model_training.training_metrics (metric_name);

-- Partition hint: in production this table should be partitioned by training_run_id
-- or by time range for performance at scale.

-- ---------------------------------------------------------------------------
-- Table: training_jobs
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.training_jobs (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  training_run_id   UUID NOT NULL REFERENCES model_training.training_runs(id) ON DELETE CASCADE,
  job_type          TEXT NOT NULL DEFAULT 'gpu_training',
  status            TEXT NOT NULL DEFAULT 'queued',
  num_gpus          INT DEFAULT 1,
  gpu_type          TEXT,
  cluster_name      TEXT,
  job_id_external   TEXT,
  started_at        TIMESTAMPTZ,
  completed_at      TIMESTAMPTZ,
  error_message     TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT training_jobs_status_check
    CHECK (status IN ('queued','starting','running','completed','failed','cancelled'))
);

CREATE INDEX IF NOT EXISTS training_jobs_run_idx
  ON model_training.training_jobs (training_run_id);

CREATE TRIGGER training_jobs_updated_at
  BEFORE UPDATE ON model_training.training_jobs
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: checkpoints
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.checkpoints (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  training_run_id   UUID NOT NULL REFERENCES model_training.training_runs(id) ON DELETE CASCADE,
  step              BIGINT NOT NULL,
  storage_path      TEXT NOT NULL,
  train_loss        DOUBLE PRECISION,
  val_loss          DOUBLE PRECISION,
  is_best           BOOLEAN NOT NULL DEFAULT FALSE,
  notes             TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS checkpoints_run_idx
  ON model_training.checkpoints (training_run_id);

CREATE INDEX IF NOT EXISTS checkpoints_val_loss_idx
  ON model_training.checkpoints (val_loss ASC NULLS LAST);

-- ---------------------------------------------------------------------------
-- Table: evaluations
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.evaluations (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  model_version_id  UUID NOT NULL REFERENCES model_training.model_versions(id) ON DELETE RESTRICT,
  checkpoint_id     UUID REFERENCES model_training.checkpoints(id) ON DELETE SET NULL,
  evaluation_type   TEXT NOT NULL DEFAULT 'benchmark',
  overall_pass      BOOLEAN,
  notes             TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT evaluations_type_check
    CHECK (evaluation_type IN ('benchmark','safety','regression','multilingual','human_eval'))
);

CREATE INDEX IF NOT EXISTS evaluations_model_version_idx
  ON model_training.evaluations (model_version_id);

CREATE TRIGGER evaluations_updated_at
  BEFORE UPDATE ON model_training.evaluations
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: evaluation_results
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.evaluation_results (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  evaluation_id     UUID NOT NULL REFERENCES model_training.evaluations(id) ON DELETE CASCADE,
  benchmark_name    TEXT NOT NULL,
  score             DOUBLE PRECISION,
  language          TEXT,
  details           JSONB,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS evaluation_results_eval_idx
  ON model_training.evaluation_results (evaluation_id);

CREATE INDEX IF NOT EXISTS evaluation_results_benchmark_idx
  ON model_training.evaluation_results (benchmark_name);

CREATE INDEX IF NOT EXISTS evaluation_results_language_idx
  ON model_training.evaluation_results (language);

-- ---------------------------------------------------------------------------
-- Table: model_deployments
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.model_deployments (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  model_version_id  UUID NOT NULL REFERENCES model_training.model_versions(id) ON DELETE RESTRICT,
  checkpoint_id     UUID REFERENCES model_training.checkpoints(id) ON DELETE SET NULL,
  environment       TEXT NOT NULL DEFAULT 'staging',  -- 'staging' | 'production' | 'canary'
  status            TEXT NOT NULL DEFAULT 'deploying',
  endpoint_url      TEXT,
  deployed_at       TIMESTAMPTZ,
  retired_at        TIMESTAMPTZ,
  notes             TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT deployments_env_check
    CHECK (environment IN ('staging','production','canary','development')),
  CONSTRAINT deployments_status_check
    CHECK (status IN ('deploying','active','draining','retired','failed'))
);

CREATE INDEX IF NOT EXISTS model_deployments_model_version_idx
  ON model_training.model_deployments (model_version_id);

CREATE INDEX IF NOT EXISTS model_deployments_environment_idx
  ON model_training.model_deployments (environment);

CREATE TRIGGER model_deployments_updated_at
  BEFORE UPDATE ON model_training.model_deployments
  FOR EACH ROW EXECUTE FUNCTION model_training.set_updated_at();

-- ---------------------------------------------------------------------------
-- Table: audit_logs
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS model_training.audit_logs (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  actor             TEXT NOT NULL,   -- user or service that performed the action
  action            TEXT NOT NULL,   -- e.g. 'create_run', 'update_status', 'delete_checkpoint'
  entity_type       TEXT NOT NULL,   -- table name
  entity_id         UUID,
  payload           JSONB,
  ip_address        INET,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS audit_logs_entity_idx
  ON model_training.audit_logs (entity_type, entity_id);

CREATE INDEX IF NOT EXISTS audit_logs_actor_idx
  ON model_training.audit_logs (actor);

CREATE INDEX IF NOT EXISTS audit_logs_created_at_idx
  ON model_training.audit_logs (created_at DESC);

-- ---------------------------------------------------------------------------
-- Grant table-level permissions to named roles
-- ---------------------------------------------------------------------------

-- Reader: SELECT on all tables
DO $$
DECLARE
  tbl TEXT;
BEGIN
  FOR tbl IN
    SELECT table_name FROM information_schema.tables
    WHERE table_schema = 'model_training'
  LOOP
    EXECUTE format('GRANT SELECT ON model_training.%I TO alone_model_reader', tbl);
  END LOOP;
END $$;

-- Training worker: INSERT/UPDATE on operational tables
GRANT INSERT, UPDATE ON model_training.training_runs TO alone_training_worker;
GRANT INSERT ON model_training.training_metrics TO alone_training_worker;
GRANT INSERT ON model_training.checkpoints TO alone_training_worker;
GRANT INSERT, UPDATE ON model_training.training_jobs TO alone_training_worker;
GRANT INSERT ON model_training.evaluation_results TO alone_training_worker;
GRANT INSERT ON model_training.audit_logs TO alone_training_worker;
GRANT SELECT ON model_training.model_versions TO alone_training_worker;
GRANT SELECT ON model_training.model_configs TO alone_training_worker;
GRANT SELECT ON model_training.datasets TO alone_training_worker;
GRANT SELECT ON model_training.dataset_versions TO alone_training_worker;
GRANT SELECT ON model_training.tokenizer_versions TO alone_training_worker;

-- ---------------------------------------------------------------------------
-- Row Level Security (RLS)
-- ---------------------------------------------------------------------------

-- Enable RLS on all tables
ALTER TABLE model_training.model_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.model_configs ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.tokenizer_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.datasets ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.dataset_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.dataset_language_stats ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.training_runs ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.training_run_datasets ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.training_metrics ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.training_jobs ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.checkpoints ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.evaluations ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.evaluation_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.model_deployments ENABLE ROW LEVEL SECURITY;
ALTER TABLE model_training.audit_logs ENABLE ROW LEVEL SECURITY;

-- READ policies: authenticated users can read all rows
CREATE POLICY model_versions_read ON model_training.model_versions
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY model_configs_read ON model_training.model_configs
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY tokenizer_versions_read ON model_training.tokenizer_versions
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY datasets_read ON model_training.datasets
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY dataset_versions_read ON model_training.dataset_versions
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY dataset_language_stats_read ON model_training.dataset_language_stats
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY training_runs_read ON model_training.training_runs
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY training_run_datasets_read ON model_training.training_run_datasets
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY training_metrics_read ON model_training.training_metrics
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY training_jobs_read ON model_training.training_jobs
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY checkpoints_read ON model_training.checkpoints
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY evaluations_read ON model_training.evaluations
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY evaluation_results_read ON model_training.evaluation_results
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY model_deployments_read ON model_training.model_deployments
  FOR SELECT TO authenticated USING (TRUE);

CREATE POLICY audit_logs_read ON model_training.audit_logs
  FOR SELECT TO authenticated USING (TRUE);

-- WRITE policies: only service_role can insert/update
CREATE POLICY model_versions_write ON model_training.model_versions
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY model_configs_write ON model_training.model_configs
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY tokenizer_versions_write ON model_training.tokenizer_versions
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY datasets_write ON model_training.datasets
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY dataset_versions_write ON model_training.dataset_versions
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY dataset_language_stats_write ON model_training.dataset_language_stats
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY training_runs_write ON model_training.training_runs
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY training_run_datasets_write ON model_training.training_run_datasets
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY training_metrics_write ON model_training.training_metrics
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY training_jobs_write ON model_training.training_jobs
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY checkpoints_write ON model_training.checkpoints
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY evaluations_write ON model_training.evaluations
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY evaluation_results_write ON model_training.evaluation_results
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY model_deployments_write ON model_training.model_deployments
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

CREATE POLICY audit_logs_write ON model_training.audit_logs
  FOR ALL TO service_role USING (TRUE) WITH CHECK (TRUE);

-- ---------------------------------------------------------------------------
-- Seed Data: ALONE Model 1 v1.0
-- ---------------------------------------------------------------------------

INSERT INTO model_training.model_versions (
  id,
  name,
  version,
  description,
  architecture,
  target_parameters,
  supported_languages,
  status
) VALUES (
  gen_random_uuid(),
  'ALONE Model 1 — General Intelligence',
  '1.0.0',
  'Foundation general intelligence model supporting 8 Indic + English languages. '
  'Architecture (Dense vs MoE) to be determined by benchmark comparison at prototype stage.',
  'undecided',
  30000000000,
  ARRAY['en', 'te', 'hi', 'ta', 'kn', 'ml', 'bn', 'mr'],
  'design'
)
ON CONFLICT ON CONSTRAINT model_versions_name_version_idx DO NOTHING;

COMMIT;
