# Hasini AI — Autonomous Agent Upgrade (v1.3.0)

## What changed in this upgrade

- The app's user-facing name and accessibility/notification labels now use **Hasini**.
- Added a centralized `ActionSafetyPolicy` for actions that can cause external side effects or expose private data.
- The ReAct execution loop now **fails closed**: if an action needs approval but the confirmation callback is unavailable, Hasini blocks the action instead of executing it.
- Explicit approval is required for SMS, email composition, message replies, WhatsApp chat opening, calls, ending calls, uninstall, lock-screen, calendar creation, submission, local-device control, payment/order targets, and irreversible on-screen buttons.
- Added unit tests for approval-required actions and harmless navigation.
- Bumped app version to 1.3.0 (versionCode 2 for local builds).

## How the autonomous flow works

1. **Understand** — interpret the Telugu/Tanglish/English goal.
2. **Plan** — create a multi-step plan using the configured AI provider.
3. **Observe** — inspect the current app/screen through the enabled Android Accessibility Service.
4. **Act** — execute permitted navigation and input steps, one at a time.
5. **Verify** — observe the result and decide whether to continue, recover, or stop.
6. **Approval checkpoint** — pause before sensitive or external side-effect actions.
7. **Report** — summarize completed, failed, blocked, and remaining steps.

## Android setup required

- Install the app and open it once.
- Configure an AI provider key in Settings for cloud planning; offline functions remain subject to the installed offline model/features.
- Enable Hasini's Accessibility Service only if you want screen interaction automation.
- Grant microphone, notification, contacts, phone, location, or overlay permissions only for features you intend to use.
- Keep Android confirmation dialogs enabled. Android does not permit a normal third-party app to silently control every system setting or bypass protected screens.

## Safety boundaries

Hasini must not bypass Android security prompts, biometric/PIN locks, banking app protections, CAPTCHA, or app permission dialogs. Payment, purchase, transfer, message sending, deletion, publishing, and submissions must remain behind an explicit confirmation step. Accessibility-based UI automation can vary by app version and may fail; review the screen before approving consequential actions.

## Build verification

The source and unit tests were updated. Gradle test execution could not be completed in this environment because the Gradle distribution host was unreachable (`UnknownHostException: services.gradle.org`). Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` in Android Studio or an environment with Gradle distribution access before installing on a phone.
