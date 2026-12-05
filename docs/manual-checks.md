# Manual checks

Things to try on the Galaxy Tab S9+ that automated adb checks can't judge. Each issue adds its items when it's committed. Tick an item when it's checked; delete an issue's block once all its items are ticked. Report anything that fails, and it becomes a fix.

All checks for #2–#6, and the fixes after the first check (palm rest, zoomed turns, zoom kept on turn), were confirmed by the user on 2026-11-26.

## #7 Undo/redo

- [x] Pen mid-stroke while a finger taps Undo: Undo removes the previous finished stroke, and the one being drawn completes normally. No half stroke is left behind. // no finger actions seems to be allowed during pen hover which is fine for the app → accepted: fingers are ignored while the pen hovers
- [x] Palm resting on the toolbar while writing: Undo/Redo don't fire.
- [x] Lift the pen and tap Undo straight away, several times fast: the stroke just drawn disappears and never stays on screen as a leftover (at worst it lingers 300 ms).
- [x] A fresh stroke doesn't blink while a slow Page renders (the 300 ms leftover cleanup must not remove it).
- [x] Draw a few overlapping strokes, close the Sheet and reopen it: they come back in drawing order (newer on top). Strokes drawn before #7 keep their old, random order.
- [x] The Undo/Redo icons read clearly at a glance, and the disabled state is obvious.

## #8 Highlighter, eraser, side button

- [x] Side button pressed mid-stroke: the stroke finishes as drawn, and erasing starts with the next pen down.
- [x] Side button held, finger touches the screen: the finger only navigates and nothing is erased. // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [x] Palm resting while erasing with the pen: the palm neither erases nor draws.
- [x] Side button released mid-erase: it keeps erasing until pen up, and the pen draws again on the next pen down.
- [x] Real S Pen side button (adb only injected it): holding it erases, and doesn't open Air command.
- [x] Highlighter over printed notes, zoomed in: notes black and sharp, colours read as highlighter (yellow, green, pink).
- [x] The highlighter is translucent while drawing and multiplies on lift: the switch doesn't look jarring.
- [x] The eraser circle follows the pen smoothly, and live erasing keeps up on a Page with many strokes.
- [x] Area eraser across a line leaves two clean pieces; undo brings the whole line back in its place.
- [x] Toolbar icons (pen, marker, eraser) read clearly, and the toolbar fits in portrait.

## #9 Colour picker and size sliders

- [x] Pen dragging in the picker while a finger touches the Page: the Page doesn't turn.
- [x] Palm landing on the panel while the pen draws on the Page: the picker may move (accepted for V1.0); say if it gets in the way.
- [x] Picker feel with the S Pen: hue strip and square easy to hit; panel size and position look right.
- [x] A custom highlighter colour looks translucent on the Page, and its preview swatch matches.
- [x] Settings page: the picker opens under the colour row and a custom colour becomes the default for the next Sheet.

## #10 Ink lasso

- [x] Palm resting, then the pen draws a lasso: the palm adds no lasso points. If palm rejection cancels the pen instead, the lasso is dropped and the selection stays clear.
- [x] Pen mid-drag, then a finger pinch: the selection stays under the pen tip while the zoom changes. // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [x] Two hands at once (pen dragging, fingers swiping): fingers only navigate; a page turn mid-drag clears the selection and nothing jumps. // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [x] Side button pressed in the middle of a lasso or drag: nothing changes until the pen lifts.
- [x] Side button held at pen down with a selection: it erases as always, and the frame disappears.
- [x] Handles (12 dp drawn, 24 dp hit radius) are easy to grab with the S Pen, and the frame is visible on a busy score. A straight line's frame is padded to 24 dp: is there enough room between its corners?
- [x] With "Include partly enclosed strokes" off, a lasso that just grazes a stroke's end leaves it out, as Samsung Notes does. The switch is easy to find by tapping the Lasso tool again.
- [x] A pen tap on a thin stroke selects it reliably (4 dp beyond the ink), and a slightly moving tap doesn't turn into a lasso (8 dp).
- [x] Turn the Page (or zoom the selected Page off screen): the frame disappears, and Undo of a lasso action on a Page no longer shown doesn't bring it back.
- [x] Move, resize and rotate previews keep up with the pen, with no flicker at the lift.
- [x] The lasso icon reads as a lasso next to the Eraser.

## #23 Toolbar keeps one width

- [x] Switch tools on the toolbar: no button jumps.
- [x] The Lasso toolbar has empty space right of Delete (the slot is as wide as the Pen/Highlighter controls): does it look acceptable?

## #24 Palm rejection for navigation

- [x] Palm resting on the Sheet with the pen away, then a finger swipes: two fingers, so the page never turns, and it zooms only past 15 % spread or 24 dp. Is lifting the palm acceptable?
- [x] A palm lands while a finger swipe is in progress: that swipe no longer turns the page.
- [x] Right after writing, tap the edge with the other hand while the pen hovers: the 300 ms window still treats it as a palm. Does a deliberate tap soon after writing feel blocked? // reevaluate the need of this timing window. If needed, suggest shrinking it down further → #28 (0.15 s)
- [x] A touch the system cancels (Samsung palm rejection, the notification shade, a window change) never turns the page, even after resting briefly on the edge.
- [x] A resting hand (one or two contacts, still or shifting slightly) neither turns the page nor zooms.
- [x] Quick edge taps and flicks feel reliable: 250 ms for a tap and 400 ms for a flick aren't too strict.
- [x] A real pinch starts smoothly past the threshold, with no jump and no sticky dead zone.

## #25 Strokes split at Page edges

- [x] Palm resting while the pen draws across from one Page to the other: both parts are saved and the palm leaves no mark.
- [x] Draw across two Pages while pinch-zooming or panning with the other hand: parts are cut where the Pages are at lift, so they may be misplaced (accepted). // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [x] Draw across two Pages at normal speed: the line shows whole while drawing, both parts stay after lift with no blink, and anything in the surround disappears at lift.
- [x] Side button pressed mid-stroke across Pages: the stroke finishes as drawn, then splits.
- [x] Lasso a part on one Page: only that part is selected.
- [x] A highlighter stroke across two Pages looks continuous at the edge.

## #22 Saved colour palettes and editable size presets

- [x] Palm on the page while dragging a swatch (Settings): the swatch is neither dropped nor duplicated; a second pointer on another swatch does nothing.
- [x] Rest a palm on the screen while the pen moves in the colour picker: the panel stays open (the palm is a second pointer). A palm that lands *first* outside the panel does close it. // Ok but I don't like when a palm lands first outside the panel closes it → #28
- [x] Settings → Pen palette: a short S Pen press on a swatch opens its panel and doesn't start a drag; hold then drag reorders, with the pen and with a finger. // Ok but add vibration and move the other colour swatches around during the dragging of one → #30
- [x] A hold on a swatch released without moving opens the panel (the tap still fires). Fine, or should a hold never open it? // Currently it doesn't open the panel which is fine
- [x] Drag the toolbar palette sideways with the S Pen and with a finger: it scrolls. A pen tap on a swatch still selects it.
- [x] With the picker open, turn the Page with a finger flick: the panel closes, the unsaved colour is discarded, and the Page turns.
- [x] Highlighter: + Add colour and editing keep the colour translucent; a new highlighter stroke still reads as a highlighter.
- [x] The toolbar palette's edge fade looks right at both ends, and the last swatch isn't visibly clipped.
- [x] The colour panel looks compact next to the mockup. // Remove all the texts in the panel except for cancel, save, and delete → #30
- [x] Tapping +, the selected swatch, or the selected preset a second time closes its panel.
- [x] The Undo bar's swatch is easy to see against the dark bar; its text reads "Colour deleted from the pen palette"; Undo is easy to hit (about 10 s).
- [x] Delete in the swatch panel is red and far enough from Save not to be hit by mistake.
- [x] The preset previews read clearly at each size: the pen line, the highlighter band, the eraser circle. // Add a preview in the sheet page for the eraser size and pen/highlighter size → #29
- [x] TalkBack reads the toolbar's swatches and presets as "selected". // What is TalkBack? → Android's screen reader; dropped (not used)
- [x] Restore default palettes and presets asks no confirmation. Is a one-tap restore OK? // No, add confirmation → #30
- [x] After the update, a Sheet opens with the pen on the first pen palette colour and the middle size; dragging a colour to the front in Settings changes what the next Sheet starts with.

## #11 Lasso copy and paste

- [x] With a Sheet with several Pages: copy a lasso selection on Page 1, turn to Page 3, tap Paste: strokes land at the same place, selected, and Undo removes them in one step.
- [x] Paste with nothing selected after switching tools (Pen, back to Lasso): Paste still works.
- [x] Pen-down on a Page with the Highlighter or Eraser, then Lasso and Paste: the paste goes to that Page. // refer to the first comment → accepted: fingers are ignored while the pen hovers
- [x] Palm resting on another Page does not change where Paste lands. // refer to the first comment → accepted: fingers are ignored while the pen hovers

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

## #27 Edit mode: drag-to-place, Edit Lasso, side button, finger tap clears

Checks where a finger touches while the pen is down or hovering are left out: fingers are ignored then (accepted 2026-11-28).

- [x] Symbol tool: pen down on empty Page shows the fingering under the tip at once, it stays still for small wobbles, follows a drag and lands where the pen lifts; one Undo removes it.
- [x] Dragging a placement off the Page edge: it stops at the edge of the Page it started on.
- [x] Palm landing first, then the pen places a fingering: the palm makes no Symbol, and the placement lands at the lift.
- [ ] Fingerings on neighbouring notes, tap after tap: a tap close to the selected fingering is read as a move or resize of it (its frame and handles), so the next fingering may not get placed. Does it get in the way? (from #12) // Yes it kinda gets in the way. Don't need to resize the selection box, but tap outside the box should register as a new symbol. → Grilled 2026-11-29: with the Symbol tool, only the drawn frame (move) and the drawn corner dots (resize) catch the pen; anywhere else places a new Symbol. Fix: #32.
- [x] Any tool (Symbol, Lasso, Eraser, Cover): hold the S Pen side button and swipe across fingerings. They go, the Ink under them stays, and one Undo brings them back.
- [x] Side button pressed mid-way through a placement drag or a Symbol move: nothing erases, and the placement lands at the lift. Released mid-way through a button erase: it keeps erasing until the lift. The next stroke without the button uses the chosen tool again.
- [x] Side button held while hovering, then touch down: it erases. Touch down first, then press it: it doesn't.
- [x] A palm resting on the screen while erasing with the button neither erases nor draws.
- [x] Ink Lasso or Edit selection, then a quick finger tap in the middle of the Page: the frame goes. A finger resting longer than a quarter second keeps it.
- [x] A finger tap right after a pen lift (within the pen window) leaves the selection; a tap a moment later clears it.
- [x] A two-finger tap on the Page: the selection stays and the Page doesn't turn.
- [x] Landscape with advance-by-one on: an edge tap turns, the selection on the Page that stays on screen remains, and it goes on the next turn that takes its Page off the screen.
- [x] Lasso: a palm landing first, then the pen draws a loop: the palm adds no loop points and selects nothing.
- [x] Lasso: press the side button mid-loop: nothing changes until the lift, and the loop selects as usual.
- [x] Lasso: a loop around a few fingerings selects exactly those wholly inside (one half inside is not caught). The frame shows no corner handles, a drag inside moves them all, and Delete removes them in one Undo step.
- [x] Lasso: a pen tap on a fingering selects it alone (with handles), and a pen down on an unselected fingering drags it straight away. A pen tap on empty Page clears the selection.
- [x] The Lasso icon is the same in Ink mode and Edit mode, and the Edit toolbar doesn't shift when switching tools.

## Ink eraser erases at the lift (fix after #27)

- [x] Ink mode, Eraser (and the side button): a quick swipe that ends right on a stroke erases it, in one Undo step.

## Palm rules and panel closing (#28)

- [x] Palm then pen: rest the palm outside the open panel (it stays open), then touch the Page with the pen. The panel closes and the stroke is drawn.
- [x] Palm landing first, then the pen arriving while it rests: the panel stays open and the Page doesn't move.
- [x] Pinch past the threshold with a panel open: the panel closes on the pinch, which zooms. A light two-finger rest that doesn't pass the threshold leaves it open.
- [x] Right after lifting the pen, a finger flick to turn the Page feels responsive (0.15 s window), and a resting palm while writing still doesn't turn Pages.
- [x] With a lasso selection and the Lasso panel open, a finger tap in the middle only closes the panel. A second tap clears the selection.
- [x] A finger tap on a toolbar button (not the one that opened the panel) leaves the panel open. A pen tap on it closes the panel.
- [x] Two fingers (or a palm) landing first and pinching past the threshold, then the pen arriving: the zoom reverts but the panel stays closed (accepted, rare; say if it bothers you). // can't seem to replicate test condition. May be due to contraint in first comment → Dropped 2026-11-29 (can't be reproduced; accepted as rare).

## Size cursor on hover (#29)

- [x] Hover the S Pen over a Page in Ink mode with the Pen: a small circle under the tip matches the stroke width drawn at the current zoom, and it grows when you zoom in.
- [x] Hold the side button while hovering: the circle becomes eraser-sized; release it and it switches back (after a small move).
- [x] The circle goes when the pen leaves hover range, with the Lasso, and in Edit and Text mode; switching mode while hovering leaves none behind.
- [ ] Samsung's own pointer dot does not show on top of the circle (if it does, say so). // It shows. Unless you could remove it, we may need to resort to a preview in the panel instead → The spec already says it is hidden over the Page; #29 never built that. Fix: #32; if Android can't hide it, the panel preview comes back as a grilling question.
- [x] Hover from the Page onto the toolbar or an open panel: the circle goes.
- [x] A resting palm while the pen hovers shows no circle.

## Panel and Settings polish (#30)

- [x] Holding a palette swatch in Settings vibrates, and the other swatches slide aside while dragging; on drop nothing jumps.
- [x] Cover icon in Edit mode looks like a mosaic.
- [ ] Colour and size panels (Sheet and Settings) show only buttons. // Which one? → Answered 2026-11-29: the colour-picker panel (opened by + Add colour, or by tapping the selected colour) and the size-slider panel (opened by tapping the selected size preset), both in a Sheet's toolbar and on the Settings page. They show no text other than their buttons (Cancel, Save, Delete). Please look again.

## Articulation, bowing and dynamic Symbols (#13)

- [ ] Open the Symbol toolbar in each of the Articulation, Bowing and Dynamic groups. Check that every glyph is legible and the same size class as the neighbours, especially sfz, mf and fp. // mp and mf seems vertically misaligned → Grilled 2026-11-29: toolbar only; the Dynamic buttons share one baseline. Fix: #32.
- [x] Place a fermata, an up-bow and a retake comma. Check that they look right on a real score.
- [ ] In the Dynamic group, single letters (p, f) look larger in the toolbar than two-letter ones (each glyph fills its button). Fine, or should they share one size? // No. Share one size → Grilled 2026-11-29: one font size, the largest at which the widest glyph fits its button; placed Symbols unchanged. Fix: #32.

## Symbol colour (#14)

- [x] Edit mode, Symbol tool: tap the colour swatch, pick blue, place a Symbol: it is blue; with it selected pick black: it turns black; Undo turns it blue again.
- [x] Symbol colour panel: tap the ringed swatch, change the colour, Save: the palette swatch changes and Symbols already placed keep their colour.
- [x] Settings -> Edit shows the Symbol palette editable like the Ink palettes.
- [ ] Lasso several Symbols of different colours: no swatch ringed; pick one and all take it; Undo restores each. // lasso selecting a group of symbols of the same colour shows no ring. Is that intended? → No (spec: ring when every selected Symbol has that palette colour). Treated as a bug. Fix: #32.
- [ ] Lasso a Symbol that has a colour removed from the palette: no ring.

## Selection frame gap (#31)

- [x] Edit mode: the frame around one or several selected Symbols has a visible gap on every side; resizing by a corner keeps it.

## Hands off: testing label

- [ ] While a check script runs, the red blinking "Hands off: testing" label shows at the top centre, and disappears after the script ends.

## Symbol scale (#15)

- [x] Open Adagio v2 in Edit mode and place a fingering next to a printed one: the sizes match (detected staff space ~4.95 pt). Undo it afterwards.
- [x] On Sheets printed at different sizes (large-print part, small-print score, greyish skewed scan), placed fingerings match the printed ones. This is the issue's first acceptance criterion; only you can judge it.
- [x] A title page or text-only Page keeps the standard Symbol size.
- [x] Opening a real music Sheet for the first time: after about half a second its Symbols take the printed staff size, and page turns stay instant meanwhile.
- [x] Symbols placed before this change look the same size as before on Pages without detected staves (Fingering 1 about two staff spaces tall).
- [x] AA slider: moving it resizes every placed Symbol smoothly while dragging, with no lag or flicker; the "% label" doesn't jump.
- [x] AA slider: the last ~25 px at the right end ignore a press that doesn't start on the thumb (same shared slider as the Ink size panel). Say if dragging back from 200 % feels awkward.
- [x] Closing the AA panel mid-drag (pen touch outside) keeps the shown value, and it is still there after reopening the Sheet.

## Manual-check fixes (#32)

- [x] Pen hovering over the Page (Ink and Edit mode, with and without the side button): no Samsung pointer dot, only the size circle. Over the toolbar the dot may still show.
- [x] Palm resting, pen taps right next to a selected fingering's frame: a new fingering is placed (palm ignored).
- [x] Symbol tool: tapping just outside a selected fingering's frame places a new one, inside moves it, and on a corner dot resizes it. In the Lasso tool the old wider catch still holds. // If a symbol is on the edge between two pages, tapping on the other page that the symbol does not live in would create another symbol.
- [x] Dynamic group buttons: one size, mp/mf/p on one baseline. Does f look too small now that it is scaled to fit mp's width?
- [x] Edit Lasso of same-colour Symbols: that swatch is ringed (also after the first lasso since opening the Sheet).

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
