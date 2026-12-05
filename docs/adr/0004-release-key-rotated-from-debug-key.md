# Release key rotated from the debug key

The V1.0 release APK is signed with a new release key that carries a signing lineage from the debug key (APK Signature Scheme v3 key rotation, `apksigner rotate` and `apksigner sign --lineage`). The user's Sheets and Ink live in the debug build (`com.violinsheet`, signed with this PC's debug key), and Android installs an update only over an app signed with the same key or one rotated from it. With the lineage, the release installs over the debug build as an update and keeps the data. Debug builds move to `com.violinsheet.debug` so they never replace the user's copy again.

## Considered options

- **Plain new release key:** standard, but the switch needs an uninstall, which deletes the user's data, and the app has no export or import.
- **Reuse the debug key as the release key:** simplest, but its password is public, and it lives in `~/.android`, where a new PC or SDK reinstall replaces it.
- **In-app export and import:** keeps the data across any key change, but it is a feature of its own, not in V1.0.

## Consequences

- The lineage file and the release key live outside the repo; losing the release key means no further update without an uninstall. The user keeps a backup.
- Key rotation needs Android 9+ (the app's minimum is 13).
- A Play Store release later can enrol this key (or its lineage) with Play App Signing.
