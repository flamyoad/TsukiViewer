# Building and upgrading TsukiViewer

Use Android SDK platform 37.1, JDK 17 and the Gradle wrapper. Both distributions target Android 17 (API 37) and support API 23 and up.

| Android Studio variant | Interface | Library access |
| --- | --- | --- |
| `personalDebug` or `personalRelease` | Compose and XML | Direct files with all-files access on Android 11 and up |
| `playDebug` or `playRelease` | XML | Android's folder picker and persisted read access |

## Update a personal debug installation

Select **personalDebug** in Build Variants or build it with `./gradlew :app:assemblePersonalDebug`. Both flavors share the application ID `com.flamyoad.tsukiviewer`. Installing Play debug over personal debug replaces the personal build.

Before updating, compare the installed package, signer and version code against the candidate. Use the original debug keystore and an equal or higher version code. Stop if the installer asks to uninstall. Keep app data intact. Once Room upgrades the database to version 11, an older build that only understands version 10 cannot open it.

## Reconnect a Play library

Choose **Choose folders** when prompted. Tap a saved folder, select its matching directory and grant access. Selecting a parent covers its nested books. If Android blocks the parent, choose each accessible subfolder separately. For example, reconnect `Download/Manga` and `Download/Comics` in separate picker visits.

Confirm a different location only if the books have the same relative paths inside it. Otherwise use **Add separately**. Unavailable books keep their saved records. Use **Rescan folders** on the local library screen after adding books.

## Check a release locally

```sh
./gradlew :core:testDebugUnitTest :app:testPersonalDebugUnitTest :app:testPlayDebugUnitTest
./gradlew :app:bundlePlayRelease -x :app:uploadCrashlyticsMappingFilePlayRelease
```

The second command skips the Crashlytics mapping upload for local verification. Check the merged Play manifest for storage permissions and Compose entry points. Before publishing, assign a version code above the previous Play release and sign the bundle with the correct upload key.
