-- ==============================================================================
-- ALONE AI ASSISTANT — Remove Mistral AI & Spark X Models Database Tables
-- Migration: 20261144_remove_mistral_and_spark_tables.sql
-- Project: rikhxcqwtnljurvrulyv
-- ==============================================================================

-- 1. DROP MODEL TRAINING SCHEMA & ALL ITS TABLES (CASCADE)
DROP SCHEMA IF EXISTS model_training CASCADE;

-- 2. DROP PUBLIC MODEL INFERENCE & TRAINING TABLES (Mistral AI & Model Runs)
DROP TABLE IF EXISTS public.training_trajectories CASCADE;
DROP TABLE IF EXISTS public.model_runs CASCADE;
DROP TABLE IF EXISTS public.model_latency_metrics CASCADE;

-- 3. DROP ANY SPARK / SPARK-X TABLES IF PRESENT
DROP TABLE IF EXISTS public.spark_models CASCADE;
DROP TABLE IF EXISTS public.spark_executions CASCADE;
DROP TABLE IF EXISTS public.spark_runs CASCADE;
DROP TABLE IF EXISTS public.spark_tasks CASCADE;
DROP TABLE IF EXISTS public.spark_x_models CASCADE;
DROP TABLE IF EXISTS public.spark_x_runs CASCADE;

-- 4. DROP MISTRAL SPECIFIC TABLES IF PRESENT
DROP TABLE IF EXISTS public.mistral_models CASCADE;
DROP TABLE IF EXISTS public.mistral_runs CASCADE;
DROP TABLE IF EXISTS public.mistral_executions CASCADE;
