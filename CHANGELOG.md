# Changelog

All notable changes to this project will be documented in this file.

## Unreleased

- Added daily evening reminder notification (default around 9:00 PM) with **Record** and **Reflect** actions, customizable time in Settings (Material 3 clock/keyboard time picker), offline WorkManager scheduling, and a 3-hour thought recency guard
- Added **Sync Conflict Alerts** sub-toggle under Notifications in Settings (defaulting to ON when notifications are enabled) to independently control Google Drive sync conflict alerts

## 14.0

- Switched to local LLM
- Library Updates
- Crash fixes

## 13.0

- Replaced Android speech recognition with Google ML Kit GenAI Speech Recognition for on-device transcription
- Added "Local Gen AI" (Gemini Nano) support as an LLM provider option for on-device summary generation

## 12.0

- Crashfix for Google Play Store published version caused by Secured Shared pref

## 11.0

- Updated libraries

## 10.0

- Updated all libraries
- Changed target SDK to 37
- Removed continous recording (Now recording starts only one automatically)
- Improved recording error messages
- Redesigned Daily view UI

## 9.0

- Updated to markdown
- Removed infinite retries for No network connectivity
- Snackbar now dismisses immediately when a new one is added in queue
- Added indicator on summary when a new thought is added

## 8.0

- Add support for multiple LLM sources and custom prompt
- Improved settings page message (Remove special emoji characters)
- Added Weekly view and job for Sunday 18:00 (Summarize data from Mon-Sun same week)
- Conflic files now stored in data/conflict only on drive and shows notification
- Added notification toggle in settings 
- Added a fix to resolve infite syncing issue
- Daily and weekly sumary job now use background worker
- Widget now has a App launch button

## 7.0

- Add an option to customize summary prompt in settings
- Add CICD automation for building and deploying the app
- Key must be in secured shared preference
- Publish on google play store
- Add support for different LLM connections (including local models)

## 6.0

- Fixed Sync now issue (Removed deprecated credential logic in google drive call)
- Changed target SDK to 37

## 5.0

- Progaurd rules fixes

## 4.0

- Implemented CICD releases (Requires pushing to develop branch)
- Enabled minify for smaller build

## 3.0

- No Change

## 2.0 

- Initial release using Pipeline

## 1.0

- Initial release of the app.
