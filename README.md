# SecondMemory Technical Documentation

SecondMemory is an offline-first Android app for capturing raw thoughts, then generating and viewing daily markdown summaries.

## Features


The application includes the following features:

- Adaptive top-level navigation for Raw Thoughts, Daily View, Weekly View, Settings, and Record Thought screens
- Launcher quick action (long-press app icon) to open Record Thought directly
- Home screen Quick Record widget for one-tap access to Record Thought (now includes app launch button)
- Dedicated Record Thought activity without navigation chrome
- Record Thought screen with on-device GenAI speech-to-text input and manual editing
- Speech recognition uses Google ML Kit GenAI Speech Recognition in basic mode, downloading its speech model when required
- Cursor-aware speech insertion at current cursor/selection
- Raw Thoughts browsing by date with edit and delete options (stored as daily JSON files)
- Daily View and Weekly View with summary cards for each day/week
- Daily and weekly summary detail screens with markdown rendering
- Users can edit the AI summarization prompt in Settings, allowing for personalized summary instructions 
- Support for multiple LLM connections, including local models ("Local Gen AI" / Gemini Nano on-device summaries via ML Kit GenAI Prompt API)
- Easily switch between any custom, local, or cloud LLM endpoints in Settings
- Settings screen with:
   - Google Drive sync toggle
   - Gemini API key save/test
   - Cloud summaries toggle (visible only when Gemini key exists)
   - Custom prompt editor for daily summaries
   - LLM provider/model/base URL selection
   - Master notification toggle with Sync Conflict Alerts and Daily Reminder sub-toggles, plus reminder time picker (default around 9:00 PM)
- Gemini-powered summary generation from raw JSON via Daily or Weekly View actions:
   - Summarize for today/this week
   - Summarize for a selected date/week (via calendar)
- Google Drive bidirectional sync for raw, daily, weekly, and monthly data with conflict resolution
   - Conflict files now stored in `data/conflict` on Drive only, with notification
- Background jobs using WorkManager:
   - Periodic Drive sync
   - Nightly daily summary regeneration (targets previous day)
   - Weekly summary job (Sunday 18:00, summarizes Monday–Sunday)
   - Daily evening reminder notification (offline-capable, with Record/Reflect actions and 3-hour recency guard)
   - Shared network constraints (sync/summaries) and exponential backoff
- Operation log history screen (from Settings) to audit sync, work, and settings events and stores 1000 log entries


## Architecture Overview

Layers:
1. `ui`: Compose screens, components, and navigation.
2. `domain`: repository contracts, models, speech-recognition contract, and LLM abstraction.
3. `data`: file repositories, DataStore settings/sync/operation-log repositories, speech-recognition and Gemini clients.
4. `util`: date/time and data path utilities.

Primary composition and dependency wiring:
1. [app/src/main/java/com/secondmemory/MainActivity.kt](app/src/main/java/com/secondmemory/MainActivity.kt)

Navigation graph:
1. [app/src/main/java/com/secondmemory/ui/navigation/AppNavHost.kt](app/src/main/java/com/secondmemory/ui/navigation/AppNavHost.kt)
2. [app/src/main/java/com/secondmemory/ui/navigation/AppDestination.kt](app/src/main/java/com/secondmemory/ui/navigation/AppDestination.kt)

## Data Model and Storage

Canonical storage root: `Context.filesDir/data`


Directory structure:
1. `data/raw` -> raw thoughts by day as `yyyymmdd.json`
2. `data/daily` -> daily summaries as `yyyymmdd.md`
3. `data/weekly` -> weekly summaries as `yyyymmx.md`
4. `data/monthly` -> monthly summaries as `yyyymm.md`
5. `data/conflict` -> conflict files (Drive only)

Directory bootstrap utility:
1. [app/src/main/java/com/secondmemory/util/AppDataPaths.kt](app/src/main/java/com/secondmemory/util/AppDataPaths.kt)

Raw thought JSON schema (current):
1. root object with `schemaVersion`
2. `thoughts` array
3. per item:
   - `id`
   - `timestampMillis`
   - `text`
   - `source` (`SPEECH` or `MANUAL`)

Raw thought repository:
1. [app/src/main/java/com/secondmemory/data/repository/JsonThoughtRepository.kt](app/src/main/java/com/secondmemory/data/repository/JsonThoughtRepository.kt)

Daily summary repository:
1. [app/src/main/java/com/secondmemory/data/repository/FileDailySummaryRepository.kt](app/src/main/java/com/secondmemory/data/repository/FileDailySummaryRepository.kt)


## Cloud Summary Flow (Custom LLM / Local Gen AI)

User flow:
1. Open Settings.
2. Select LLM provider (`Gemini`, `OpenAI`, `Anthropic`, `Groq`, `Custom / Ollama`, or `Local Gen AI`).
3. If using cloud/custom, enter and save API key (stored securely) and Base URL. If using `Local Gen AI`, no API key or URL is required (uses on-device Gemini Nano via ML Kit GenAI Prompt API, downloading model weights automatically if needed).
4. Optionally edit the daily summary prompt for personalized instructions.
5. Test LLM connection.
6. Enable Cloud Summaries toggle.
7. In Daily View, either tap `Summarize` for today or use `Calendar` to pick a specific date.
8. App reads `data/raw/yyyymmdd.json`, calls the selected LLM, writes `data/daily/yyyymmdd.md`. (*Note: Local Gen AI summary generation requires the app to be open in the foreground.*)

LLM abstraction (multi-provider ready):
1. [app/src/main/java/com/secondmemory/domain/llm/LlmSummaryClient.kt](app/src/main/java/com/secondmemory/domain/llm/LlmSummaryClient.kt)

Custom LLM implementation:
1. [app/src/main/java/com/secondmemory/data/llm/DefaultLlmSummaryClient.kt](app/src/main/java/com/secondmemory/data/llm/DefaultLlmSummaryClient.kt)

Settings repository and model:
1. [app/src/main/java/com/secondmemory/data/repository/DataStoreSettingsRepository.kt](app/src/main/java/com/secondmemory/data/repository/DataStoreSettingsRepository.kt)
2. [app/src/main/java/com/secondmemory/domain/model/AppSettings.kt](app/src/main/java/com/secondmemory/domain/model/AppSettings.kt)

Operation log repository and model:
1. [app/src/main/java/com/secondmemory/data/repository/DataStoreOperationLogRepository.kt](app/src/main/java/com/secondmemory/data/repository/DataStoreOperationLogRepository.kt)
2. [app/src/main/java/com/secondmemory/domain/model/OperationLogEntry.kt](app/src/main/java/com/secondmemory/domain/model/OperationLogEntry.kt)

## Drive Sync Flow

Drive sync engine:
1. [app/src/main/java/com/secondmemory/data/drive/GoogleDriveSyncClient.kt](app/src/main/java/com/secondmemory/data/drive/GoogleDriveSyncClient.kt)

Sync repository integration:
1. [app/src/main/java/com/secondmemory/data/repository/DataStoreSyncRepository.kt](app/src/main/java/com/secondmemory/data/repository/DataStoreSyncRepository.kt)


Current sync behavior (bidirectional sync):
1. Syncs app `data/` folders bidirectionally with Google Drive under `com.secondmemory/data`.
2. Covers `raw`, `daily`, `weekly`, and `monthly` directories.
3. Files only on local device are uploaded to Drive.
4. Files only on Drive are downloaded to local device.
5. Files on both sides use modified-time comparison with a small skew window (last-write-wins).
6. Conflict files are now stored in `data/conflict` on Drive only, and users are notified of conflicts.
7. **Deletion safety**: Files are never deleted from either location based on the state of the other. If a file is deleted locally, it is re-downloaded from Drive on next sync. If a file is deleted on Drive, it is re-uploaded to Drive on next sync. True deletion requires explicit deletion on both the device and Drive.

## Background Jobs (WorkManager)

Work scheduling:
1. [app/src/main/java/com/secondmemory/background/BackgroundWorkScheduler.kt](app/src/main/java/com/secondmemory/background/BackgroundWorkScheduler.kt)

Workers:
1. Drive sync worker: [app/src/main/java/com/secondmemory/background/DriveSyncWorker.kt](app/src/main/java/com/secondmemory/background/DriveSyncWorker.kt)
2. Daily summary worker: [app/src/main/java/com/secondmemory/background/DailySummaryWorker.kt](app/src/main/java/com/secondmemory/background/DailySummaryWorker.kt)
3. Daily reminder worker: [app/src/main/java/com/secondmemory/background/DailyReminderWorker.kt](app/src/main/java/com/secondmemory/background/DailyReminderWorker.kt)
4. Retry classifier: [app/src/main/java/com/secondmemory/background/WorkRetryPolicy.kt](app/src/main/java/com/secondmemory/background/WorkRetryPolicy.kt)

Registration point:
1. Scheduled during app startup in [app/src/main/java/com/secondmemory/MainActivity.kt](app/src/main/java/com/secondmemory/MainActivity.kt) and on settings changes


Job definitions:
1. Periodic Drive Sync
   - Unique name: `periodic_drive_sync`
   - Repeat interval: every 6 hours
   - Runs only when Drive sync is enabled in Settings
2. Daily Summary
   - Unique name: `nightly_daily_summary`
   - Repeat interval: every 24 hours
   - Initial alignment: next local 01:15
   - Target day: previous local day (for example, run at 01:15 on Apr 14 targets Apr 13)
   - Regenerates summary for that previous day when raw JSON exists
3. Weekly Summary
   - Unique name: `weekly_summary_job`
   - Runs every Sunday at 18:00
   - Summarizes data from Monday to Sunday of the same week
4. Daily Evening Reminder
   - Unique name: `daily_evening_reminder`
   - Repeat interval: every 24 hours (30-minute flex window), aligned to preferred local time (default 21:00)
   - Offline-capable (no network constraint); skips firing if a thought was recorded within the last 3 hours

Shared WorkManager policy (sync and summary jobs):
1. Network constraint: connected network required.
2. Backoff policy: exponential.
3. Retry base delay: 30 seconds.

## Screen Responsibilities


Raw Thoughts:
1. Date navigation (`Prev`, `Next`, `Today`).
2. List/edit/delete thoughts in selected day file.
3. FAB to Record Thought.
4. [app/src/main/java/com/secondmemory/ui/screen/rawthoughts/RawThoughtsScreen.kt](app/src/main/java/com/secondmemory/ui/screen/rawthoughts/RawThoughtsScreen.kt)

Record Thought:
1. Auto-start listening on open (permission-aware).
2. Live audio visualizer.
3. Manual edit field.
4. Speech insertion at cursor/selection.
5. Save to today's raw JSON.
6. [app/src/main/java/com/secondmemory/ui/screen/record/RecordThoughtScreen.kt](app/src/main/java/com/secondmemory/ui/screen/record/RecordThoughtScreen.kt)
7. Speech session state and lifecycle: [app/src/main/java/com/secondmemory/ui/screen/record/SpeechRecognitionViewModel.kt](app/src/main/java/com/secondmemory/ui/screen/record/SpeechRecognitionViewModel.kt)
8. GenAI speech implementation: [app/src/main/java/com/secondmemory/data/repository/GenAiSpeechRecognitionRepository.kt](app/src/main/java/com/secondmemory/data/repository/GenAiSpeechRecognitionRepository.kt)

Daily View:
1. List daily summary markdown files (`data/daily/*.md`) by day key.
2. Show metadata (raw thought count, summary word count, last summarized time).
3. Trigger summarization for today via `Summarize` FAB or for a selected day via `Calendar` FAB.
4. Collapse `Summarize` extended FAB text when the list is scrolled.
5. Open summary detail.
6. [app/src/main/java/com/secondmemory/ui/screen/dailyview/DailyViewScreen.kt](app/src/main/java/com/secondmemory/ui/screen/dailyview/DailyViewScreen.kt)

Weekly View:
1. List weekly summary markdown files (`data/weekly/*.md`) by week key.
2. Trigger summarization for the current or selected week.
3. Open weekly summary detail.

Daily/Weekly Summary Detail:
1. Render markdown content.
2. [app/src/main/java/com/secondmemory/ui/screen/dailyview/DailySummaryDetailScreen.kt](app/src/main/java/com/secondmemory/ui/screen/dailyview/DailySummaryDetailScreen.kt)
3. Markdown component: [app/src/main/java/com/secondmemory/ui/component/MarkdownText.kt](app/src/main/java/com/secondmemory/ui/component/MarkdownText.kt)

Settings:
1. Sync toggle.
2. Gemini key save/test.
3. Conditional cloud summary toggle.
4. Master notification toggle, Sync Conflict Alerts and Daily Reminder sub-toggles, and reminder time selector.
5. Operation logs entry point and screen.
6. [app/src/main/java/com/secondmemory/ui/screen/settings/SettingsScreen.kt](app/src/main/java/com/secondmemory/ui/screen/settings/SettingsScreen.kt)
7. [app/src/main/java/com/secondmemory/ui/screen/settings/OperationLogsScreen.kt](app/src/main/java/com/secondmemory/ui/screen/settings/OperationLogsScreen.kt)

## Permissions

Declared in [app/src/main/AndroidManifest.xml](app/src/main/AndroidManifest.xml):
1. `android.permission.RECORD_AUDIO`
2. `android.permission.INTERNET`
3. `android.permission.POST_NOTIFICATIONS`

Speech recognition is handled on-device through Google ML Kit GenAI Speech Recognition. The Record Thought screen checks whether the model is available, downloads it when needed, and then captures microphone input for live and final transcription. A Google Cloud Speech-to-Text fallback or provider switch is not currently implemented.

## Build and Run

Build debug APK:

```bash
./gradlew :app:assembleDebug
```

## CI/CD: Automated Build & Release Pipeline

This repository uses a [GitHub Actions](.github/workflows/android-deploy.yml) workflow for automated build, signing, and deployment:

- **Trigger:** Runs on every push to the `develop` branch.
- **Build:** Builds signed release APK and AAB artifacts using a secure, base64-encoded keystore (provided via repository secrets).
- **Changelog:** Extracts the latest release notes from [CHANGELOG.md](CHANGELOG.md) for use in releases and Play Store updates.
- **GitHub Release:** Automatically creates a prerelease on GitHub with versioned tag, APK, AAB, and changelog.
- **Play Store Release:** Uploads the AAB to the Play Store (track: `alpha` by default) using a service account key (provided via secrets).

**Required secrets:**
   - `KEYSTORE_BASE64`, `SIGNING_KEY_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` (for signing)
   - `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` (for Play Store upload)

**Required files:**
   - `app/build.gradle.kts` must define `versionName = "x.y.z"`
   - [CHANGELOG.md](CHANGELOG.md) must have a section for the current version


## Operational Notes

1. If Gemini key is not saved, cloud summary toggle is hidden.
2. If cloud summaries are disabled, Daily View summarize action will show a guidance message.
3. Daily summary markdown may be empty if generation fails or output is cleared.
4. Date keys are currently formatted as `yyyymmdd`.
5. Nightly background summary generation always targets the previous local day.

## AI/Contributor Guidance

Repository instructions for AI-assisted edits:
1. [AGENTS.md](AGENTS.md)
