# Install Reo Music on Android

Use Android 7 or later. The GitHub build produces one universal test APK.

## Download the app

1. Sign in to GitHub in your phone's browser and open [Reo Music Android](https://github.com/Arjun2006-pro/musicreo/actions/workflows/android.yml).
2. Select a successful run on `main`. Under **Artifacts**, tap **ReoMusic-debug**.
3. Extract the ZIP in your Files app. Open **ReoMusic-debug.apk** and follow Android's installation prompts.
4. Open **Reo Music** and finish setup. You can try the app without signing in.

Artifacts expire after 30 days. A repository maintainer can use **Run workflow** on `main` to generate a new one. The build summary includes the APK's SHA-256 digest. Compare it with the extracted APK if you verify the download.

## Update and uninstall

The debug app ID is `com.reomusic.app.debug`. It has separate storage from Metrolist and the Reo Music release package, `com.reomusic.app`.

GitHub-hosted builds can use different debug signing keys. Android requires matching keys for an in-place update. If it refuses an update, keep your existing installation until you export your library backup and save any files you need outside the app. Uninstalling removes the app's private data.

The in-app updater reads [this repository's releases](https://github.com/Arjun2006-pro/musicreo/releases). It cannot install a debug artifact from Actions.

## Troubleshooting

- **No download link**. Check that you're signed in, the run finished successfully and the artifact hasn't expired.
- **Only a source ZIP**. Use the Actions page above. The repository's older ZIP contains source code.
- **The app closes on startup**. Include the Android version, phone model and workflow run in a [bug report](https://github.com/Arjun2006-pro/musicreo/issues). Remove account information and tokens before sharing logs.
