# 1 WAYiRUN UX remediation and improvement plan

Reviewed December 3, 2026. This historical plan records the 1.1 review and its acceptance criteria. The source contract is in [REQUIREMENTS.md](../../../REQUIREMENTS.md).

The six changes are implemented in the Android and web source. The Android recent list shows up to five runs in completion order and reads only summary fields from their checkpoints. The existing image-share publication agreement remains in effect and now has an explicit confirmation before the chooser. The optional image-only path requires a separate product decision. Physical-phone observation remains open.

## 1.1 What the runner experiences

On a fresh install I could choose Indoor and a goal, but Start was disabled. “Open the gear to finish your run settings” sent me through six collapsed categories. Choosing kilometers under Run Display unlocked Start. Once running, the large timer and Pause button were easy to find. The red “Fallback” label stayed visible through the run even though my signed-out session could record and save locally.

During a time-only run, the screen showed both “0.00 km” and “Distance unavailable.” Reserve the number for a measured distance. Display a dash and the reason while no distance source is available.

At finish, the first action was “Take / choose a run photo,” above “Run saved.” The private summary offered Share run link, Copy run link and Unshare. After keeping a picture on the signed-out phone, the editor said “Cloud sync pending.” There was no account to receive it. These messages make a successful private run feel unfinished.

In the exported JPEG fixture, the new green route stayed visible against the stats panel. Against a white background, the weather temperatures relied on a thin text shadow. In the photo pass, test a small contrast backing behind the temperature text with pale sky, foliage and night scenes. Verify readability in the saved JPEG at normal sharing size.

In the desktop history, “Export all runs” gets the brightest button. The first column of every row is a deletion checkbox, while the action that opens the run is its underlined date. Giving each row a clear open action would make the most frequent trip through history easier to find.

I walked the Android flow on an isolated Pixel 7 emulator with synthetic data, inspected the Compose screens and tracking state, and reviewed desktop and 390-pixel browser views with fixture runs. The recommendations concerning use in motion, glare, gloves and assistive technology need direct observation on a phone.

## 1.2 Priority order

| Order | Change | Acceptance check |
| --- | --- | --- |
| 1. Unblock the first run | When units are unset, show Miles and Kilometers next to Start. Name any other missing input next to the field. Keep the stored choice for later runs. Ask for permissions at the action that uses them and explain the available time-only path. | From fresh storage, start an outdoor run or an indoor time-only run without opening Settings or signing in. On a second launch, start the same setup in one tap. Denying optional permissions still leads to a saved timed run. |
| 2. Explain what is being recorded | Give the live screen a tracking label driven by the actual measurement source, such as “GPS distance,” “Step distance” or “Time only.” Show cloud state at save time. An unsigned local run can say “Saved on this phone.” Use “Waiting to sync” only for an owned run with eligible work. | With Wi-Fi on and off, test signed out, signed in, expired session and interrupted GPS. A runner can answer “Is my distance being measured?” and “Where is this run saved?” independently. A valid local-only session carries no red error label. |
| 3. Make Finish accessible and deliberate | Keep the swipe for runners who like it. Add an accessible Finish action that opens a confirmation usable with TalkBack, Switch Access or a single tap. Apply the same principle to the delete confirmation. Keep Pause and Resume reachable at large text sizes. | Complete a paused run and cancel or confirm a deletion without a drag. TalkBack names each action. At 200% text size the primary control stays reachable. A single accidental touch during a run cannot finish it. |
| 4. Put the saved result first | Lead with “Run saved,” time, distance and pace. Put Add photo and Done immediately after them. In the editor, use separate labels for “Keep on this run,” “Save to phone gallery” or “Save a file” according to the actual destination, and sharing. Move deletion into a secondary menu. | After a long run with many splits, confirm the save, add a photo and leave the summary without scrolling through every split. Cancel a retake and see the previously kept image. Distinguish a private kept photo from a file saved through Android’s document picker. |
| 5. Make publication intent explicit | The current image-share action queues publication before Android opens its chooser. Explain this before the action. Offer a separate “Send image only” path if the product contract is changed. Show Unshare and photo visibility controls when they apply. | From a private run, the runner can predict what a recipient can open before tapping. Test chooser cancellation, pending offline publication, confirmed sharing and revocation. Check the public link from a signed-out browser in each case. |
| 6. Make past runs easier to find | Extend “View previous run” into a short, owner-scoped recent list showing date, distance, time and photo status. Provide a path to full web history. On the web, lead with the run list and put bulk deletion behind a Manage action. | Reopen the second-most-recent local run offline, then switch accounts and verify ownership boundaries. At 390 pixels, read a run’s date and distance and open it without interacting with deletion controls. |

## 1.3 Delivery sequence

**First pass.** Deliver items 1–3 as small changes to setup, tracking labels and finish controls. Preserve the existing accounting and recovery rules. Include the revised unit-choice and accessible-finish behavior in the product contract. Exercise small screens, large fonts and interrupted runs before changing the photo or history layout.

**Second pass.** Deliver items 4–5 together. Use one synthetic private run with a photo to test every action from capture through sharing and revocation. Keeping a picture, saving a copy and publishing a run each need a visibly distinct result. Agree on the image-only sharing behavior before changing the existing publication contract.

**Third pass.** Deliver item 6 after checking recent-run lookup with a long history. Query summaries in recency order and load the recording when opened. Preserve the current scope for local runs, signed-in runs and account switches.

## 1.4 How to judge the result

On a physical phone, repeat three tasks without coaching the tester. Start a first run, finish a run and keep a selfie private, then find that run the following day. Record detours into Settings, accidental actions and whether the tester can explain the recording and sharing state. Repeat the finish task one-handed outdoors and with TalkBack. Use synthetic accounts for publication and deletion checks. The test needs no production analytics.
