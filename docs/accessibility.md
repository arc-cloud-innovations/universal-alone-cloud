# Android Accessibility Service

`AloneAccessibilityService` provides a safeguarded system-level automation and state observation layer.

## Responsibilities
- Performs global actions such as `GLOBAL_ACTION_HOME`, `GLOBAL_ACTION_BACK`, and `GLOBAL_ACTION_RECENTS` to cleanly dismiss or manage applications.
- Observes window transition events (`TYPE_WINDOW_STATE_CHANGED`) to verify application launch without polling heavy process tables.
- Does NOT attempt to bypass device lockscreens or user authentication.
