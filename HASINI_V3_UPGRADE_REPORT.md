# v3 source hardening
- Offline Gemma fallback receives bounded recent session context; deterministic offline knowledge remains first.
- Hands-free owner check now fails closed on missing audio; missing stored vectors no longer authenticate.
- Wake-word infrastructure errors use bounded backoff; normal silence remains responsive.
- CPU wake lock uses a six-minute lease renewed while active, released on service teardown; continuous listening still consumes battery.
- No new permissions or model weights added. Voice matching is not spoof-resistant biometric authentication.
- Full Gradle build and Android tests blocked by network/SDK availability. Run ./gradlew :app:assembleDebug :app:testDebugUnitTest on a connected Android development machine and test microphone/Doze behavior on device.
