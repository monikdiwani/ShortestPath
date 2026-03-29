# shortestPath Android App

Android application for shortest-path navigation experiments using graph algorithms and map visualization.

## Tech Stack

- Java (Android)
- Gradle Kotlin DSL
- AndroidX
- OSMDroid
- Firebase Authentication

## Project Structure

- `app/` - Android application module
- `gradle/` - Gradle wrapper and version catalogs
- `build.gradle.kts` - Root Gradle configuration
- `settings.gradle.kts` - Project module setup

## Prerequisites

- Android Studio (latest stable)
- JDK 11
- Android SDK (configured through Android Studio)

## Setup

1. Clone the repository.
2. Open the project in Android Studio.
3. Create your local Firebase config file:
   - Copy your Firebase `google-services.json` into `app/`.
   - This file is git-ignored on purpose.
4. Sync Gradle.

## Build and Run

Use the Gradle wrapper:

```powershell
./gradlew.bat assembleDebug
./gradlew.bat test
```

Or run from Android Studio using a connected/emulated device.

## Notes

- Generated files and build outputs are ignored from version control.
- Keep secrets and signing keys out of git.

## Suggested Next Improvements

- Add screenshots under `project Images/` and reference them here.
- Add unit tests for graph and routing logic.
- Add CI workflow for build + test on pull requests.
