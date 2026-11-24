# Security & Execution Safety

ALONE implements a strict defense-in-depth model:

1. **No Arbitrary Shell Execution**:
   - The LLM cannot return raw shell commands or scripts.
   - LLM responses must adhere to strict JSON structured intents.
2. **Action Registry Allowlist**:
   - The Android `ActionExecutor` checks every intent against `ActionRegistry`.
   - Any unknown or unauthorized action is rejected with an audit log.
3. **Lockscreen Boundary**:
   - If the screen is locked, actions requiring active interactive unlock (such as opening private applications) are blocked with a clear prompt: `"Please unlock your phone first."`
4. **Dangerous Action Confirmation**:
   - Destructive commands (factory reset, file deletion, financial transactions) are gated behind explicit confirmation.
