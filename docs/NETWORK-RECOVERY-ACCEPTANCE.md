# Network playback recovery: physical acceptance

**Recorded:** 2026-12-12  
**Device:** Redmi Note 12, Android 15  
**Tested build:** Release APK from GitHub Actions Run #868  
**Application:** 0.2.2 (versionCode 4), Room schema 4

## Implementation evidence

- Fix delivered by [PR #112](https://github.com/yusi20006-max/Auralis/pull/112), merged as `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f`.
- Recovery retries the same HTTP(S) stream from its previous playback position after Android reports a validated default network again. Local/content-URI playback is excluded.
- A pending retry is cancelled when the user pauses. Recovery runs only while playback intent remains active and the player is idle.
- JVM policy tests cover network failure/timeout and the pause-before-network-return guard.
- PR-head CI Run #867 on `bdc3dfea306346112e6e1948fe4f7e2564fb0144`: Unit tests **SUCCESS**; Build APKs **SUCCESS**.
- Post-merge CI Run #868 on merge SHA `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f`: Unit tests **SUCCESS**; Build APKs **SUCCESS**.
- Run #868 release artifact ID: `16613790853`; artifact ZIP SHA-256: `bf6057d5be60018404f8cd6eb1f95587689d51049b612ca8c8ae864d09670f55`.
- Extracted APK SHA-256: `aa09e4e8cb8b724060a7c876bf588a15c938199388a65b12f972b06625eac20b`. ZIP/APK archive integrity checks **PASS**.

## Owner-reported physical test results

The owner installed and tested the Run #868 release APK on Redmi Note 12 / Android 15:

| Scenario | Result | Acceptance evidence |
|---|---|---|
| 1. Restore internet after streaming interruption, without pressing Pause | **PASS** | Playback resumed automatically. |
| 2. Press Pause while offline, then restore internet | **PASS** | Playback did not start automatically. |
| 3. After the Pause scenario, press Play manually | **PASS** | Playback resumed manually. |

No additional observations were supplied.

## Acceptance decision

**NETWORK PLAYBACK RECOVERY: ACCEPTED (PASS)** for the tested Run #868 build on Redmi Note 12 / Android 15.

The three required behavioral assertions passed. This is owner-reported physical-device evidence, distinct from CI evidence. It does not establish compatibility across all Android devices/versions, and it does not change unrelated release gates.

## Remaining boundaries

- Android Auto Issues #38 and #44 remain deferred to the next app version; DHU/vehicle tests remain **NOT RUN**.
- Production signing, production hosting, paid infrastructure, public publishing and Play Store release remain **DEFERRED / NOT AUTHORIZED**.
- This acceptance applies to the network recovery behavior tested here, not overall production release readiness.
