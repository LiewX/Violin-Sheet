# Manual checks

Things to try on the Galaxy Tab S9+ that automated adb checks can't judge. Each issue adds its items when it's committed. Tick an item when it's checked; delete an issue's block once all its items are ticked. Report anything that fails, and it becomes a fix.

All checks for #2–#6, and the fixes after the first check (palm rest, zoomed turns, zoom kept on turn), were confirmed by the user on 2026-11-26.

## #12 Edit mode + fingering Symbols

- [x] A fingering at the standard size (5 pt) looks right against the notes of a real Sheet; if not, say how much bigger or smaller.
- [x] Edit mode toolbar: the Fingering 0–4 buttons, the Symbol tool's "1" and the group pill look printed (Bravura) and are centred in their buttons.
- [x] Group panel: the accent, down-bow, "mf", slur arc and crescendo wedge read as their Symbols; the five unbuilt ones look greyed out.
- [x] Mode switch: the nib (Ink), note (Edit) and serif T (Text, greyed out) are clear, and don't clash with the Pen tool's pencil.
- [x] Switching between Ink and Edit mode, nothing in the bar jumps (mode switch, Undo, Redo, Layers stay put), landscape and portrait.
- [x] Portrait: the slot scrolls sideways with a faded edge, by finger and by pen.
- [x] Palm down first, then the pen in Edit mode: the palm neither places nor moves a Symbol, and the pen still works.
- [x] Pen dragging a Symbol, then a finger lands: the drag stays under the pen (the view may zoom). // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [ ] Palm rejection mid-drag, mid-erase or mid-tap in Edit mode: the drag is dropped, the erased Symbols come back, nothing is placed.
- [x] Two pens or hands at once in Edit mode: only the first pen is followed. // refer to the first comment, and don't need to consider two pens → accepted: fingers are ignored while the pen hovers
- [x] Side button pressed mid-gesture in Edit mode: nothing changes. // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [x] Fingerings look printed (Bravura) at the standard size against real Sheets (Decision 6), and stay on their note when zoomed.
- [x] A selected fingering: dragging its middle moves it, dragging a corner handle resizes it.
// Additional comments on #12: change side button in edit mode to also erase symbols. Change the cover icon to a mosaic pattern. The fingering should work if a tap, drag and release is performed, with the initial tap showing the symbol. After a fingering is placed, a quick tap on the sheet de-selects the symbol. Change the select button in edit mode to a lasso instead → #27 (placing, tap clears, Lasso, side button), #30 (mosaic icon), #18 (Covers erased and lassoed)

## Symbol colour (#14)

- [x] Edit mode, Symbol tool: tap the colour swatch, pick blue, place a Symbol: it is blue; with it selected pick black: it turns black; Undo turns it blue again.
- [x] Symbol colour panel: tap the ringed swatch, change the colour, Save: the palette swatch changes and Symbols already placed keep their colour.
- [x] Settings -> Edit shows the Symbol palette editable like the Ink palettes.
- [x] Lasso several Symbols of different colours: no swatch ringed; pick one and all take it; Undo restores each. // lasso selecting a group of symbols of the same colour shows no ring. Is that intended? → No (spec: ring when every selected Symbol has that palette colour). Treated as a bug. Fix: #32.
- [ ] Lasso a Symbol that has a colour removed from the palette: no ring.

## Hands off: testing label

- [ ] While a check script runs, the red blinking "Hands off: testing" label shows at the top centre, and disappears after the script ends.

## Ties/slurs (#16)

- [ ] Slur group → Slur: drag a slur between two notes on a real Sheet: it shows under the pen while dragging, looks like an engraved slur (thin tips, thicker middle), arches above, stays horizontal, and is selected at the lift. Undo removes it.
- [ ] Slur arch heights look like printed ones: a short tie low (about half a staff space), long slurs rising towards two spaces; moving the AA slider raises and thickens them, the ends staying put.
- [ ] Palm resting on the screen while the pen drags a slur, or between the first and second tap: the palm places or moves nothing; the start dot stays and the second tap still places the slur.
- [ ] The start dot after the first tap is clearly visible at normal zoom (radius ≈ 1/3 staff space) and goes away on a tool switch, Undo, a finger tap or turning the Page away.
- [ ] Tap a start, pick another colour from the Symbol colour swatch, tap the end: the start dot turns the new colour, and the slur is placed in it. A dragged slur takes the colour picked beforehand.
- [ ] Select a slur: no corner dots, but three dots: start, end, and a direction dot just outside the arch (above an upward slur, below a downward one). Several Symbols selected: no dots.
- [ ] Drag an end dot: the end follows the pen sideways only; dragged onto the other end it stops 2 pt short.
- [ ] Drag the direction dot more than a staff space across the line: the slur flips (one Undo); a smaller drag springs back and adds no Undo step.
- [ ] Symbol tool with a slur selected: a tap under the arch (middle included) places the chosen Symbol; a pen down on the curve moves the slur. A short tie between neighbouring notes, just placed, moves when dragged by its middle.
- [ ] Tapping a fingering under a long slur's arch selects it rather than the slur; erasing the notes under the arch never removes the slur.
- [ ] Lasso tool with a short tie selected: a drag near its direction dot (off the curve) does nothing, where you might expect a move. Does that get in the way? (spec review nit, deferred)
- [ ] A slur placed along the Page's top edge may arch past the edge, and its direction dot may sit off the Page so it can't be flipped there (accepted; move it down to flip it). Does that come up in practice?
- [ ] Resting the palm while dragging a dot changes nothing.
- [ ] An old slur placed before the last change (tilted, or with a stored height) still shows along its chord, with the new arch height.

## Symbol tool groups and slur frame move (#34)

- [ ] #34 Symbol tool, Fingering chosen: a tap on an existing slur or dynamic places a 1 there; a tap on a fingering selects it.
- [ ] #34 Slur chosen: a tap on a fingering starts a slur there; choosing another group clears a selected fingering's frame.
- [ ] #34 A selected slur moves when dragged from anywhere inside its frame (under the arch too); its end dots still move an end and its direction dot still flips it; its frame corners never resize it.
- [ ] #34 Pen near a selected slur's frame with a palm on the screen: the move and end drags still behave as above (palm rejection unchanged).

## Every Symbol stays inside its Page (#33)

- [ ] #33: On Test Etude, place a fingering against the right edge, raise the Symbol scale slider to 200 %: the glyph grows inward and stays whole on the paper; back to 100 % it sits where it was.
- [ ] #33: At 200 %, tap the grown edge fingering with the pen: the frame is drawn around the glyph as shown (not off the paper), and dragging it moves it from there.
- [ ] Place a slur with its start right at the top edge of a Page: its arch is fully visible, and the slur sits just below the edge.
- [ ] Drag a slur's end dot towards the edge while its arch touches the top: the end stops, and doesn't jump or jitter.
- [ ] Flip a slur that sits near the bottom of a Page (zoomed in, or in portrait): it moves up so its arch stays on the Page, and one Undo puts it back above.

## Hairpins (#17)

- [ ] #17: Crescendo and Decrescendo buttons in the Hairpin group: the Decrescendo icon is the Crescendo icon mirrored and reads as a diminuendo.
- [ ] #17: A placed crescendo and decrescendo look printed: thin straight lines with round tips, opening as wide as you'd expect for their length; a short one (about 2 staff spaces) is still readable.
- [ ] #17: Placing a hairpin by a drag shows it growing under the pen. A very short drag beyond the tap slop jumps to 1 staff space long rather than a sliver.
- [ ] #17: The Symbol scale slider at 200 % makes a hairpin's opening and line thickness grow, while its ends stay where they were placed.
- [ ] Hairpins: select a hairpin on a real staff and drag its end dot past the start with the S Pen. It flips (crescendo ↔ decrescendo), the open end stays under the dot you hold, it jumps over the 1-staff-space zone, and one Undo restores both the end and the kind.
- [ ] Hairpins: a selected hairpin shows only two dots on its centre line (no direction dot, no corner handles), and a drag from anywhere inside its frame moves it.
- [x] #17 (review Spec 1, Q16): answered: a short hairpin's end dots touch the inside of its frame at full size (fixed after #17, checks below).
- [ ] Select a short crescendo (just over the tap slop): both end dots are full size, apart, touching the inside of the frame; dragging either one moves that end smoothly with no jump.
- [ ] While a short hairpin's end dot is dragged, the dot may trail the pen (moving at about half its speed) until the hairpin is longer than the frame's minimum side. The end itself follows the pen exactly; this is expected, not a bug.
- [ ] Zoom in on a short hairpin until it is longer than the frame minimum: the dots sit back at its ends.
- [ ] Zoom in on a Sheet and pan to the bottom: the Page's bottom strip can be brought above the toolbar; the middle may pass under it.
- [ ] Open the Layers/tool panel: the Page does not shrink or move.

## Covers (#18)

- [ ] (#18 part 2) After the update, every Sheet opens with its Ink and Symbols as before.
- [ ] #18 (part 4 on): a finger touching the Sheet while the pen drags a Cover neither drops the Cover nor turns the Page; the Cover is drawn at the lift.
- [ ] #18 Cover tool: drag over a printed tie on a real scan: the dashed preview follows the pen, and at the lift the Cover blends into the paper (no visible box on off-white paper).
- [ ] #18 A Symbol placed on a Cover shows on top of it; Ink drawn over a Cover shows on top.
- [ ] #18 Cover tool toolbar: Cover button selectable; slot shows a greyed Delete and "Drag over a printed marking"; no button moves when switching tools.
- [ ] Cover tool, drag over a Symbol: it shows faded while the rectangle touches it, comes back at full colour when you drag off, and is gone at the lift; one Undo brings it back and removes the Cover.
- [ ] Draw a Cover under a slur's arch (not touching the curve): the slur stays.
- [ ] Draw a Cover and press Back at once: reopening the Sheet shows the Cover, in the paper colour.
- [ ] Cover tool: tap a Cover to select it, drag it with the pen; it follows the pen, stops at the Page edge, and the marking under its old place shows again.
- [ ] Cover tool: with a Cover selected, Delete in the toolbar removes it; Undo brings it back selected.
- [ ] Cover tool: select one Cover; drag each of its four corner handles: the rectangle follows the pen with free aspect, the opposite corner stays put, and the frame follows during the drag.
- [ ] After a resize, the Cover's fill matches the paper around its new edges (re-sampled), and one Undo restores both its size and its colour.
- [ ] A selection of two Covers (or a Cover and a Symbol, after part 8) shows no corner handles.
- [ ] Edit Lasso: a still pen tap on a Cover selects it (handles shown); the swatches grey out; the first tap on a fingering lying on a Cover selects the fingering, a second one there the Cover (#36).
- [ ] Landscape spread: select a Cover touching Page 1's right edge; dragging its right-hand handle, which shows over Page 2, resizes it and draws nothing on Page 2.
- [ ] A side-button swipe over a Cover with a fingering on it erases the fingering only.
- [ ] Edit Lasso: start a loop on a Cover and circle it together with a fingering; both are selected. Start on a Cover and circle only the fingering beside it; only the fingering is selected.
- [ ] On a cream or grey scan, draw a Cover over a marking; it blends with the paper. Close and reopen the Sheet and draw another; it doesn't flash white.
- [ ] Draw a Cover on a cream or grey scan (one of your Sheets): it blends with the paper; then undo it.
- [ ] With a Cover selected (Cover tool or Lasso), tap a fingering lying on it: the Lasso steps between the fingering and the Cover (#36), the Cover tool clears the selection; dragging from the fingering moves the Cover.

## Tool row and target (#36)

"Misfit": the Lasso's selection when it doesn't fit the target, e.g. Ink selected by Undo while the target is Symbols. It can only be moved and deleted.

- [ ] Pick Symbol, then Pen, and each time hold the S Pen side button over a Symbol crossed by Ink: only the Symbols (after Symbol) or only the Ink (after Pen) are erased.
- [ ] The target badges on the Eraser and Lasso are readable at arm's length, with the button selected and not.
- [ ] In portrait, the slot still feels usable when it scrolls (about 220 dp visible).
- [ ] Tap the same spot several times with a normal, slightly shaky hand: it goes fingering, Cover, fingering and doesn't start over or move anything.
- [ ] Two small fingerings close together: cycling and picking the one you want feels right (the 24 dp handles cover the whole frame of a small one).
- [ ] Lasso on Ink: tap with normal hand jitter on a selected stroke: it never moves, and the next stroke under it is selected.
- [ ] Lasso on Ink: a small nudge (under about 8 dp) needs the pen to go out and back; is that workable?
- [ ] Lasso on Ink: rest the palm between two taps on overlapping strokes: the second tap still picks the next one.
- [ ] Lasso on Ink: pinch between two taps on overlapping strokes: the second tap still picks the next one.
- [ ] Lasso on Ink: resize and rotate handles start after about 8 dp and follow the pen without feeling late.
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
