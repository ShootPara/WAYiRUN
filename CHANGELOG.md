# 1 Changelog

This file records user-visible and architecture-level changes. Detailed milestone evidence remains under `docs/history/`.

## 1.1 Version 1.2.0

December 3, 2026.

- Choose miles or kilometers on New Run. Android requests applicable permissions when starting, and timed runs work without distance permissions.
- See GPS, step, or time-only tracking separately from the saved run's sync status.
- Finish by confirming a tap or swiping while paused. The saved summary brings the photo and Done actions above the details.
- Keep a photo on the run, save a JPEG file, or confirm sharing. Exports include more readable temperatures.
- Open recent runs offline on Android. Web history puts an Open button on each run and groups bulk deletion under Manage runs.

## 1.2 Version 1.1.0

Released December 3, 2026.

- Run photos open with the front camera when available. Retakes start there too, and dual-camera phones can switch lenses.
- Newly rendered photo routes have a bright green center and a narrow dark outline.
- Removed AI coaching, bundled encouragement, API-key controls and web replay. Timed cues, splits and earned achievements continue to work.
- Published the owner-signed APK on GitHub Releases. The production app checks for updates on New Run and in Settings, verifies the download and opens Android’s in-place installer.

- Reorganized repository documentation into current authority and indexed historical evidence.
- Reconciled current-facing documentation with the Version 1.0 Android and Worker source.

## 1.3 Version 1.0.0

Release date: 2026-10-07

### 1.3.1 Added

- Android outdoor GPS, indoor step/stride and time-only run tracking.
- Foreground tracking, recovery, pause, auto-pause, goals, splits and announcements.
- Google identity with explicit ownership of local and synchronized runs.
- Private browser history, detailed archives, CSV export and deliberate deletion.
- Per-account AI coaching with durable requests, saved results and audio replay.
- Achievements, end-of-run photos, weather context and route overlays.
- Private-by-default run publication with unsharing and independent photo visibility.
- Health Connect export of completed exercise sessions and distance.
- Separate guarded development and production Worker/D1 environments.
- Owner-controlled Android release identity and signing.

### 1.3.2 Changed

- Replaced basemap-backed route presentation with provider-independent route geometry.
- Removed automatic control of external music playback; WAYiRUN opens a playlist and only ducks audio for its own cues.
- Replaced earlier auto-pause candidates with detector/GPS evidence rules.
- Separated production resources from the preserved development environment.

### 1.3.3 Distribution

Version 1.0 is prepared for owner-signed direct APK distribution. Google Play publication is deferred. The release date remains unset until the owner chooses to mark the release.
