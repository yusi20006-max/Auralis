# Chapter-end sleep timer test plan

## Automated coverage

The unit suite covers:

- Custom duration parsing for ASCII, Persian and Arabic-Indic digits; exact 1-minute and 24-hour boundaries; invalid, fractional, negative, zero, oversized and overflow input.
- Compose interaction for starting a custom duration and rejecting invalid values without closing the dialog or starting a timer.

- Selecting the next strictly-future chapter boundary, falling back to the current episode duration.
- Missing, out-of-range, and invalid chapter metadata.
- Scheduling against playback time at the active playback speed.
- Paused playback retaining the target and rescheduling on resume.
- Seeking before and beyond the target boundary.
- Manual episode changes cancelling the timer and automatic transitions stopping playback.
- Invalid targets and playback speeds.

## Physical-device validation

**Status: NOT RUN.** CI and unit tests do not establish physical-device behavior.

On a supported Android device, validate:

0. Open the sleep timer, enter a custom duration (for example 7 minutes) using Persian digits, and confirm the countdown starts with the expected remaining time. Repeat with Latin digits and the 1-minute / 24-hour boundaries where practical.

1. Start an episode with at least three valid chapters and choose **At the end of the current chapter**. Confirm playback pauses at the next chapter boundary.
2. Repeat at 0.75x, 1.0x, and 2.0x playback speeds. Confirm the target remains the media-time boundary.
3. Pause before the boundary, wait, and resume. Confirm the timer does not expire while paused and still stops at the boundary.
4. Seek backward before the target. Confirm the original target is retained. Seek beyond it. Confirm playback pauses immediately.
5. Replace the timer with a duration timer and then cancel it. Confirm only the most recently selected timer remains active.
6. Change episodes manually. Confirm the chapter timer is cancelled. Allow an automatic queue transition at episode end and confirm playback does not continue into the next episode.
7. Repeat with downloaded/offline media and with the player screen closed to validate background service behavior.
8. Restart the service while a chapter timer is active. Confirm the persisted target is restored for the same episode and no stale timer is applied to another episode.

Record device model, Android version, app build SHA, media source (local/offline or remote), and each result. Do not mark any physical scenario PASS until it has actually been run.
