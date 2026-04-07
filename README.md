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
- Resume an in-progress workout
- Start a new workout in one tap

### Template detail and template editor

Templates define future plans. They are not historical logs.

- View the plan for a workout day
- Add exercises from the library
- Create new exercises inline if needed
- Reorder, edit, duplicate, archive, or delete templates

### Active workout

This is the most important screen in the app.

- See a collapsible summary of the day’s planned exercises at the top
- Enter set data with large weight/reps fields
- See previous performance inline
- Use copy-last and add/remove-set actions
- See bar weight, entered load, and total lifted weight together
- Toggle effort tracking on or off so RPE/RIR only take space when needed
- Autosave after meaningful edits

### History

- Browse completed sessions
- Search by workout name, focus, or exercise
- Open a completed session snapshot exactly as it was logged

### Analytics

- View workout count and consistency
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
- Export data
- Reset the seeded starter plan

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

The goal is to make the real lifted weight obvious without forcing the user to do mental math during a session.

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
./gradlew testDebugUnitTest
```

### Install from Android Studio

1. Open the folder in Android Studio.
2. Let Gradle sync.
3. Run the `app` configuration on an emulator or device.

## Starter data

The app seeds the starter lifting split from:

- `app/src/main/assets/starter_program.json`

That seed data powers first-run setup and can also support reset/import flows.

## Using the app

### Typical flow

1. Open `Today / Plan`
2. Start the suggested workout or resume an in-progress session
3. Review the collapsed or expanded plan summary
4. Log each set’s load and reps
5. Optionally turn effort metrics on if you want to capture RPE/RIR
6. Finish the workout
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

## Git and publishing

This folder can be used as a normal local git repository and later connected to a remote host such as GitHub.

After creating a remote repository, a typical push flow will look like:

```bash
git remote add origin <your-remote-url>
git add .
git commit -m "Initial commit"
git push -u origin main
```

## License

No license has been added yet. Add one before publishing publicly if you want others to reuse the project under clear terms.
