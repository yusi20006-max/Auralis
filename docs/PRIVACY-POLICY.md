# Auralis Privacy Policy

**Effective date:** 2026-12-16  
**Application:** Auralis for Android  
**Package name:** `com.auralis.app`

This policy describes the current Auralis Android application. It should be reviewed whenever the app adds an account system, analytics, advertising, cloud synchronization, or another data-processing feature.

## 1. Summary

Auralis is an offline-first audio and podcast player. It does not require users to create an account. Based on the current Android source and declared runtime dependencies, the app does not include an advertising SDK or an analytics/crash-reporting SDK.

The app stores its library records, feed subscriptions, playback state and download-task information locally on the device. Audio files imported by the user and media downloaded for offline playback are stored on the device. Auralis does not operate a user account server or upload a user's local audio library to an Auralis backend.

## 2. Information stored on the device

Depending on the features used, Auralis may store:

- Podcast and episode metadata, including titles, descriptions, feed or Catalog identifiers, and source URLs.
- RSS/Atom subscription URLs and parsed feed metadata.
- Playback position and other playback/library state.
- Download task state, progress, expected file size and integrity hash when provided by a source.
- User-selected local media references and app-managed downloaded audio files.
- App preferences required to operate the player.

This information is used to provide the Library, subscriptions, playback, downloads and offline features. It is stored in the app's local storage. The app manifest currently disables Android app-data backup (`allowBackup=false`).

Auralis accesses user-selected files through Android's document/file selection mechanisms. The user chooses which files or folders to make available to the app. Auralis does not request broad access to all device files in its current manifest.

## 3. Network connections and third-party services

When network features are used, Auralis may connect to:

- The Auralis sample Catalog JSON hosted on GitHub raw content.
- Podcast and RSS/Atom feed hosts selected or configured by the user.
- Audio file hosts specified by Catalog entries or podcast episodes. Current sample Catalog audio URLs include Google Drive download links.
- Other media hosts explicitly referenced by a feed or source the user chooses to play or download.

These services are operated by third parties, not by Auralis. Their servers may receive ordinary connection and request information such as the device's IP address, request time, requested URL/path, user-agent or other protocol metadata, and may process that information under their own privacy policies and logging practices. Auralis does not control those third-party practices.

Auralis uses network access to retrieve feed/catalog metadata and requested audio. It does not intentionally send the contents of a user's local media library, local audio files, or playback history to the Catalog host.

## 4. Information Auralis does not currently collect

The current application does not provide:

- User registration or an Auralis account.
- In-app advertising.
- An Auralis analytics or crash-reporting service.
- An Auralis cloud backup or cross-device synchronization service.

This section describes the current app implementation and may change in a future version. Third-party feed, Catalog, and media hosts may independently log requests as described above.

## 5. Permissions

The current Android manifest declares permissions for:

- Internet access and network-state detection, to retrieve feeds, Catalog data and audio.
- Foreground services for media playback and data synchronization/download work.
- Notifications, to display playback or task status where supported by Android.
- Wake locks, to support ongoing playback or foreground work when needed.

The current manifest does not declare permissions for location, camera, microphone, contacts, SMS or phone-call logs.

## 6. Data sharing and sale

Auralis does not sell personal information. The app does not intentionally transmit locally stored library records, imported audio files or playback history to an Auralis-operated server. Network requests to third-party feed and media hosts are necessary for the online features a user chooses to use; those providers process the request data they receive under their own terms.

## 7. Retention and deletion

Local library records, subscriptions, playback state and app-managed downloads remain on the device until the user removes them through the app or clears/uninstalls the app, subject to Android storage behavior. Removing a subscription or library entry may not delete an independently imported or downloaded media file. Users should export or copy any audio they want to keep before uninstalling the app or clearing its data.

Third-party providers determine how long they retain server logs or other information collected through requests to their services. Auralis cannot delete records held by those providers.

## 8. Children

Auralis is a general-purpose audio player and does not knowingly collect personal information from children through an account or analytics system. Parents and guardians should supervise the feeds and audio sources added or accessed on a device.

## 9. Security

Auralis uses Android application sandboxing and HTTPS for its remote Catalog and media requests where the source supports HTTPS. Security also depends on the Android device, the selected feed/media providers, and the user's handling of downloaded or imported files. No method of local or internet storage/transmission can be guaranteed completely secure.

## 10. Changes to this policy

This policy may be updated when Auralis features or data practices change. The effective date at the top of this document will be revised when a material change is made. The policy in the version of the app distributed to users should be checked against the current public copy.

## 11. Contact

For privacy questions or requests concerning the Auralis app, use the repository's public contact route:

https://github.com/yusi20006-max/Auralis

Please do not post passwords, signing credentials, private audio, or other sensitive personal information in a public issue.
