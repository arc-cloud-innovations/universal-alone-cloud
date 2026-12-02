# ALONE Model 1 — General Intelligence (Basic Level)

This module implements the **Basic Level** of **ALONE Model 1 General Intelligence**.

## Architectural Highlights

1. **One Shared Foundation Model**:
   - Both **Conversation Intelligence** and **Reasoning Intelligence** share **ONE** single foundation model neural network instance (`SharedFoundationNeuralModel`).
   - Managed via a strict singleton `FoundationModelLoader`.
   - Zero duplicated weights or multiple independent neural networks.

2. **Conversation Intelligence (Basic Level)**:
   - Natural Language Understanding (NLU) & Intent Classification.
   - General Question Answering, Concept Explanations, & Summarization.
   - Multi-Turn Conversation Context & Cross-Turn Reference (Pronoun) Resolution.
   - Dialogue State Management & Incomplete Query Handling.
   - Isolated Multi-User Conversation History Store.

3. **Reasoning Intelligence (Basic Level)**:
   - Problem Statement Understanding, Parameter Extraction, & Condition Decomposition.
   - Mathematical Reasoning with deterministic calculations (arithmetic, percentages, ratios, budgets).
   - Categorical Syllogistic Deductions & Cause-and-Effect Logical Reasoning.
   - Contradiction Detection & Non-Contradiction Axioms.
   - Analytical Reasoning & Option Comparisons.
   - Formal Answer Validation & Verification Guards.

4. **Shared Pipeline**:
   - `InferenceInterface`: Single unified facade for model generation.
   - `InputProcessor`: Sanitization, validation, length checking.
   - `CapabilityRouter`: Classifies queries into `CONVERSATION`, `REASONING`, or `COMBINED`.
   - `ContextPipeline`: Token budgeting and system prompt formatting.
   - `ResponseFormatter`: Standardized Markdown paragraphs, lists, and `Model1Response`.

## Directory Structure

```
model_1/
└── general_intelligence/
    ├── foundation/
    │   ├── model_config.py
    │   ├── tokenizer.py
    │   ├── model_loader.py
    │   ├── inference_engine.py
    │   └── model_health.py
    ├── conversation_intelligence/
    │   ├── language_understanding.py
    │   ├── dialogue_manager.py
    │   ├── context_manager.py
    │   ├── conversation_history.py
    │   └── response_generator.py
    ├── reasoning_intelligence/
    │   ├── problem_understanding.py
    │   ├── logical_reasoning.py
    │   ├── mathematical_reasoning.py
    │   ├── analytical_reasoning.py
    │   └── answer_validation.py
    ├── shared/
    │   ├── input_processor.py
    │   ├── capability_router.py
    │   ├── context_pipeline.py
    │   ├── response_formatter.py
    │   └── inference_interface.py
    ├── data/
    │   ├── conversation_schemas.py
    │   └── response_schemas.py
    ├── evaluation/
    │   ├── conversation_evaluation.py
    │   ├── reasoning_evaluation.py
    │   ├── context_evaluation.py
    │   └── benchmark_runner.py
    ├── tests/
    │   ├── test_foundation.py
    │   ├── test_conversation.py
    │   ├── test_reasoning.py
    │   ├── test_integration.py
    │   └── test_regression.py
    └── README.md
```

## Running Automated Tests

```bash
cd BACKEND/alone_engine
pytest model_1/general_intelligence/tests/ -v
```

## Running Baseline Benchmarks

```python
from model_1.general_intelligence.core import Model1GeneralIntelligence
from model_1.general_intelligence.evaluation.benchmark_runner import BenchmarkRunner

engine = Model1GeneralIntelligence()
report = BenchmarkRunner.run_full_benchmark(engine)
print(report)
```

