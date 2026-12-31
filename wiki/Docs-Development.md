🇪🇸 [Leer en español](Proyecto-Desarrollo.md)

# Development

## Building

You need JDK 21 and the Android SDK 37.1.

```
git clone https://github.com/NOAFS/healthConnect-game.git
cd healthConnect-game
./gradlew :app:assembleDebug
```

The app runs on Android 9 (API 28) or later. It is written in Kotlin with Jetpack Compose. Exact versions are in [`libs.versions.toml`](https://github.com/NOAFS/healthConnect-game/blob/main/gradle/libs.versions.toml).

That APK is RPHealth Debug: it installs next to RPHealth, with its own game, and you can tell it by its name and the label on its icon. In *Settings* it has tools to make up health data, skip hours and try tasks by hand. Its cloud copies end in `.rphealth-debug`, so it never touches those of RPHealth, even in the same folder. Urdimbre connects to only one game: connecting RPHealth Debug disconnects RPHealth.

## Testing

```
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
```

- `core` tests the rules, the balance and the translations.
- `app` walks through the whole app with Robolectric and leaves screenshots in `app/build/capturas`.
- GitHub also tests the connection with Urdimbre on virtual phones with Android 9, 11, 14 and 16.

## Contributing

- [Issues](https://github.com/NOAFS/healthConnect-game/issues) and pull requests against `main` are welcome.
- Code comments, test names and commits are in Spanish. Test names go without accents, because Gradle can fail to write the report with them.
- Any text the player sees goes in both languages.
- The privacy policy is in `PRIVACY.md` and also inside the app. Change both together.
- Your contribution is published under the GPL-3.0 or later.

## Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Update the documentation and this wiki.
3. Write the release notes in `fastlane/metadata/android/{es-ES,en-US}/changelogs/<versionCode>.txt`.
4. Merge into `main`, wait for CI and run the *Firmar una versión* workflow with the number of that CI run. The key only exists in GitHub's secrets: see [firma.md](https://github.com/NOAFS/healthConnect-game/blob/main/docs/firma.md).
