.PHONY: setup test run-text run-voice clean check lint

VENV := .venv
PYTHON := $(VENV)/bin/python
PIP := $(VENV)/bin/pip

setup:
	@python3 -m venv $(VENV)
	@$(PIP) install --upgrade pip
	@$(PIP) install -r requirements.txt
	@$(PIP) install -e .
	@cp -n .env.example .env 2>/dev/null || true
	@echo "ALONE environment setup complete."

test:
	@$(PYTHON) -m pytest tests/ -v

run-text:
	@$(PYTHON) scripts/start.py --text

run-voice:
	@$(PYTHON) scripts/start.py --voice

check:
	@$(PYTHON) scripts/system_check.py

clean:
	@rm -rf __pycache__ .pytest_cache build dist *.egg-info *.db
	@find . -type d -name "__pycache__" -exec rm -rf {} +
