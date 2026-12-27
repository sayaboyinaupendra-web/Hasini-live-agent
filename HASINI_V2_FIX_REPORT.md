# Hasini AI v2.0 – source fix report

## Fixed
- ConversationMemory: explicitly use java.util.ArrayDeque, resolving the standalone Kotlin compiler error on addLast.
- WakeWordService: route exact local conversational intents to HasiniConversation after existing shortcut and payment handling, matching the in-app path. Preserve conversation memory, TTS preference and follow-up listening.
- Add unit cases for mixed device commands, empty input, Tanglish and punctuation.
- CI now requests unit tests and debug APK together via the checked-in Gradle wrapper.

## Verification
- Standalone Kotlin compilation: HasiniConversation.kt and ConversationMemory.kt passed with local coroutines dependency.
- JVM smoke runner: 16 assertions passed (conversation matching, command exclusion, memory capacity and clear).
- XML: 13 source XML files parsed successfully.
- Full Gradle unit tests and assembleDebug: blocked before build by UnknownHostException while downloading Gradle 9.3.1. Android SDK/device runtime not verified. No APK is included.
- Version metadata and existing dependencies are unchanged. This is not a guarantee of a completely error-free project.
