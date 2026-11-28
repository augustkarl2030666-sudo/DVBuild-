# R22 – Uncertain ADB completion

Guarded ADB execution requires the active project-local operation and the exact project serial. Exceptions and nonzero exit codes retain the pending marker even when caught by the caller; subsequent guarded ADB commands cannot be dispatched. The launcher uses the same operation lock. The ten new tests use mocked device calls; no physical ADB execution. The launcher still releases the lock after Popen and metadata publication; boot readiness and the remaining port-acquisition race are R23 scope. External processes and OS-level power loss are not covered. No automatic pending marker deletion.

Host: 427 pass, 13 skipped (12 Kotlin, 1 Windows); 0 fail in three disjoint groups. Static 32/32. Historical gate audit unchanged. See control/R22/PROGRESS.json for separated progress counters.
