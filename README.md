# Weightlifting Tracker

`Weightlifting Tracker` is a native Android app for lifters who want the speed of a paper log with the structure and visibility of a modern training app. It is built to make workout logging fast during training while preserving clean historical data for progress tracking, analytics, and future planning.

The app is local-first and offline-first. You do not need an account, and the local database is the source of truth.

## What the app does

The MVP is centered around a reusable workout rotation and fast active-workout entry:

- Seed and manage a 4-day lifting split
- Create and reuse an exercise library and equipment library
- Build workout templates from library items instead of re-entering exercises repeatedly
- Start a workout from a template while preserving a historical snapshot of the plan
- Log sets with load, reps, completion state, notes, and optional effort metrics
- Show prior-session values inline during training
- Show bar weight separately from entered load, plus the combined lifted total
- Track history, exercise trends, volume, estimated 1RM, and workout consistency
- Export data as JSON or CSV

## Product goals

The app is designed around a few core ideas:

- Fast logging matters most
- Templates and logged sessions must stay separate
- Exercises and equipment should be reusable library objects
- Data should remain reliable offline
- Progress should be visible without digging through logs

## Main screens

### Today / Plan

This is the primary entry point. It can:

- Suggest the next day in the rotation
- Show active templates in the split
- Start a Quick workout without a template. Select lifts in training order, then tap Start workout. Quick sessions appear in History and Analytics without advancing the rotation.
- Discard a stale session directly from Today after confirmation. This excludes it from History and keeps all library entries.
- Resume an in-progress workout
- Start a new workout in one tap when no workout is open. If there were multiple unfinished sessions from an older version, finish or discard each in turn.

### Template detail and template editor

Templates define future plans. They are not historical logs.

- View the plan for a workout day
- Add multiple exercises from the library. Numbered selections follow tap order, including across searches. Tap a selection again to remove it. New creates a reusable exercise and adds it to your picks.
- Create new exercises inline if needed
- Reorder, edit, duplicate, archive, or delete templates

### Active workout

This is the most important screen in the app.

- **One exercise** is the default. Use the bottom Previous and named Next buttons, progress rings or Plan to move around. Switch to **Full workout** at any time. Both modes edit the same sets and remember the last view and effort-field preference across sessions.
- **Skip lift** preserves existing sets and sends the exercise to the end of the unfinished queue. Jump back from the progress rings or the finish confirmation. Adding exercises jumps to the first new lift.
- Pause from the header or return to Today to pause the training clock. Resume the timer when ready. Gaps of 6 hours or more since the last timer start or checked set require confirmation and do not count toward training time. An older workout without any timing checkpoints cannot recover time spent before such a gap.
- On finish, review training time, checked sets, exercises, total volume and records. Comparisons use the same template or a quick workout with the same logged exercises.
- See a collapsible summary of the day’s planned exercises at the top
- Enter set data with large weight/reps fields
- See previous performance inline
- Tap a numbered progress ring or a row in Plan to jump to an exercise
- Tap Use last workout on an exercise to fill matching empty rows from the most recent session. Set numbers must match. Edited rows, template loads, notes, effort, completed rows and changed equipment or tracking modes are protected. Current bodyweight stays unchanged. Check each set after performing it.
- Tap the timer in the workout header to choose a rest interval from 30 seconds to 5 minutes or turn it off (default). Checking a set starts a countdown. Use +15 s or Skip. The countdown uses a saved deadline across an app restart and shows completion in the workout, without background alarms.
- Repeat copies the last checked working set into a compatible row, or adds one when indicated. Effort, notes and checkmarks are never copied. The highlighted row has quick load adjustments using the increment in Settings.
- **Settings > Workout shortcuts** offers optional next-row preparation and automatic advancement after a lift's last set. Both are off by default.
- Open a set's three-dot menu to adjust the load by the configured increment, add a note or remove a set
- See bar weight, entered load, and total lifted weight together
- Toggle effort tracking on or off so RPE/RIR only take space when needed
- Check a record set to see a trophy, improvement and a brief comparison with your previous best. Undoing or correcting the set recalculates the badge. Finish shows a record count and History keeps the winning set marked.
- Autosave after meaningful edits

### History

- Browse completed sessions
- Filter by time range and search by date, workout name, focus, equipment or exercise
- Open a completed session snapshot exactly as it was logged
- Tap Use as template to build a new plan from completed exercises, set counts and original targets. Review current library details, edit the name and save. Prior notes and loads stay out of the new plan.

### Analytics

- View workout count and consistency
- Open **Lift progress** to compare each lift's latest best set with its previous result. Filter the latest results by **New PRs** or **Below best**, or tap a card to open its history. The benchmark shows a previous best to match or one more rep or second to beat the current best.
- Review weekly volume
- Track best-set and estimated 1RM trends
- Drill into an exercise’s recent history

### Library

- Create reusable exercise records once
- Create reusable equipment records once
- Archive items without breaking history
- Reuse library items across templates and future workouts

### Settings

- Choose `lb` or `kg`
- Default to imperial-friendly settings
- Set default bar weight and plate increment
- Use Back up library to save exercises and equipment, including archived items and bar weights, to a JSON file you control. This is a manual export. Keep it outside the app before changing devices.
- Use Import library to preview additions from that file or an older full tracker JSON export. Matching library entries are reused, including their current archive state. Different definitions with matching names get a separate numbered name. The app remaps equipment links, never overwrites local items and does not restore workout history, settings or templates.
- Choose the save location through Android's document picker. CSV contains checked sets from finished workouts. JSON includes settings, libraries, plans and all sessions, including abandoned ones. Both use kilograms.
- Restore missing starter days and library items without overwriting existing plans or workout history. This does not import a backup.

## Bar weight and load behavior

The app distinguishes between:

- `Load`: the plates or added load the user enters
- `Bar`: the equipment base weight from the equipment library
- `Total`: `load + bar`

This is especially useful for movements that use a known implement weight such as:

- Olympic barbell
- curl bar / EZ bar
- landmine setup

For example, if the user enters `95 lb` on an exercise with a `45 lb` bar, the app can show:

- Load: `95 lb`
- Bar: `45 lb`
- Total: `140 lb`

For a curl bar, create a separate equipment item with its own base weight. If you already log the full weight, leave the equipment base blank. The v4 migration changes only the unedited original 20 kg Barbell (first equipment record) to 45 lb for future workouts. Existing sessions retain their bar snapshots. Check Library > Equipment for any custom bars. Changing the default bar in Settings only changes the shortcut in the equipment editor.

## Reading progress

Only checked sets from finished workouts contribute. Volume uses the combined bar and load multiplied by reps. Per-side lifts count both sides. Bodyweight lifts include the recorded bodyweight unless disabled for volume. Enter assistance as negative load. Volume never goes below zero. Reps-only lifts and timed holds do not contribute weight volume.

**Personal records:** The first comparable workout establishes a baseline. Checked working sets compete against the best from earlier completed workouts. The heaviest total wins, with extra reps breaking a tie. Reps-only exercises use the highest rep count, and timed holds use the longest duration. Repeated exercises share one winning set per metric. Warmups, incomplete sets and exact ties don't earn records. Changing the date range limits plotted sessions, not the previous result or all-time record used for comparison.

For bodyweight lifts, the recorded bodyweight plus added load (minus assistance) is the total. Without a bodyweight, unweighted reps and positive added loads are scored separately, and assisted sets don't get a weight record. Bodyweight lifts need a recorded bodyweight for an estimated 1RM. The volume preference doesn't change records.

Each exercise trend uses one point per workout. Best load is the heaviest tracked set, session volume is the sum, and estimated 1RM is the best Epley estimate (weight times `1 + reps / 30`) from sets of 1 to 12 reps with positive weight. Missing estimates are skipped. The dashboard highlights the lift with the most volume in the selected range. Weeks start Monday. The streak counts consecutive local training dates through today or yesterday.

## Libraries and reuse

The app includes two reusable libraries:

- Exercise library
- Equipment library

This means a user only needs to create an exercise once. After that, it can be pulled into any future day plan. Equipment works the same way, including base-weight metadata that can be reused across exercises.

Historical sessions are protected from later edits by snapshotting template and equipment context into the logged workout at the moment the session starts.

## Data model overview

The app uses separate data structures for planning vs logging:

- `WorkoutTemplate`
- `TemplateExercise`
- `Exercise`
- `Equipment`
- `WorkoutSession`
- `SessionExercise`
- `SessionSet`

This separation is important because it allows future templates to evolve without corrupting historical workouts.

## How it was built

This project is a greenfield native Android app built with:

- Kotlin
- Jetpack Compose
- Room
- DataStore
- Coroutines and Flow
- Navigation Compose
- A simple MVVM + repository architecture

### Technical choices

- `Compose` is used for the full UI
- `Room` stores structured workout, template, session, set, exercise, and equipment data
- `DataStore` stores user preferences such as units, defaults, and toggles
- `Repositories` expose data access and workflow boundaries
- `Use cases` handle shared business workflows like seeding starter data, starting sessions, autosaving, finishing workouts, and export

### Package structure

The codebase is organized into these main areas:

- `app/src/main/java/com/codex/weightliftingtracker/ui`
- `app/src/main/java/com/codex/weightliftingtracker/data`
- `app/src/main/java/com/codex/weightliftingtracker/domain`
- `app/src/main/java/com/codex/weightliftingtracker/analytics`
- `app/src/main/java/com/codex/weightliftingtracker/settings`
- `app/src/main/java/com/codex/weightliftingtracker/di`

## Running the app locally

### Requirements

- Android Studio with an Android SDK installed
- Java 17
- An emulator or Android device

### Build commands

From the project root:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
./gradlew assembleDebugAndroidTest
```

### Install from Android Studio

1. Open the folder in Android Studio.
2. Let Gradle sync.
3. Run the `app` configuration on an emulator or device.

## Starter data

The app seeds the starter lifting split from:

- `app/src/main/assets/starter_program.json`

The versioned asset powers first-run setup and the additive restore command in Settings.

## Using the app

### Typical flow

1. Open `Today / Plan`
2. Start the suggested workout or resume an in-progress session
3. Review the collapsed or expanded plan summary
4. Log each set’s load and reps or seconds, then check it off. Back leaves the workout open for Resume.
5. Optionally turn effort metrics on if you want to capture RPE/RIR
6. Finish at the top or bottom and review how many sets will count before confirming. Unchecked sets remain in the read-only snapshot.
7. Review history or analytics later

### Managing your own program

1. Open `Library`
2. Add equipment with optional base weight
3. Add exercises and associate them with equipment
4. Open a template and add exercises from the library
5. Start logging from that template

## Current status

The app currently supports:

- Local-first workout tracking
- Reusable exercise/equipment libraries
- Template-based sessions
- Bar + load total display
- Imperial or metric display/input
- History and analytics
- JSON/CSV export

## Review and testing

See the [usability review and regression checklist](USABILITY_REVIEW.md) for evaluated paths, test instructions, limitations and release recommendations. The current local release configuration uses a debug key. Do not publish it as a production release.

## License

No license has been added yet. Add one before publishing publicly if you want others to reuse the project under clear terms.
