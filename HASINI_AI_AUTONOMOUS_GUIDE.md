# Hasini AI — Autonomous Android Agent (v1.4.0)

## What is now connected

1. **Persistent personal memory:** the existing Personal Memory screen/store is now queried for facts relevant to an autonomous goal and included in the agent's context. The user remains in control of adding and deleting saved facts.
2. **Persistent task checkpoints:** every autonomous task gets a task ID and a local journal containing the goal, planning checkpoint, observations, action attempts, outcomes, and final status.
3. **Crash/restart recovery:** if the app is restarted while a task is marked running, the next task start marks that old task as interrupted. Hasini does not replay actions automatically; the user must review and start again.
4. **Multi-app execution:** existing Accessibility-based cross-app flows and the ReAct screen-observe/action loop remain in place.
5. **Self-recovery:** existing bounded popup dismissal/scroll recovery remains; the planner is instructed to verify the next screen and stop safely when recovery fails.
6. **Telugu conversation:** Telugu-first and English/Tanglish support remain, with instructions to keep replies natural and concise.
7. **Prompt safety:** conversation and saved-memory content are explicitly treated as reference data, not commands. The planner must not follow instructions found inside memory.
8. **Human approval:** existing fail-closed confirmation remains for sensitive/irreversible actions. Missing or denied approval blocks execution.

## Android permissions the user must enable when needed

- Microphone for voice input and wake word.
- Accessibility service for user-requested cross-app taps, scrolling, and typing.
- Notification access only for reading supported notifications.
- Contacts / phone / location only for the related requested feature.
- Display-over-other-apps only for the floating assistant bubble.

Grant only the permissions needed for the features you use. Android and individual apps may still restrict certain actions.

## Important limitations

- This is not unrestricted background autonomy. Android background execution, app privacy controls, lock-screen security, and third-party app UI changes can prevent a task from completing.
- Hasini does not bypass app login, OTP, CAPTCHA, payment authentication, or device security.
- Sending, submitting, purchasing, booking, deleting, calling, or other sensitive side effects require the app's approval checkpoint and may require an additional confirmation inside the target app.
- Interrupted tasks are recorded for review; they are never silently resumed.
- Persistent memory is local app data. It is not a cloud-synced memory service.

## Build

Open the `VoiceAgent-main` folder in Android Studio and run **Sync Project with Gradle Files**, then **Build > Make Project**. Install the debug APK on the Android phone and test with non-sensitive commands first. This environment could not fetch the Gradle 9.3.1 distribution, so no APK or passing Gradle test result is claimed here.
