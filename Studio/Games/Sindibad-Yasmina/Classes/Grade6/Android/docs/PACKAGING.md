# Packaging the native Android app

How to build, sign, version and install the Grade 6 app. All commands run from
`Studio/Games/Sindibad-Yasmina/Classes/Grade6/Android`. Nothing here launches the
game; installing on a phone is the owner's step.

## Requirements

- JDK 17 or newer for Gradle (verified with JDK 25).
- Android SDK with `platforms;android-37.1` and `build-tools;37.0.0`. Set
  `ANDROID_HOME`, or write `sdk.dir=/path/to/Sdk` in `local.properties` (ignored by git).
- The checked-in Gradle wrapper (9.9.4, with its distribution checksum). The first
  build downloads the dependencies pinned in `gradle/libs.versions.toml`.
- Node 22.18+ only to re-import content (`tools/`), never to build the APK.

## Build

```sh
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug   # tests, lint (aborts on any error), debug APK
./gradlew :app:assembleRelease                                        # optimised release APK (R8 + resource shrinking)
./gradlew --stop                                                      # free the build daemon's memory afterwards
```

| Build | Output | Signed with |
| --- | --- | --- |
| Debug | `app/build/outputs/apk/debug/app-debug.apk` | the local debug key (`~/.android/debug.keystore`) |
| Release, no keystore given | `app/build/outputs/apk/release/app-release-unsigned.apk` | nothing: it cannot be installed until signed |
| Release, keystore given | `app/build/outputs/apk/release/app-release.apk` | the release key |

Both packages hold native libraries for 64-bit ARM (`arm64-v8a`) only; they do not
install on 32-bit ARM or x86 devices or emulators. Sizes and what is inside them:
[RELEASE-READINESS.md](RELEASE-READINESS.md#6-apk-size-and-performance-budget).

The GitHub workflow `.github/workflows/grade6-android.yml` builds the same two APKs on
every qualifying pull request and uploads them as artifacts
(`sindibad-grade6-debug`, `sindibad-grade6-release-unsigned`). CI never holds the
release key.

## Sign a release

The release key is **never committed**. `*.jks` and `*.keystore` are ignored by
`Android/.gitignore`; keep the keystore outside the repository and back it up: an
app updated on a phone must be signed with the same key forever.

1. Create the key once (owner):

   ```sh
   keytool -genkeypair -v -keystore ~/keys/sindibad-release.jks -alias sindibad \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Give Gradle its location and passwords, either in `~/.gradle/gradle.properties`
   (your home, not the project's `gradle.properties`):

   ```properties
   sindibad.storeFile=/home/you/keys/sindibad-release.jks
   sindibad.storePassword=…
   sindibad.keyAlias=sindibad
   sindibad.keyPassword=…
   ```

   or as environment variables for one shell or a CI secret:
   `SINDIBAD_STORE_FILE`, `SINDIBAD_STORE_PASSWORD`, `SINDIBAD_KEY_ALIAS`,
   `SINDIBAD_KEY_PASSWORD`.

3. `./gradlew :app:assembleRelease` then writes the signed
   `app/build/outputs/apk/release/app-release.apk`. Check it:

   ```sh
   $ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```

Alternatively, sign an unsigned APK by hand:

```sh
$ANDROID_HOME/build-tools/37.0.0/zipalign -P 16 -f 4 app-release-unsigned.apk app-release-aligned.apk
$ANDROID_HOME/build-tools/37.0.0/apksigner sign --ks ~/keys/sindibad-release.jks --out app-release.apk app-release-aligned.apk
```

## Google Play closed testing

From version code 18, the application ID is `studio.sindibad.sindiyasmina`, matching
`sindiyasmina.sindibad.studio`. Earlier builds with `org.sindibad.android` keep their
own local profiles and can remain installed. The Kotlin namespace stays unchanged.

Run `./gradlew :app:bundleRelease` with the upload key configured above. Verify
`app/build/outputs/bundle/release/app-release.aab` with `jarsigner -verify` and
`bundletool validate`. Check the application ID before the first Play upload.
Keep the upload key and its password outside the checkout and back them up securely.
Play App Signing manages the app signing key separately.

[Privacy policy](https://sindiyasmina.sindibad.studio/privacy.html) ·
[Terms of use](https://sindiyasmina.sindibad.studio/terms.html)

## Versioning

`app/build.gradle.kts` holds `versionName` and `versionCode`
(what Android compares on update). Every feature issue bumps the minor version and
`versionCode` by one: 0.11.0 (11) for the 3D islands (#8), **0.12.0 (12)** for this
release-readiness audit (#15). On 2026-12-27 the owner
renamed the version to **0.9.0-beta (14)**, with Android 10 (API 29) as the minimum: the name went
back from 0.12.1, the code still went up. `versionCode` must only grow; Android refuses to
install a lower one over a higher one without uninstalling (which deletes the
children's progress).

## Install with adb (owner)

```sh
adb devices                                   # the phone, with USB debugging on
adb install -r app/build/outputs/apk/debug/app-debug.apk        # -r keeps the saved progress
adb install -r app/build/outputs/apk/release/app-release.apk    # a signed release
```

- A debug build and a release build have **different signatures**: switching from
  one to the other needs `adb uninstall studio.sindibad.sindiyasmina` first, and that deletes
  the local profiles (backups are disabled on purpose, see RELEASE-READINESS.md §5).
- `INSTALL_FAILED_NO_MATCHING_ABIS` means the device is not 64-bit ARM.
- Without adb: copy the APK to the phone and open it (allow "install unknown apps"
  for the file manager).
