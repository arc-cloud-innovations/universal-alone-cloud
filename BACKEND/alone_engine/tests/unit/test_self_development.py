import os
import pytest
from app.self_development.project_locator import ProjectLocator
from app.self_development.project_scanner import ProjectScanner
from app.self_development.architecture_analyzer import ArchitectureAnalyzer
from app.self_development.backup_manager import BackupManager
from app.self_development.rollback import RollbackHandler
from app.self_development.manager import SelfDevelopmentManager


def test_project_locator_and_scanner():
    root = ProjectLocator.locate_trusted_project()
    assert root is not None
    assert os.path.exists(os.path.join(root, "pyproject.toml"))

    scanner = ProjectScanner(root)
    data = scanner.scan()
    assert data["total_files_scanned"] > 10
    assert len(data["core"]) > 0
    assert len(data["tools"]) > 0


def test_architecture_analyzer():
    analysis = ArchitectureAnalyzer.analyze_intent("add a command called alone health")
    assert analysis["subsystem"] in ("command", "health")
    assert len(analysis["relevant_files"]) > 0


def test_backup_and_rollback(tmp_path):
    # Setup mock file
    test_file = tmp_path / "mock_file.txt"
    test_file.write_text("ORIGINAL_CONTENT")

    backup_mgr = BackupManager(str(tmp_path))
    chk_id = backup_mgr.create_checkpoint(["mock_file.txt"])
    assert chk_id is not None

    # Modify file
    test_file.write_text("MODIFIED_CONTENT")
    assert test_file.read_text() == "MODIFIED_CONTENT"

    # Rollback
    rollback = RollbackHandler(backup_mgr)
    success = rollback.execute_rollback(checkpoint_id=chk_id)
    assert success is True
    assert test_file.read_text() == "ORIGINAL_CONTENT"


def test_self_development_workflow_and_safety():
    mgr = SelfDevelopmentManager()
    
    # 1. Inspection
    inspection = mgr.inspect_codebase()
    assert "Codebase verified" in inspection

    # 2. Test intentional failure rollback
    failure_res = mgr.execute_self_update(
        request="add experimental command",
        files_to_modify={},
        simulate_failure=True
    )
    assert failure_res["success"] is False
    assert "ROLLED BACK" in failure_res["report"]
    assert "Rollback: YES" in failure_res["report"]
