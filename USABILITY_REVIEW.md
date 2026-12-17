# Weightlifting Tracker usability and capability review

December 16, 2026 | Android app | Baseline `ab36b5c` plus the working tree

## Findings and decisions

The highest priority is completing an accurate set without losing an edit or starting the wrong session. The second is keeping the record trustworthy across plan edits, app upgrades and analytics. The recommendations below were implemented and checked to the extent described in the evidence column.

| Priority | Original problem | Change | Evidence |
| --- | --- | --- | --- |
| Critical | Today offered both Start and Resume. Start could create a second active session and leave a blank pane. | One primary action. Start checks for an open session inside the creation transaction. Launch replaces its temporary route on the main thread. Keep pre-existing duplicates accessible newest first. | Reproduced on the original build. Verified resume, finish, suggestion and next start. Room tests start two different templates consecutively. |
| Critical | Destructive Room fallback risked erasing a local-only log. Restoring starter content could conflict with customized records. | Explicit migrations, transactional initial seed and additive restore. Keep existing equipment weights, plans and history. On open failure, show a retry instead of silently resetting. | Upgraded a populated v2 emulator database to v3. Tested repeated seed, archive, deletion and restore in an isolated database. No v1 fixture was available. |
| High | Prior reports of disappearing text, cursor jumps and notes being overwritten. Copy-last could add unnecessary rows. | Hold current edits in the workout ViewModel, retain partial decimal input, serialize writes and wait for queued work before exit. Fill the next compatible empty set before appending. | Physical keyboard events via adb and Compose input test, including fractional plates, reps, effort and notes. Force-stop after saving retained progress. No claim of reproducing every prior keyboard failure. |
| High | Too much scrolling during sets, unclear combined weight and crowded controls. | Sticky time, completion count and Finish. Compact expandable cards, tappable progress rings, Plan shortcuts, full-width last/max, optional notes and effort. Explain checked sets and confirm discard/removal. | Inspected regular and 320 dp layouts with the keyboard. Six starter rings fit at 320 dp. Confirmed plate total and last/max. |
| High | A partial session showed all planned exercises as performed. Volume charts plotted individual sets. Missing estimates looked like zero. | Use completed sets for history summaries and filters. Preserve the full read-only snapshot. Aggregate per session, retain precision and skip unqualified estimates. Group renamed lifts by ID. | Two checked bench sets showed only bench in History, matching 3,344.22 lb in Analytics. Explorer opened lifts with no entries and with multiple same-day sessions. |
| High | Duplicate library names could throw out of a save coroutine. Deleting a referenced template could fail. | Inline errors, scrollable editors, selection of newly created equipment, archive filters, confirmations, safe unlinking of template references. Disable invalid saves and warn on unsaved template exit. | Entered duplicate BARBELL in a nested editor. Added an existing lift to a new template, cancelled discard, saved and reopened it. Room tests cover archive, renames and deletion. |
| Medium | Only three time filters fit. Search did not match dates. Existing exports were private app files and CSV included unfinished rows. | Compact range chips, history date and equipment search, exercise search, chart values, destination picker, visible outcome and checked-only CSV. | Saw all five ranges. Saved CSV to the temporary device's Downloads. Tested CSV and JSON contents in Room tests. |
| Medium | Bar and plate defaults had little effect. Changing units could disrupt entry. | Equipment editor offers the configured bar, and weighted set menus add/subtract an increment. Retain canonical kg and display up to two decimals in lb or kg. | Unit tests cover decimal comma, conversion, bar inclusion and assisted loads. New starter bar is 45 lb. Existing 20 kg bar stayed 44.09 lb. |

## Verification

- Built debug and instrumentation APKs. Ran `./gradlew assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug`. Eight JVM tests passed. Lint reported no errors, with warnings including dependency versions, skipped navigation library checks and target SDK.
- Ran three [Room workflow tests](app/src/androidTest/java/com/codex/weightliftingtracker/WorkoutFlowTest.kt) and one [Compose flow test](app/src/androidTest/java/com/codex/weightliftingtracker/WorkoutEntryTest.kt) using the AndroidJUnitRunner. The final four runs passed, two at each size. An intermittent off-main navigation failure during development prompted an explicit main-thread handoff and a check that the launch route is still current.
- Manual checks used a temporary Pixel 7a emulator, API 37, at 1080 x 2400 and 840 x 1550. Tested a populated upgrade separately from isolated tests. No personal device, production release or real gym session was tested.
- To repeat, use a disposable emulator with no personal workout data. Run `./gradlew connectedDebugAndroidTest` with only that emulator connected. To test a real upgrade, first install a signed v2-schema build, enter sample workouts and leave a session open, then install the matching-key debug build over it without clearing storage. Check the resume card, notes, units and history.

## Follow-up pass: library reuse and faster logging

- Added library-only backup, preview and transactional import from library files and full tracker JSON exports. Validated a round trip with the Android document picker and an isolated import with conflicting bar weights, archived exercises, changed IDs and a repeat import. Invalid references were rejected. No exercise reset or schema change was required in this pass.
- Added ordered multi-select to the shared picker, quick workouts that preserve rotation order and a History-to-template editor. A confirmed discard action is now available on Today. Checked that an invalid selection rolls back session creation.
- Added optional per-exercise reuse of prior set values, including protection for gaps in set numbering and changed equipment. Added a rest timer with a persistent deadline, extension and skip. It does not issue background notifications.
- Reproduced a keyboard layout issue at 320 dp wide. With the Android window and Compose insets corrected, the workout header, countdown and focused set stayed visible while entering reps. Corrected an off-main navigation failure when saving a template from History.
## Follow-up pass: workout focus and progress

- Full workout and One exercise share a single set editor, workout and write queue. Tested changing modes with an unfinished entry, jumping by plan, moving with the arrows, returning to the same exercise, and leaving and resuming. Manually checked the active input with the numeric keyboard open at 320 dp and force-stopped the temporary emulator app. Resume reopened the second lift in One exercise.
- Personal records compare working sets against completed sessions only. Tested first results, ties, warmups, undo, higher weight, same-weight reps, bodyweight with assistance, holds and repeated lifts. History uses the ordered records before that workout, not a later maximum.
- Lift progress compares the most recent result with the previous comparable session and all-time best, even when those precede the chart window. Tested a prior best outside the date filter, opening detail from a card, and the New PRs and Below best filters. The filter chips wrap on small screens.
- Regression suite: 13 JVM tests and 12 Android tests (6 Room workflows and 6 Compose flows). Lint reported 0 errors, 35 warnings. Physical devices and vendor-specific Android keyboards still need user testing.

## Focused training follow-up

- One exercise defaults on. A pinned tracker, named navigation, skip queue, checked-set repeat and in-row previous results keep the next task visible. Keyboard entry temporarily hides the rings and bottom controls for space.
- The picker action moved above search after its bottom edge fell outside the visible dialog. Tested selection and confirmation by touch with the keyboard open, in addition to Compose tests.
- Room v4 stores timer checkpoints and skips. Check upgrades with a stale open session, a custom bar and previous history. Confirm pausing, returning to Today, resuming and finishing exclude idle gaps. No existing session weight is rewritten.
- Regression checks cover automatic preparation and advancement, effort retention, returning to a skipped exercise, the completion recap, and copying a checked set instead of an unchecked draft.

## Remaining recommendations

1. **Before distribution** replace the existing debug signing override in [app/build.gradle.kts](app/build.gradle.kts) with the intended release signing configuration. Verify update compatibility with the actual installed app before switching keys. Do not uninstall an existing tracker to bypass a signing mismatch.
2. **Protect recovery** by checking in exported Room schemas and migration fixtures for each shipped version. Validate the assumed v1 schema separately. Extend the library importer to support full workouts and templates if needed. Current import restores only exercises and equipment. Starter restore does not recover workouts.
3. **Run a real-device workout** with the user's keyboard, larger text, dark theme and TalkBack. Test decimal edits mid-string, rapid typing, app switching, background process death, rotation with an editor open and limited storage. A hard kill before a queued write completes can still lose the last keystroke. Inline library dialogs do not preserve all unsaved drafts across recreation.
4. **Improve the next most frequent tasks** after observing a workout. Consider reordering exercises during a session and a deliberate correction flow for finished sets. Keep corrections explicit and preserve the original record.
5. **Improve long-term analysis** with zero-filled calendar weeks, date labels that distinguish same-day sessions, and a selectable dashboard chart lift. Current charts plot observed periods only. Profile years of data and stream large exports if needed.
