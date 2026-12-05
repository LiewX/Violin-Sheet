# Manual checks

Things to try on the Galaxy Tab S9+ that automated adb checks can't judge. Each issue adds its items when it's committed. Tick an item when it's checked; delete an issue's block once all its items are ticked. Report anything that fails, and it becomes a fix.

All checks for #2–#6, and the fixes after the first check (palm rest, zoomed turns, zoom kept on turn), were confirmed by the user on 2026-11-26.

## Hands off: testing label

- [ ] While a check script runs, the red blinking "Hands off: testing" label shows at the top centre, and disappears after the script ends.

## To grill

The user's notes from the checks of 2026-12-05 that change behaviour; settled in one grilling once the checks are done (orchestrate → The user's manual-check notes). The blocks they came from are all ticked and removed.

- Slurs (#16, end dot drag): "The smallest slur is too small, and at the size it's hard to resize. Limit the length of the slur to approximately 1 staff space." A slur at least ~1 staff space long, like hairpins.
- Slurs (#16, direction dot): "For slurs, I would like to change the direction dot to a flip button that requires a tap to change the direction. The direction dot currently is not that intuitive and not obvious to the user that it can be dragged vertically to the other direction."
- Slurs (#16, Lasso with a short tie selected): "It's hard to drag the slur around", with the Lasso only (fine with the Symbol tool).
- Lasso (#34): tapping a fingering with the Lasso selects the overlapping slur instead of the fingering. Spec: a still tap selects the topmost item, and a second tap steps to the next.
- Hairpins (#17, end dot dragged past the start): "Why does the selection box seem to shift in addition to resizing just before flipping the direction? Happens more when I am zoomed out, and doesn't happen if I am fully zoomed in." Cause: a short hairpin's frame is held at the minimum side on screen (`minSidePx`), centred on the hairpin, so it slides at half the pen's speed. Waiting on the user: fine, or change (e.g. anchor the frame to the end not being dragged)?
- Covers (#18, selecting a Cover): "While selecting the cover, show the covered printed markings behind in transparent."
- Covers (#18, corner resize): "I want the resize to be able to flip to the other side such as dragging a right corner past the left one, and don't have the selection box shift."
- Target badges (#36): "There seems to be a white circle overlapping and covering the original eraser/lasso button." Likely a bug (the badge's background); confirm with a screenshot.
- Portrait slot (#36): "There is a lot of gap to scroll on some of the symbol types. Can you shrink them dynamically. Also, opening the symbol panel and then scrolling seems to move the panel as well. Keep it at one place."
- Tap cycling (#36): "Doesn't cycle at all if I use the symbol to select but works on lasso" (two small fingerings close together; spec: cycling is a Lasso rule).
- Lasso small nudge (#36): "Can you add a timer that allows small nudge movements? Just long enough to distinguish from taps."
- Lasso on Ink (#36): "Can you increase the lasso selection window tolerance on ink?" Unclear: the tap's hit area, the loop's enclosure, or the 8 dp move threshold.

## Tool row and target (#36)

"Misfit": the Lasso's selection when it doesn't fit the target, e.g. Ink selected by Undo while the target is Symbols. It can only be moved and deleted.

- [x] Pick Symbol, then Pen, and each time hold the S Pen side button over a Symbol crossed by Ink: only the Symbols (after Symbol) or only the Ink (after Pen) are erased.
- [x] The target badges on the Eraser and Lasso are readable at arm's length, with the button selected and not.
- [x] In portrait, the slot still feels usable when it scrolls (about 220 dp visible).
- [x] Tap the same spot several times with a normal, slightly shaky hand: it goes fingering, Cover, fingering and doesn't start over or move anything.
- [x] Two small fingerings close together: cycling and picking the one you want feels right (the 24 dp handles cover the whole frame of a small one).
- [x] Lasso on Ink: tap with normal hand jitter on a selected stroke: it never moves, and the next stroke under it is selected.
- [x] Lasso on Ink: a small nudge (under about 8 dp) needs the pen to go out and back; is that workable?
- [x] Lasso on Ink: rest the palm between two taps on overlapping strokes: the second tap still picks the next one.
- [x] Lasso on Ink: pinch between two taps on overlapping strokes: the second tap still picks the next one.
- [x] Lasso on Ink: resize and rotate handles start after about 8 dp and follow the pen without feeling late.
- [ ] Misfit (Lasso on Symbols, Undo of an Ink move): a palm resting while the pen drags it doesn't move the Page.
- [ ] A second pen down after a lost lift during a misfit drag: the first drag stays as done, nothing hangs.
- [ ] S Pen side button held over a misfit: the misfit is cleared and the target's items are erased, not the misfit.
- [ ] Changing the target with the control in the slot feels right (size, reach, with pen and finger).
- [ ] Changing the target by tapping the selected Eraser or Lasso again feels right, and doesn't happen by accident.
- [ ] TalkBack says "Selected, Target: Ink" on the selected Eraser or Lasso and "Target: Ink" on the other.
- [ ] Misfit (Lasso on Symbols, Undo of an Ink move): a pen down just above it, where the rotate handle would be, or near a corner ends it instead of moving it.
- [ ] With TalkBack on, opening a Sheet announces "Sheet <name>" and the Page and toolbar controls are still reachable one by one.
- [ ] #19 part 1: on the tablet, the Sheet, home and Settings screens look as before (status bar icons light, navigation bar strip as dark as before).
- [ ] Text boxes (once placeable, part 6): zoom in and out on a Page with a Text box; the words keep the same line breaks and don't shimmer or re-space while zooming, and stay sharp at high zoom.
- [ ] Text boxes look like printed "cresc."/"pizz." (Edwin serif), and italic is a real italic, not slanted roman.
- [ ] Text tool: pen-tap empty Page; the keyboard opens and typed words appear at the tap, first line centred on it, in italic black; pen-tap elsewhere: the words stay exactly where they were (no jump).
- [ ] While typing, pen-tap inside the words: the cursor moves there; no cursor handle and no copy/paste popup appear, at fit and zoomed in.
- [ ] #19: while typing, drag the pen across part of the words: those letters are highlighted (no handles), and typing replaces them.
- [ ] #19: when typing ends with the keyboard still up (pen tap elsewhere), the Page snaps back down in one frame: acceptable, or should it slide?
- [ ] #19: Samsung's "S Pen to text" (writing straight into a text field) doesn't reach a Text box (the field takes no touches); a handwriting keyboard does. Is that acceptable?
- [ ] While typing, pen-tap another Text box: typing ends and that box is selected; pen-tap empty Page with a box selected: only the selection clears, nothing new is placed.
- [ ] Samsung "write in a text field" (S Pen handwriting) in the field, if the system offers it: the handwriting lands in the box.
- [ ] Palm resting on the screen while the pen taps with the Text tool: no box is placed by the palm.
- [ ] Text tool, Test Etude in portrait: pen-tap low on the Page and type. The Page slides up smoothly with the keyboard, and the line being typed sits just above the toolbar.
- [ ] While lifted, a pen tap inside the typed word moves the cursor there (not tested by adb), and a finger tap inside it places the cursor.
- [ ] While lifted, pinch-zoom around the typed word: the zoom centres under the fingers.
- [ ] Press Back to hide the keyboard: the Page slides back down with no jump or flash.
- [ ] While typing in a Text box, with a panel open (once the Text tool has its colour panel), a finger tap at the Page edge only closes the panel; typing goes on and the Page doesn't turn.
- [ ] While typing, a finger tap at the Page edge ends the typing without turning the Page; a second edge tap then turns it.
- [ ] #19: while typing in a Text box, zoom in a lot (pinch) and tap with the pen inside the words: no teardrop cursor handle appears under the cursor, at fit or zoomed; select a word with the pen: no selection handles, the word is highlighted.
- [ ] #19: while typing, rest a finger on the words for a second: nothing happens (no word selected, no copy/paste bar); a short finger tap between two letters moves the cursor there.
- [ ] #19: while typing, press Back: the keyboard hides; Back again: the box stops being typed in (stays selected); Back again: the Sheet closes.
- [ ] Text tool: drag a Text box with the pen while the palm rests on the screen: the box follows the pen only and nothing else moves.
- [ ] Text tool: a selected Text box shows a dashed frame with two side pills that are easy to grab with the pen; dragging a pill feels right (text rewraps live).
- [ ] Text tool: double-tap a Text box with the pen at your own speed: typing starts with the cursor at the end.
- [ ] Text tool, landscape spread: the selected box's side pill near the Page join can be grabbed even where it overlaps the neighbouring Page.
- [ ] Settings page shows a "Text" group with "Default font" Italic | Regular, starting on Italic; a Sheet opened after switching it to Regular places regular text.
- [ ] Text tool bar: the Italic | Regular switch reads clearly in Edwin italic and roman, and the selected half is obvious.
- [ ] While typing a Text box, tap Italic, a swatch and + Add colour with the pen: the keyboard stays up and the cursor keeps blinking in the box.
- [ ] Portrait: the Text slot scrolls sideways smoothly to Aa, Link and Delete.
- [ ] Text tool, landscape: drag the Aa slider with the S Pen. The knob follows the pen up and down smoothly, and the selected Text box grows and shrinks live.
- [ ] The Aa panel looks right: a narrow card centred over the Aa button, "N %" on top and the vertical slider below.
- [ ] The font switch shows "Italic" and "Regular" each on one line, in their Edwin styles.
- [ ] While typing in a Text box, tap with the S Pen between two letters: the cursor moves there and no handle or copy/paste bar appears. Then swipe with a finger just under the text: the Page navigates as usual.
- [ ] While typing "pizz molto", drag the S Pen across "molto": the highlight follows the pen live, no handles or copy/paste bar appear; typing "poco" replaces it, and backspace deletes the highlighted words.
- [ ] With the Text tool, tap empty Page with the S Pen: a box opens and the on-screen keyboard comes up.
- [ ] Double-tap an existing Text box with the S Pen: it opens for typing and the keyboard comes up.
- [ ] While typing, press Back to hide the keyboard, then tap the S Pen in the typed text: the keyboard comes back and the cursor moves to the tap.
- [ ] At fit zoom with a small Text box: type, swipe Back (the keyboard hides), then tap the S Pen on the text, also on its edge: the keyboard comes back, the cursor moves there and typing goes on. Repeat with a finger tap on the text.
- [ ] With the keyboard up, switch Samsung Keyboard to its handwriting mode and write a word with the S Pen: it is typed into the box.
- [ ] #40 With the Text tool, a real finger tap on empty paper places a Text box and the keyboard opens; a palm resting while you write places nothing.
- [ ] #40 With the Text tool, finger tap a box (it shows the selection frame), tap it again: the keyboard opens with the cursor at the end.
- [ ] #40 With the Text tool, pen tap a selected box once: it opens for typing; a pen tap on its width handle opens it too (say if that's wrong).
- [ ] #40 With the Text tool, edge taps, swipes and pinches still turn and zoom, and place no box.
- [ ] #37: The "all" badge on the Eraser and Lasso is legible at the badge's size and looks like the Ink/Symbols badges' weight.
- [ ] #37: TalkBack says "Selected, Target: All" on the selected Eraser or Lasso and "Target All" on the control's third segment.
- [ ] #37: with the Eraser on All, one stroke across Ink and a Symbol erases both; one Undo brings both back
- [ ] #37: with the Pen on All, holding the S Pen side button and stroking across Ink and a Symbol erases both; the Pen draws again after release
- [ ] #37: Symbol or Cover tool, target All, real S Pen: hold the side button while hovering over the Page: the eraser's circle shows under the tip at the eraser's size; release the button or lift the pen away: it goes.
- [ ] #37: same, then press the pen down with the button held and drag across Ink and a Symbol: the circle follows the pen, both go, the circle goes at the lift; one Undo brings both back.
- [ ] #37: Lasso tool, target Symbols, side button held while hovering: no circle.
- [ ] #37: with a mixed Lasso selection on All (stroke, Symbol, Cover, Text box), drag it inside the frame: all move together and stop together at the Page edge; one Undo puts all back, Redo moves all again (part 6 draws the union frame).
- [ ] #37: On Test Spread with the Lasso on All, loop around a stroke, a Symbol, a Cover and a Text box: one frame around all of them, no handles; drag it: the frame moves with the items while dragging and stops at the Page edge.
- [ ] #37: Delete a Text box with the Text tool, pick the Lasso, Undo: the box is back with a plain frame (no handles); Copy and the swatches are greyed.
- [ ] #37: Lasso on All, tap a fingering, then drag its corner handle with the real pen. It resizes, and the Ink under it doesn't move.
- [ ] #37: Lasso on All with a Symbol selected: hold the side button and erase across it and a stroke in one gesture. Both go, the circle shows the whole way, and one Undo restores both.
- [ ] #37: Lasso on All: start a loop on a Cover just outside a selected Symbol's frame. A dashed loop is drawn (nothing moves), and the Symbol's frame disappears at pen down.
- [ ] #37: Lasso on All, a Text box alone selected: its frame keeps a small gap around the text, like a Symbol's.
- [ ] (#38, after part 2) Copy a fingering and a Cover with the Lasso, Paste on the same Page twice and on the facing Page: each copy lands where expected, selected, and one Undo removes each paste.
- [ ] #38: copy a Cover on Test Paper and paste it on another Page: the pasted Cover blends with the paper there, and while it samples (under 1 s) it shows the copied colour.
- [ ] #38: Copy, then Paste several times on the same Page: each paste steps 12 pt down-right and is selected; one Undo removes only the last.
- [ ] #38: on target All, a selection holding Ink plus a Symbol, or a Text box, shows Copy greyed and Paste enabled while something is copied.
- [ ] #20: Text mode: tap a box, tap Link, type a URL: the keyboard comes up, the error shows under the field, Save underlines the box.
- [ ] #20: With a box open for typing, tap Link: typing ends and the field takes the keyboard.
- [ ] #20: Tap a Link with Open: the browser opens the page; Back returns to the Sheet.
- [ ] #20: The bar sits well above the toolbar and reads clearly.
- [ ] #20: zoomed in, with the Link bar up, a one-finger drag closes the bar.
- [ ] #20: real pen double-tap to start typing in a linked Text box (injected taps can't do it as a pen does).
- [ ] #21: Hide Ink, then pick the Pen: the old strokes show see-through, a new stroke is see-through too and turns solid only when you switch Ink back on.
- [ ] #21: Hide Edit, pick Symbol: Symbols and Covers fade together; a Symbol on a Cover shows no Cover edge through it.
- [ ] #21: With the Lasso on All and Text hidden, a Link bar closes when you cycle the target away from Text.
- [ ] #21: Hold the S Pen side button while hovering with Ink off and the Pen: strokes show see-through; lift the pen out of range: they stay see-through.
- [ ] #21: Layers panel: tap Layers, flip each switch; the panel stays open, the dot appears while any is off, and the message pill looks right (dark pill, eye-off icon, "Toggle back") above the Link bar.
- [ ] #21: Portrait: select a Text box, scroll the slot to Link and tap it with the pen: the Link field opens above the keyboard, centred on the toolbar (the scripted tap never opened it in portrait).
- [ ] #21: Near either end of the toolbar, a panel lines up with that end of the bar (Layers at the right end).

## Release (#53)

- [ ] After #55 installs the dev copy: the launcher shows two icons, "Violin Sheet" and "Violin Sheet (dev)", and opening "Violin Sheet" still shows your own Sheets and Ink.
- [ ] Run `bash scripts/make-release-key.sh <folder outside the repo and OneDrive>` in your own Git Bash terminal; the password prompt shows no characters; back up the folder and `~/.android/debug.keystore`.
- [ ] Add the printed lines (with the password) to `~/.gradle/gradle.properties`, run `bash scripts/sign-release.sh`, and check it prints "Signed APK: ...".
