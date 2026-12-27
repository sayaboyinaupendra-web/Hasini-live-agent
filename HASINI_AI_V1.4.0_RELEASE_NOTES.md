# Hasini AI v1.4.0 — Persistent Agent Core

## Added
- Local persistent task journal: task goal, language, step, action, result, timestamps, and final status.
- Interrupted tasks are marked for review after the next task begins; Hasini never auto-resumes an interrupted task.
- Autonomous ReAct runner now injects relevant user-saved memory facts into the planner context.
- Task IDs and final task status are included in the exported execution JSON.
- Planner prompt now explicitly checks prerequisites, missing information, action verification, and safe recovery.
- Memory and conversation content are explicitly treated as reference data, not executable instructions.
- Background/future actions are not scheduled unless the user explicitly asks and approves the schedule.
- Version metadata updated to 1.4.0 / Hasini AI.

## Existing capabilities retained
- Telugu / English voice conversation and wake-word services.
- Accessibility-based multi-app interaction and existing cross-app workflows.
- Existing personal memory management UI and sensitive-action approval policy.
- Existing bounded self-recovery and loop limits.

## Safety
- Sensitive actions still fail closed when an explicit approval callback is missing or denied.
- Interrupted workflows are journaled for review, not automatically replayed. Sending, submitting, paying, deleting, or booking must be approved at the relevant checkpoint.

## Build status
- Source ZIP generated and ZIP integrity checked.
- Gradle build/tests could not run in this environment because the Gradle distribution host was unreachable. Build and install verification remain required in Android Studio.
