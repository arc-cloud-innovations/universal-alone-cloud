---
name: alone-development
description: Connects Antigravity Agents to ALONE Digital AI Assistant tasks, authorized GitHub repository context, conversation synchronization, and user approval gates via alone-bridge-mcp.
---

# ALONE Development Skill

Use this skill whenever executing a development task submitted from **ALONE Android** through the **ALONE Antigravity Bridge**.

## Workflow

1. **Fetch Task & Context**: Call `alone_get_task` and `alone_get_repository_context` to verify the exact authorized repository, branch, and task ID.
2. **Enforce Permission Tier**:
   - `LOW` (read/analyze) and `MEDIUM` (modify files/branch/tests) proceed within the authorized repository only.
   - `HIGH` and `CRITICAL` (config/workflow/repo delete/irreversible actions) MUST call `alone_request_user_approval` and wait for explicit `APPROVED` status before executing.
3. **Stream Progress**: Publish meaningful milestones via `alone_publish_agent_event` and update task state via `alone_update_task_status`.
4. **Never Bypass Isolation**: Operate strictly inside the authorized GitHub repository workspace; never read or modify unrelated local host directories or print credentials.
5. **Submit Final Result**: Call `alone_submit_execution_result` with changed files, verification output, and commit SHA.
