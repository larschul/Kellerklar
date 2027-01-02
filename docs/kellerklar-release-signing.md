# Kellerklar Android: permanent release signing

Starting with version 0.42 (version code 42), the owner explicitly chose a one-time signing key replacement. The original app ID remains `ch.kellerklar.local`. Install 0.42 once after backing up both installations; subsequently every update must use the pinned certificate below and a higher version code. The old standalone preview app is retired.

Pinned release certificate SHA-256: `70e20d93ab9c99698e0732ac90a7ef5699fa4b729f8c990b63600e057d679762`

The certificate is public; the private key and its passphrase are not. The owner-only recovery files are separately retained in the owner's private ChatGPT Library (not GitHub). Do not add these files, passwords or base64-encoded secrets to the repository, issue, public artifact or conversation. Their restore and unlocking were verified byte-for-byte after storage.

## Release checklist

1. Build and test the regular package with the Android CI workflow; use its signing-input artifact for the exact tested revision. Do not ship an ephemeral debug-signed APK.
2. Retrieve the authorized existing private signing material, never create a new key for a routine update. The signing alias is `kellerklar-release`. Use a protected working directory and pass the passphrase via a file, not a command line value or log.
3. Run `scripts/sign-kellerklar-release.sh apksigner.jar app-debug.apk keystore.p12 passphrase.txt Kellerklar-VERSION.apk`. The script rejects a certificate mismatch and a pre-existing output path. Verify the APK package and version with Android build tools (package `ch.kellerklar.local`, versionCode strictly increases).
4. Save the exact verified signed APK in the owner's private Library and provide the versioned file; never provide the debug signing input to the user.
5. Retain the same key and certificate for all further releases. Do not delete or replace the existing app for a normal update. Keep a verified JSON backup before updates.

A dedicated credential vault or GitHub Actions secrets, with restricted workflow access, is preferable for future automation; the current owner-only Library recovery is not a dedicated secret manager. The user must explicitly approve any credential upload to another service.
