# Build the APK without installing Android tools

This project includes a GitHub Actions workflow that builds the debug APK on GitHub's hosted runner. You do not need Android Studio, Android SDK, or Gradle on your computer.

## One-time setup
1. Create/sign in to a GitHub account at https://github.com.
2. Create a new **private** repository (recommended because this project relates to your wallet workflow).
3. In the repository, choose **Add file → Upload files**.
4. Upload the contents of this project folder (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/`, and `.github/`). Do not upload the outer ZIP as a single file.
5. Commit the upload to the `main` branch.

## Download the APK
1. Open the repository's **Actions** tab.
2. Select **Build THB Pay Auto Claim APK**.
3. Wait for the run to finish successfully (green check mark).
4. Open the completed run and find **Artifacts** at the bottom.
5. Download `THB-Pay-Auto-Claim-debug-APK` and extract the ZIP. It contains `app-debug.apk`.
6. Transfer `app-debug.apk` to your Android phone and install it. Android may ask you to allow installation from that file manager/browser.

## Important
A successful cloud build only means the source compiled. It does not prove that the Accessibility automation works with every THB Pay screen. Test with a low-risk situation first. The current service is experimental and deliberately pauses if it cannot confidently identify the selected wallet, OK button, or claim result. Do not rely on it for unattended live orders until it has been validated on your device.
