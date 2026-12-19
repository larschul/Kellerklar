# Kellerklar – Android-only (0.1-alpha)

The Android-only delivery is a separate native Android module in `android/`. It does not require Cellarion's Docker services, a login, a hosting subscription, a network permission or a continuously running service. The original AGPL-3.0 Cellarion fork and the web proof of concept remain intact. The already-tested personal-peak algorithm is ported from `frontend/src/utils/personalPeak.mjs`; the other existing web features must be adapted to local storage rather than assumed to work automatically. This is a new local client, not the Cellarion hosted app or a clone of InVintory.

## Initial alpha

- One record per physical bottle (NV or vintage); manual input; search and consumption archive.
- Optional named rack and single slot; duplicate occupied slots are rejected case-insensitively; consuming a bottle frees its slot.
- Manually entered drinking window; optional preference-based subdivision (not a maturity prediction).
- Private tasting notes and CHF purchase price; summed known acquisition prices, not resale valuation.
- Photo attachment from Android's document picker after saving a bottle. JPEG compressed and stored locally, no external uploads. Direct camera capture, automatic OCR and label matching are not yet part of this version.
- Explicit JSON full backup/restore (including images, test limit 24 MB); restore replaces all records in one transaction. There is no automatic sync. Backups are plaintext. Save them outside the app and verify the restore with dummy data first.

Storage uses SQLite in app-private storage. OS automatic backup is deliberately disabled. Uninstall or Clear storage deletes the database. No real collection data should be entrusted to this alpha until install, backup/restore and a signed in-place update are proven on an Android device. Export before every alpha update. Debug APKs from ephemeral CI runners can have different signing keys and cannot reliably update each other. A private permanent signing key, a safe key backup and a tested migration strategy are required before beta. Never commit keystores or passwords to the public repository.

## Build and test

Requirements: JDK 17, Gradle 8.9, Android SDK Platform 35 and Build Tools 35.0.0. Android minimum 8.0 (API 26), target 35. From repository root:

```sh
mkdir -p /tmp/kellerklar-tests
javac -d /tmp/kellerklar-tests android/app/src/main/java/ch/kellerklar/local/Bottle.java android/tests/BottleTest.java
java -cp /tmp/kellerklar-tests ch.kellerklar.local.BottleTest
python3 android/tests/test_schema.py
gradle -p android --no-daemon :app:assembleDebug
```

APK: `android/app/build/outputs/apk/debug/app-debug.apk`. A successful build alone is not a device test.

### Manual alpha acceptance (dummy data only)
1. Install APK on a test Android phone, switch to airplane mode, start app without login.
2. Add a 2021 wine in rack A / slot 01, optional purchase price, notes and drinking window. Save. Add another bottle at A / 01 and check it is rejected.
3. Search by vintage and rack, mark first bottle consumed, add another at the freed location. Check archive and current totals.
4. Attach an image from Android storage, close and reopen app; check persistence and photo.
5. Export JSON to a safe local location. Add another bottle. Restore backup after confirmation; confirm exact previous inventory and photo.
6. Attempt invalid or duplicate-slot JSON restore; old inventory must survive. Test process recreation and device reboot.
7. Check application launch, UI and storage on the intended Xiaomi device, and in-place update with stable key before beta.

## Further implementation priority
1. First validate build, installation, data persistence and secure long-term updates. Add migration and large/streaming backups.
2. Camera capture and on-device OCR; user verification of producer, wine and vintage, optional registry lookup only with consent and under the source's terms.
3. Drinking window research with provenance, per-vintage suggestions, local alerts.
4. Visual rack grids and individual bottle positions, then 3D cellar view.
5. Collection value estimates with source/date and manual override; richer tasting notes/import.

The Android module is licensed under the repository's AGPL-3.0 license. It uses Android framework APIs and no online service by default.
