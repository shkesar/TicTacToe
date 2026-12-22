# TicTacToe

A neon Tic-Tac-Toe game for **Android**, **iPhone**, the **web** and **desktop**. Game rules and session behavior are shared in Kotlin; Android uses Jetpack Compose, iPhone uses SwiftUI, and web and desktop share a Compose Multiplatform screen.

## Features
- **vs AI** with three difficulty levels:
  - **Easy:** random moves
  - **Medium:** takes wins, blocks yours, likes the centre
  - **Hard:** minimax, can't be beaten
- **2 Players:** local mode on one device
- **Scoreboard** for the session
- **Animations:**
  - X and O draw themselves in with a neon glow
  - a gold line sweeps across the winning row
  - the board shakes on a draw
- **Haptic feedback** on phones

## Project layout
| Path | What |
| --- | --- |
| `composeApp/src/commonMain` | Shared game logic, AI, preferences, and the `MobileGameSession` bridge |
| `composeApp/src/androidMain` | Android entry point and native Compose screen |
| `composeApp/src/iosMain` | iOS platform implementations used by the shared game session |
| `composeApp/src/desktopMain` | Desktop window |
| `composeApp/src/wasmJsMain` | Web entry point, page and browser storage/audio |
| `iosApp/iosApp` | Native SwiftUI screen and app entry point |
| `iosApp/project.yml` | Xcode project definition ([XcodeGen](https://github.com/yonaskolb/XcodeGen)) |

## Requirements
- JDK 17 or newer
- Android SDK (Android Studio installs it). Point to it with `ANDROID_HOME` or a `local.properties` file containing `sdk.dir=...`
- For iOS only: a Mac with Xcode 15+ and XcodeGen

## Android
```
gradlew assembleDebug
```
The APK is written to `composeApp/build/outputs/apk/debug/composeApp-debug.apk`. To install it, use one of these:
- Connect the phone with USB debugging on and run `adb install -r composeApp/build/outputs/apk/debug/composeApp-debug.apk`.
- Copy the APK to the phone and open it. You'll need to allow "Install unknown apps" for your file manager.

## Web
To run it locally with a development server:
```
gradlew :composeApp:wasmJsBrowserDevelopmentRun
```
To build the site, run `gradlew :composeApp:wasmJsBrowserDistribution`. The files are written to `composeApp/build/dist/wasmJs/productionExecutable` and can be put on any static web host. They must be served over HTTP; opening `index.html` directly from disk doesn't work.

The site is compiled to WebAssembly (Kotlin/Wasm), so it needs a browser with WebAssembly garbage collection, such as Chrome or Edge 119+, Firefox 120+ or Safari 18.2+. Each tab gets its own online identity, so two tabs can play each other.

## Desktop
```
gradlew :composeApp:run
```
To build an installer for the current OS (`.msi`, `.dmg` or `.deb`), run `gradlew :composeApp:packageDistributionForCurrentOS`.

### macOS (built in the cloud)
GitHub Actions builds `TicTacToe-1.0.0.dmg` on a Mac on every push to `master`. Download it from the run's **TicTacToe-macos-dmg** artifact, or from the GitHub Release for a version tag. The app is built for Apple Silicon (M1 and later).

The app is unsigned, so macOS will block it the first time you open it. To get past that:
- Right-click the app, choose **Open**, then confirm.
- Or run `xattr -dr com.apple.quarantine /Applications/TicTacToe.app`.

Signing and notarizing the app would remove that warning, but it needs a paid Apple Developer account.

## iPhone
iOS apps can only be compiled on macOS. GitHub Actions ([.github/workflows/main-artifacts.yml](.github/workflows/main-artifacts.yml)) builds an unsigned **iOS Simulator** app and IPA. On pushes to `master`, these are available as Actions artifacts. On a version tag, they are attached to a GitHub Release along with Android, macOS, and Windows builds.

The iOS simulator test suite runs on pushes to non-`master`/`main` branches ([.github/workflows/ios-tests.yml](.github/workflows/ios-tests.yml)), but not in post-merge artifact builds. Each test run uploads a Gradle profile report to help identify slow tasks.

To publish the first release, create and push a version tag on the commit you want to publish:
```
git tag v1.0.0
git push origin v1.0.0
```
The workflow builds every platform and creates a GitHub Release with the resulting files. The simulator app is for the iOS Simulator; the unsigned IPA cannot be installed on a real iPhone until it is signed.

**Run the CI build in the Simulator (on a Mac):**
```
unzip TicTacToe-ios-simulator.zip
xcrun simctl boot "iPhone 15"   # or open Simulator.app
xcrun simctl install booted TicTacToe.app
xcrun simctl launch booted github.shkesar.tictactoe
```

**Run on a real iPhone:** the app has to be signed.
- **With a Mac:** run `cd iosApp && xcodegen generate && open iosApp.xcodeproj`. Select your Apple ID team under *Signing & Capabilities*, plug in the phone and press Run. A free Apple ID works, but the install expires after 7 days.
- **From the command line:** find the phone's identifier with `xcrun devicectl list devices`, then run:
  ```
  cd iosApp && xcodegen generate
  xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Release \
    -destination 'generic/platform=iOS' -derivedDataPath build \
    DEVELOPMENT_TEAM=<team id> CODE_SIGN_STYLE=Automatic -allowProvisioningUpdates build
  xcrun devicectl device install app --device <identifier> build/Build/Products/Release-iphoneos/TicTacToe.app
  ```
- **From CI:** you need a paid Apple Developer account. Store a signing certificate and provisioning profile as GitHub secrets, then change the `xcodebuild` step to archive and export an `.ipa`.

## Online play

Online rooms use Firebase Anonymous Authentication and the Realtime Database. To enable them:
1. Create a Firebase project, add a Realtime Database, and enable **Anonymous** sign-in in Authentication.
2. Publish the rules in [`firebase/database.rules.json`](firebase/database.rules.json) to the Realtime Database.
3. Copy the project's Web API key and database URL into `FirebaseConfig.API_KEY` and `FirebaseConfig.DATABASE_URL` in [`FirebaseConfig.kt`](composeApp/src/commonMain/kotlin/github/shkesar/tictactoe/FirebaseConfig.kt).
4. Build and run the app on each device. Select **Online**, create a room, and share its 8-character code; your friend enters the code to join. The host plays X and the guest plays O. Classic, Infinite, and Ultimate use the same room flow.

The Web API key is a public client identifier, not a database password. Do not put a Firebase service-account key or database secret in the app. Keep the published database rules enabled; the rules limit room reads and turns to authenticated room members.

Rooms carry an `updatedAt` server timestamp. The [Clean up online rooms](.github/workflows/cleanup-rooms.yml) workflow runs daily and deletes rooms with no move for 24 hours, as the [privacy policy](composeApp/src/wasmJsMain/resources/privacy.html) promises. It needs the repository secret `FIREBASE_SERVICE_ACCOUNT`: a service account key (JSON) from Firebase console › Project settings › Service accounts. To check it without deleting anything, run the workflow by hand with **Only list stale rooms** ticked.

On Desktop, each running app process gets its own anonymous Firebase identity so multiple local instances can play one another. That identity is kept only for the lifetime of the process; Android and iOS continue to persist it across app restarts.

## Releasing to the stores
Store copy, screenshots and the answers to the stores' privacy and rating forms are in [`docs/store/`](docs/store/). The privacy policy and support page are published with the website.

**Version:** set `versionName`/`versionCode` in `composeApp/build.gradle.kts` and `MARKETING_VERSION`/`CURRENT_PROJECT_VERSION` in `iosApp/project.yml`. The build number (`versionCode`, `CURRENT_PROJECT_VERSION`) must go up with every upload.

**Website and privacy policy:** in the repository's Settings › Pages, set the source to **GitHub Actions** once. The [Website](.github/workflows/pages.yml) workflow then publishes `https://shkesar.github.io/TicTacToe/` on every push to `master`.

**Firebase rules:** after changing [`firebase/database.rules.json`](firebase/database.rules.json), publish it with `firebase deploy --only database` (or paste it into the console's Rules tab).

**Google Play:**
1. Create an upload key once and keep it, with its passwords, somewhere safe outside the repository:
   ```
   keytool -genkeypair -v -keystore ~/keys/tictactoe-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Add to `~/.gradle/gradle.properties` (not the project's):
   ```
   TICTACTOE_UPLOAD_STORE_FILE=/Users/you/keys/tictactoe-upload.jks
   TICTACTOE_UPLOAD_STORE_PASSWORD=...
   TICTACTOE_UPLOAD_KEY_ALIAS=upload
   TICTACTOE_UPLOAD_KEY_PASSWORD=...
   ```
   The same names also work as environment variables. Without them the release build is unsigned.
3. Build the bundle with `gradlew :composeApp:bundleRelease` and upload `composeApp/build/outputs/bundle/release/composeApp-release.aab` in Play Console. Opt in to Play App Signing, so Google holds the app signing key and this one is only the upload key.

New personal Play accounts must run a closed test with at least 12 testers for 14 days before releasing to production.

**App Store:** builds must come from Xcode 26 or later.
1. `cd iosApp && xcodegen generate && open iosApp.xcodeproj`
2. Under *Signing & Capabilities*, pick your team.
3. Choose *Any iOS Device*, then Product › Archive. In the Organizer, *Distribute App* › *App Store Connect* uploads it to TestFlight.

## Tests
```
gradlew :composeApp:desktopTest
```
These check the AI: Hard always draws against itself and never loses, and Medium takes wins and blocks yours.
