.PHONY: all help test test-backend test-android build-android build-macos clean

help:
	@echo "ALONE Project Makefile Targets:"
	@echo "  make test-backend   - Run Python backend test suites"
	@echo "  make test-model2    - Run MODEL_2 automated tests"
	@echo "  make build-macos    - Build macOS Stone Nexus agent binary"
	@echo "  make build-android  - Build Android debug APK"
	@echo "  make clean          - Clean transient build artifacts"

test-backend:
	PYTHONPATH="BACKEND/alone_engine:BACKEND/alone_engine/api" BACKEND/alone_engine/.venv/bin/pytest BACKEND/alone_engine/tests

test-model2:
	PYTHONPATH="BACKEND/brain:BACKEND/alone_engine:BACKEND/MODEL_2:BACKEND/MODEL_2/versions/v1/engine:BACKEND/MODEL_2/shared" BACKEND/alone_engine/.venv/bin/pytest BACKEND/MODEL_2/tests

build-macos:
	bash BACKEND/MODEL_3/scripts/build_macos_agent.sh

build-android:
	cd FRONTEND/ANDROID/alone && ./gradlew assembleDebug

clean:
	find . -type d -name "__pycache__" -exec rm -rf {} +
	find . -type d -name ".pytest_cache" -exec rm -rf {} +

