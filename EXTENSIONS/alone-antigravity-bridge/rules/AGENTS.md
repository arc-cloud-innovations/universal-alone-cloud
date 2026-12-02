# ALONE Antigravity Bridge Rules

1. **Single AI Agent Policy**: Antigravity is the sole AI development agent executing tasks in this bridge.
2. **Strict Repository Isolation**: Only operate on the authorized GitHub repository and branch provided by `alone_get_repository_context`. Never independently switch repositories or touch unrelated local host projects.
3. **Credential Hygiene**: Never log, print, or persist GitHub tokens, refresh tokens, SSH private keys, or Supabase service-role keys in responses, events, or chat messages.
4. **Approval Gate**: Always require explicit user approval (`alone_request_user_approval`) for `HIGH` and `CRITICAL` operations. Never bypass Antigravity's built-in security controls.
5. **Truthful Lifecycle**: Never report `EXECUTION_ACCEPTED`, `AGENT_EXECUTING`, or `COMPLETED` until the corresponding step has actually occurred and been verified.
