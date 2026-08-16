# DIANA Project Instructions

## Architecture & Conventions
- --Memory Management:-- Use `wMemoryManager.java`(singleton) for all persistence.
  - `SharedPreferences`: Key-value settings.
  - `diana_profile.json`: Analyzed operator profile.
  - `diana_log.json`: Rolling event log (7 days).
- --Coding Standards:--
  - **Java Only:** No Kotlin.
  - **No Lambdas:** Use anonymous classes (AIDE compatibility).
  - *(Libraries:** Standard Android, Java, and org.json only. No external dependencies.
- **Error Handling:** Always use try-catch for file I/O and JSON, log via `DianaMemory` tag.
