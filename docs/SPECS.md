# ViolinSheet Spec

A sheet music app for a violinist playing in an orchestra. Capitalised terms (Sheet, Ink, Symbol, Cover, Text box…) are defined in [`GLOSSARY.md`](../GLOSSARY.md).

**Platforms:** the app is cross-platform ([ADR 0002](adr/0002-kotlin-multiplatform-with-native-ink.md)). V1.0 ships on the **Samsung Galaxy Tab S9+ (Android 13+)** with the S Pen. iPad with Apple Pencil follows after V1.0.

There are four features. Feature 1 is the main one and takes precedence; it is all of V1.0.

| # | Feature | Release |
|---|---|---|
| 1 | Annotation editing | V1.0 |
| 2 | Sheet fixing | Post-V1.0 |
| 3 | Automatic page flipping | Post-V1.0 |
| 4 | Metronome | Post-V1.0 |

Lower-priority ideas are listed under [Nice-to-have](#nice-to-have). They are built only once the app is stable after deploying.

## Feature 1: Annotation editing (V1.0)

Mark up a Sheet with the pen. Printed-look edits should look like they were printed, not like handwriting.

### Sheets and reading

- Sheets are imported as **PDF only**, via the system file picker, and copied into app storage. The imported PDF is never modified ([ADR 0001](adr/0001-pdf-pages-with-overlay-annotations.md)).
- A new Sheet is named after the file, without ".pdf". Importing the same PDF again makes a separate Sheet with its own Annotations, named "\<name\> (2)", unless a Sheet with that file is waiting for its PDF after a restore (see backup below).
- Home screen: a flat list of Sheets with rename and delete. Delete shows an "Undo" bar for about 10 seconds before the Sheet and its Annotations are removed.
- Sheet records (name, file hash, per-Sheet choices), Annotations and Settings are covered by Android's built-in backup. Imported PDFs are not (the backup is capped at 25 MB per app). After a restore, a Sheet whose PDF is missing shows "PDF missing, re-import"; re-importing the same file, recognised by a hash of its contents, reattaches its Annotations. Re-importing from one Sheet's "PDF missing" prompt fixes that Sheet; a normal import from the home screen fixes every missing Sheet with that hash instead of creating a new Sheet.
- Layout follows rotation: one Page in portrait, two Pages side by side in landscape. At fit, the Page (or spread) sits in the space between the status bar and the toolbar, so no part of it is under the toolbar. In landscape a turn advances two Pages, or one if the Reading Setting says so. V1.0 has no per-Sheet toggle for it; per-Sheet (and per-Page) settings are Post-V1.0.
- The next Page (or spread) is pre-rendered so page turns are instant.
- The **pen** draws and edits. A hand resting on the screen while the pen is near (or was, within 0.15 s) is a palm and does nothing. A resting hand is also kept from navigating when the pen is away: an edge tap turns only if the finger lifts within 0.25 s, a swipe only if it is a flick done within 0.4 s, and two fingers zoom or pan only once their spread changes by more than about 15 % or their centre moves more than about 24 dp. **Fingers** only navigate: swipe or tap the edge to turn the page, pinch to zoom (two fingers also pan), tap a Link to open it. There are two exceptions. A finger tap away from the edges (following the edge-tap palm rules) clears the selection, whatever the tool, and while a Text box is being typed in, it also ends the typing and hides the keyboard. A finger tap inside the Text box being typed in places the cursor instead (see Text mode → Typing). Outside the box being typed in, a finger tap on a Link opens it instead (ending the typing, if any). An edge tap turns the Page, except while a Text box is being typed in, when it only ends the typing and clears the selection, as a tap in the middle does (a turn clears a selection whose Page leaves the screen). When zoomed in, a swipe pans; an edge tap, or a deliberate flick (within 0.4 s) past the Page edge (starting with the edge already on screen), turns the page. A turn keeps the zoom and its height on the Page and lands on the opposite side: the left edge going forward, the right edge going back. A rotation returns to fit.

### Modes

There are three modes: **Ink mode** (Pen, Highlighter), **Edit mode** (Symbol, Cover) and **Text mode** (Text). There is no mode switch: picking one of these five drawing tools sets the mode. The **Eraser** and the **Lasso** belong to no mode; their target says what they act on (see Eraser, Lasso and their target).

**Toolbar:** one slim bar at the bottom edge, the same for every tool: Undo and Redo, the five drawing tools (Pen, Highlighter, Symbol, Cover, Text), then Eraser and Lasso, the chosen tool's slot, and a **Layers** button at the right end. A Sheet always opens with the Pen. The bar has the same width and position for every tool, its slot sized for the Symbol tool's (540 dp), so no button moves under the pen. The Lasso's and the Text tool's slots show three colour swatches so that they fit; further ones scroll. Where the bar doesn't fit the screen (portrait), the slot scrolls sideways and the rest of the bar stays put.

### Eraser, Lasso and their target

The Eraser and the Lasso share one **target**: changing it for one changes it for the other. Each button carries a small badge for it at its bottom right: a squiggly line for Ink, a quaver for Symbols, the text "all" for All.

| Target | The Eraser (and the side button) removes | The Lasso selects |
|---|---|---|
| **Ink** | Ink | Ink |
| **Symbols** | Symbols | Symbols and Covers |
| **All** | Ink and Symbols | Ink, Symbols, Covers and Text boxes |

- The Eraser never removes Covers or Text boxes.
- **Changing it:** with the `[Ink | Symbols | All]` control, first in the Eraser's and the Lasso's slot, or by tapping the selected Eraser or Lasso again, which steps Ink → Symbols → All → Ink.
- **Following the tool:** when the target is All, picking a tool leaves it on All. Otherwise the Pen or Highlighter sets Ink, and Symbol or Cover sets Symbols. The Text tool changes nothing. Every Sheet opens with the target on Ink, whatever it was before.
- **Side button:** holding it erases the current target, whatever the tool; with the Text tool it does nothing. Held at pen down with a selection, it clears the selection and erases; pressed in the middle of a drag or placement, nothing changes until the pen lifts.
- **Eraser on Ink and on Symbols:** as described in Ink mode and Edit mode. On Symbols, the size presets and the area/stroke control are greyed.
- **Eraser on All:** Ink follows the size and the area/stroke control, and a Symbol the eraser's circle touches goes whole. One gesture is one undo step.
- **Lasso on Ink and on Symbols:** as described in Ink mode and Edit mode, except for taps (next point).
- **Lasso taps:** for every target, a still pen tap selects the topmost item of the target there (top to bottom: Ink, Text box, Symbol, Cover). Another still tap within about 8 dp, however much later, selects the next item under it; after the bottom one it returns to the top. A tap elsewhere, a move or any other change starts again from the top. A drag starting inside the selected item's frame moves it, also when another lies over it; it starts once the pen has moved about 8 dp, for Ink too. A tap inside a single item's frame where there is nothing to select keeps the selection. A tap inside a selection of several items changes nothing. The Symbol, Cover and Text tools don't cycle.
- **Lasso on All:** a selection holding only Ink, or only Symbols and Covers, works as with that target. One that mixes Ink with anything else, or holds a Text box, can only be moved and deleted, each one undo step: it shows no resize, rotate or width handles, and Copy and the swatches are greyed. A loop takes Symbols, Covers and Text boxes only when they are fully inside; "Include partly enclosed strokes" applies to Ink only. Text boxes are restyled and opened for typing with the Text tool, never with the Lasso. A drag starting on an unselected item always starts a loop on All: tap an item to select it, then drag to move it.
- **The Lasso's slot** is the same for every target, with what doesn't fit greyed: the target control, Delete, Copy, Paste and the Symbol palette's swatches.
- **Copy and Paste:** Ink as described in Ink mode; Symbols and Covers by the same paste rules, a pasted Symbol taking its new Page's Symbol scale and a pasted Cover sampling the paper again. A selection that mixes Ink with anything else, or holds a Text box, can't be copied. Paste works whatever the target, greyed only when nothing is copied.
- **Picking another tool or changing the target** clears the selection. With the Lasso, Undo and Redo select everything they put back, whatever the target, when it is all on one Page on screen (otherwise nothing), items on a hidden layer included (see Layers, undo and saving). A selection made by Undo, Redo or Paste that doesn't all fit the target can only be moved and deleted. The other tools reselect as in Edit mode → Reselect.

### Ink mode

Freehand Ink, kept as drawn (trimmed to its Page).

| Tool | Colours | Size |
|---|---|---|
| Pen | Palette (starts black, blue, red, green) + Add colour | 3 size presets + slider, 0.5–10 pt |
| Highlighter | Palette (starts yellow, green, pink) + Add colour | 3 size presets + slider, 4–30 pt |
| Eraser (target Ink) | — (area and stroke modes) | 3 size presets + slider, 2–40 pt |
| Lasso (target Ink) | — | — |

- Sizes are measured on the Page, not the screen, so a stroke keeps its thickness relative to the notes at any zoom.
- A stroke belongs to one Page. A stroke drawn across into the other Page of a spread is split at the edge when the pen lifts, into one stroke per Page (one undo step); the parts outside any Page (the surround, the gap between Pages) are trimmed. A stroke that leaves a Page and comes back becomes separate strokes, and one that starts off any Page keeps its parts that are on a Page. While drawing, the whole line shows.
- **Holding the S Pen side button** erases the current target while held (not with the Text tool; see Eraser, Lasso and their target); releasing it returns to the previous tool. On iPad the trigger is decided at the port (the Apple Pencil has no side button).
- **The toolbar** keeps one width and position for every tool: buttons never move under the pen.
- **The panel** above the toolbar (never a dialog) holds either the colour picker (a saturation/brightness square and a hue strip, with the tool's factory colours under it, and **Cancel** and **Save**) or a size preset's slider. It opens three ways: the **+ Add colour** button at the end of the palette (Save adds the colour to the end of the tool's palette and selects it), tapping the selected colour (edits that palette colour: Save replaces it app-wide; strokes already drawn keep their colour), or tapping the selected size preset (see Size presets). There is no separate "Colour and size" button. The colour-picker and size-slider panels (in the Sheet and on the Settings page) show no text other than their buttons (Cancel, Save, Delete); the AA and Aa sliders show their %, and other panels (Layers, the Link field) keep their labels. A pen touch outside the panel, or a finger gesture that navigates (an edge tap, a flick that turns the Page, a pinch past the threshold), closes it (an unsaved colour is discarded, as with Cancel) and still does its job (a stroke draws, a toolbar button works, the Page turns or zooms). While a Text box is being typed in, any finger tap, an edge or Link tap included, only closes the panel. A finger tap away from the edges only closes the panel and keeps the selection; the next one clears it. A resting finger or palm outside the panel never closes it.
- **Palettes:** the pen and the highlighter each have one app-wide palette, kept across Sheets and restarts. A colour joins it only through Save; every colour drawn with is a palette colour. Saving a colour that is already in the palette (when adding, or by editing one to match another) keeps one swatch and selects it. The toolbar shows about five swatches and scrolls sideways beyond that, with an edge fade; the + Add colour button stays fixed at the end.
- A custom highlighter colour keeps the highlighter's translucency: the picker sets the hue, not the opacity.
- **Size presets** (three per tool, pen, highlighter and eraser) are app-wide and editable. The panel opened by tapping the selected size preset edits that preset, and the presets re-sort small to large on release. Sizes come only from the presets: there is no size for one Sheet only.
- **Size cursor:** while the pen hovers over a Page with the pen, highlighter or eraser, a circle the size of the current tool's stroke (or eraser) shows under the tip. The circle shows with the Pen, the Highlighter and the Eraser on Ink or All, and, except with the Text tool, while the side button is held on Ink or All (then at the eraser's size). Samsung's own hover pointer is hidden over the Page if it shows on top. Android only; on iPad it is decided at the port.

**Lasso (target Ink):** circle strokes with the pen; as in Samsung Notes, a stroke is selected only if it is fully inside the lasso. The "Include partly enclosed strokes" Setting (off by default, app-wide, changed only on the Settings page) also selects strokes with most of their length inside. Tapping a stroke with the Lasso tool selects that stroke alone (overlapping strokes: see Lasso taps); tapping empty space clears the selection. There is no rectangle selection in V1.0. The selection can be:

- **moved** by dragging,
- **resized** with corner handles, keeping its proportions (stroke thickness scales with it),
- **rotated** with a rotate handle (free, snapping at every right angle: 0°, 90°, 180° and 270°),
- **copied** and **pasted** on any Page of the same Sheet, at the same position and size in Page units, already selected, with Copy and Paste buttons in the toolbar. A paste lands on the Page the pen last touched (the first shown Page if that one is off screen). On the Page it was copied from, it is offset a little down and right so the copy shows; each further paste on that Page steps the same amount further. Strokes that would fall off the Page are moved inside its edge; a selection larger than the Page is first scaled down to fit. Copy and Paste show with the Lasso tool; Paste works whenever something is copied, even with nothing selected and whatever the target. The copy lasts while the Sheet is open, across tool switches. Pasting into another Sheet is Post-V1.0.
- **deleted** from the toolbar.

A move, resize or rotate never takes strokes off the Page: the selection stops at the Page edge. A selection is a stroke's whole Ink, highlighter strokes included. A selection is on one Page: a lasso selects only strokes on the Page it starts on, so the two parts of a stroke split at a Page edge are selected separately. With the Lasso, undoing or redoing any Ink step (a drawn or erased stroke included) leaves the strokes it puts back selected, by the rule in Eraser, Lasso and their target, so the user can try again straight away. A paste is one undo step; Copy is not an undo step.

### Edit mode

Printed-look Symbols, and Covers over Printed markings.

**Symbols**, built in this order:

1. **Fingerings:** 0, 1, 2, 3, 4
2. **Articulations:** tenuto, staccato, accent, fermata
3. **Bowings:** up-bow, down-bow, retake
4. **Dynamic letters:** pp, p, mp, mf, f, ff, sfz, fp
5. **Ties/slurs:** one Slur button (a tie is a short, flat slur); tap start and tap end, or drag from start to end. A slur is always horizontal: its end is placed at the start's height. It is placed arching above, and its arch height follows printed-music spacing: 2·(2/π)·atan(π·0.25·L/4) staff spaces for a length of L staff spaces (about 0.5 for a short tie, rising towards 2 for long slurs), so the Symbol scale (detection and the AA slider) sets it. Selected, it shows three dots: start and end (dragging one moves only that end, sideways) and a direction dot drawn just outside the arch, away from the notes (dragging it more than 1 staff space to the other side of the line flips the slur above/below; a smaller drag springs back; it never sets the height). No corner resize
6. **Hairpins:** crescendo and decrescendo, two buttons; tap start and tap end, or drag from start to end, as a slur. A hairpin is always horizontal (its end is placed at the start's height), drawn as two thin straight lines (about 0.16 staff space) meeting at a point and opening symmetrically about the centre line. The chosen button sets the direction whatever the order of the two points: a crescendo opens to the right, a decrescendo to the left. The opening is automatic: 1.25·(2/π)·atan(π·L/8) staff spaces for a length of L staff spaces (about 0.5 at 2, 0.9 at 6, never over 1.25), so the Symbol scale sets it and a change of length updates it. A hairpin is at least 1 staff space long. Selected, it shows two dots on its centre line, start and end, each touching the inside of the selection frame on its side; on a hairpin shorter than the frame's minimum size the dots stay at the frame's inner edges, apart from the hairpin's ends, and catch the pen at their full size (#17 Q16). Dragging one moves only that end, sideways, by the pen's movement; dragged past the other end, it inverts the hairpin (crescendo ↔ decrescendo, the open end staying with the dot that was open), skipping the 1 staff space around the other end, in the same undo step. No opening handle, no corner resize, no crescendo/decrescendo switch (erase and place the other)

Text dynamics ("cresc.", "dim.", "subito") are written as Ink or a Text box.

**Toolbar:** the Edit tools are Symbol and Cover (its icon a mosaic pattern); the Lasso and the Eraser act on Symbols through their target. With the Symbol tool, the slot holds a group switch (a button showing the group's Symbol; tapping it lists the six groups in the panel, each as its Symbol's icon), the chosen group's Symbols (each button shows the Symbol as printed, never a text label; the Dynamic group's glyphs share one font size, the largest at which the widest fits its button, on one baseline), the current colour swatch (opens the palette in the panel) and a Symbol scale button, "AA" (opens the scale slider with its % label in the panel). With Cover, it holds Delete. The Lasso's slot: see Eraser, Lasso and their target.

**Placing:** pick a Symbol in the slot and put the pen down on the Page: the Symbol shows under the tip at once, follows the pen while it drags, and is placed and selected where the pen lifts (one undo step), so it can still be dragged or resized afterwards. The Symbol belongs to the Page under the pen tip when it goes down (a pen down off any Page places nothing); a placement dragged past that Page's edge stays on it, its whole frame pushed inside (Layers, undo and saving → every Annotation stays inside its Page); one whose lift is lost is placed where it was shown; a tool switch during it drops it. With the Symbol tool, only Symbols of the chosen group can be selected or moved: tapping an existing Symbol of that group selects it instead of placing another, while a pen down (tap or drag) on a Symbol of another group acts as empty Page and places the current Symbol there, so a fingering can go under a slur's arch. Choosing another group clears a selection that no longer matches it. A pen tap on empty Page while a Symbol is selected places another, so fingerings go down tap after tap (a finger tap clears the selection, see Input). With the Symbol tool, a selected Symbol catches the pen only inside its drawn frame (move) or on a drawn corner handle, no larger than the dot (resize); a pen down anywhere else places a new Symbol, even right next to the frame. A selected slur catches the pen anywhere inside its frame (move) or on its three dots (an end dot moves that end, the direction dot flips it). A selected hairpin catches the pen anywhere inside its frame (move) or on its two end dots; an unselected one is selected by a tap inside its wedge or within about 8 dp of its lines (with another group chosen, the wedge is empty Page). An unselected slur is selected only by a tap on or near its drawn curve (about 8 dp), so a tap under its arch, beyond that reach, starts a new slur (under a short arch, at the default Symbol scale, the whole space is within the reach and a tap there selects the slur; #34 Q14). The Symbol tool's slot has no Delete: a wrong placement goes with Undo, the Eraser, the side button, or Lasso and Delete. Ties/slurs and hairpins are placed with two taps (start, end) or one drag from start to end, and are then selected with their handles. Between the two taps only a dot shows at the start (no preview following the pen), and Undo (enabled meanwhile) only cancels the first tap, leaving the history alone; a second tap on an existing Symbol ends the slur there; a first tap whose lift is lost still sets the start, and a zero-length slur is never made. A drag that lifts within the tap distance of its start counts as the first tap. A slur takes the colour current at its second tap, so a swatch picked between the two taps applies. A placement is one undo step.

**Changing:** tap a Symbol or Cover to select it (the Lasso on target Symbols or All selects either, of any group; the Symbol tool selects Symbols of the chosen group only, see Placing; the Cover tool Covers). Drag to move (pen down on an unselected Symbol and drag selects and moves it in one go, except with the Lasso on All, where it starts a loop; the move stops at the Page edge), handles to resize (the frame stops growing at the Page edge while its other sides follow the pen; at least 2 pt). The selection frame is drawn about 6 dp outside the selected Symbols on every side, at any zoom. Delete button in the toolbar. A selection's handles and frame take the pen before the Page under them, also where they reach over the next Page of a spread. Undoing or redoing a change leaves its Symbols and Covers selected (by tool, see Reselect).

**Edit Lasso** (the Lasso on target Symbols): circling with the pen selects every Symbol and Cover fully inside the loop, on the Page it starts on (no "partly enclosed" switch). A loop may start on empty Page or on an unselected Cover (Covers move only once selected); the Cover it starts on counts as inside when the rest of the loop goes around it (it passes beyond all four sides and, closed, holds at least 3/4 of the Cover). A multiple selection can be moved, deleted and recoloured together; resize handles show only for a single selection. A move stops at the Page edge. Recolouring changes only the Symbols in the selection, and the colour swatches are greyed when there is nothing to recolour (nothing selected, or only Covers). A pen tap on empty space clears the selection; a tap inside a multiple selection's frame changes nothing. There is no rotate for Symbols and Covers. Each action is one undo step.

**Side button:** see Eraser, Lasso and their target.

**Eraser (target Symbols):** it (and the side button) removes a whole Symbol when it touches any part of it (for a slur, its drawn curve, not the space under its arch; a tap selects a slur the same way; for a hairpin, its lines, not the space inside its wedge). It never removes Covers (Lasso and Delete those, so erasing a Symbol on a Cover leaves the Cover), and it has no area mode.

**Colour:** every Symbol starts in the Symbol palette's first colour, as Ink does (no separate default to set). The palette starts black, blue and red (app-wide, saved and edited like the Ink palettes), with the custom colour picker.
- **Symbol tool:** the current colour swatch opens the panel (no text, like the Ink panels) with the palette, the current colour ringed, and **+ Add colour**. Picking a swatch closes the panel and sets the colour new Symbols are placed in; if a Symbol is selected, it is recoloured too (one undo step). Tapping the ringed swatch opens the picker on it: Save replaces that palette colour app-wide, and Symbols already placed keep their colour.
- **Edit Lasso:** the swatches in the Lasso's slot are the palette's (no + Add colour), scrolling sideways past three. Picking one recolours every selected Symbol (one undo step) and leaves the Symbol tool's colour as it was. A swatch is ringed only when every selected Symbol has that palette colour; a mixed selection rings none.

**Size:** the Symbol scale is detected per Page from the staff-line spacing. A per-Sheet slider adjusts it, and a single Symbol can be resized. A Symbol's size is kept relative to its Page's Symbol scale, so a change of the scale resizes Symbols already placed (including Symbols placed before detection existed); for a slur it changes the line thickness and the arch height (both measured in staff spaces), and its endpoints stay put. Pages with no detectable staff (title pages, bad scans) use a fixed standard size (a 5 pt staff space). The slider runs from 50 % to 200 % in 5 % steps; every Sheet starts at 100 % (no Setting holds a default), and moving it is not an undo step. There is no per-Page override of the detected scale.

**Covers:** drag a rectangle over a Printed marking, then adjust with handles (the four corners, free aspect, the opposite corner fixed; no edge handles). The fill colour is sampled from the paper just outside the rectangle (a band 1–4 pt outside it, inside the Page; its most common colour, so a staff line or note crossing the band doesn't darken it), and sampled again where a moved or resized Cover is dropped (part of that step's undo). To change a printed tie or bowing, cover it and place a new Symbol.
- **Drawing:** with the Cover tool, a pen drag draws a new Cover, also when it starts on an unselected Cover or a Symbol; a lift within the tap slop draws nothing, and a side under 2 pt grows to 2 pt. While dragging, the rectangle shows as a dashed outline in the selection colour over a faint (30%) white fill. The Cover shows at the lift, selected; until its sampled colour arrives it takes the Sheet's last sampled Cover colour (white if none). The undo step is recorded once the colour arrives (Undo, Redo and Paste wait until then); if sampling fails or takes over 1 s, a new Cover is white and a moved, resized or pasted one keeps its colour. Closing the Sheet while a colour is being sampled waits for it (at most that 1 s), so the step is saved.
- **Erasing Symbols:** drawing a new Cover erases every Symbol (of any group) it touches, by the Eraser's rule (a slur's drawn curve, a hairpin's lines). While dragging, those Symbols are drawn faded (about 30%); dragging off one brings it back. The Cover and the erased Symbols are one undo step. Moving, resizing or pasting a Cover never erases: a Symbol under it stays on top, as does one placed on it later.
- **Taps:** with the Cover tool, a pen tap selects the Cover under it (only a selected Cover moves when dragged) and a tap on a Symbol or empty Page clears the selection; the Cover tool never selects Symbols. With the Lasso, taps follow Eraser, Lasso and their target → Lasso taps. Both hold inside a single selected Cover's frame too: a pen tap on a Symbol there follows these rules, while a drag moves the Cover.
- **Reselect:** undoing or redoing reselects by tool: the Lasso everything put back, whatever its target, the Symbol tool only Symbols of the chosen group, the Cover tool only Covers, the Text tool only Text boxes, the others nothing. Only what the undo or redo puts back counts: for a Cover drawn over Symbols, Redo puts back the Cover and Undo the Symbols. When it puts back both, a single-type tool selects nothing.

### Text mode

Typed, printed-look text in Text boxes.

- **Placing:** tap to place a Text box, then type with the on-screen keyboard (handwriting-to-text keyboards work too). A new box is as wide as its words and wraps at half the Page's width, until a side handle is dragged, which fixes its width. A pen tap on empty Page while a box is selected or being typed in only finishes that box (clears the selection, ends the typing); the next tap places a new one. A pen tap on another Text box while typing ends the typing and selects that box. A drag on empty Page places nothing, and a new box closed with nothing typed leaves nothing.
- **Typing:** Enter starts a new line, and the keyboard starts in lower case. The pen places the cursor with a tap and selects text, letter by letter, with a drag across it; no cursor or selection handles are shown (they would grow with the zoom), so a selection is changed by selecting again. A short finger tap inside the box being typed in places the cursor too, following the edge-tap palm rules, and wins over the page-turn edge area and over opening a Link; a finger hold does nothing there, and swipes and pinches starting there navigate as usual (a turn that takes the box's Page off the screen ends the typing). With a panel open, the first finger tap only closes the panel. If the keyboard would hide the line being typed, the Page slides up just enough to show it above the toolbar and slides back when the keyboard closes; zoom and Page stay as they are. Back hides the keyboard, then ends the typing, then closes the Sheet. A box left empty is deleted.
- **Undo while typing** takes back everything typed since the box was opened, as one step, and ends the typing; Redo brings it back. Font, colour and size changes made while typing belong to that same step.
- **Font:** a printed-look serif in **italic** (for "pizz.", "cresc.") or **regular** (for plain notes such as "breathe"). One font per Text box; no mixed styling inside a box.
- **Toolbar:** the Text tool's slot holds the font switch (Italic | Regular, each in its own style), the colour swatches with + Add colour, an "Aa" size button, then Link and Delete (enabled only with a Text box selected). Aa opens a vertical slider above the button's centre on screen (kept on screen when the slot is scrolled) that shows the current size in %, and closes like the panels. The size changes live while dragging; each release is one undo step. Font, colour and size change the selected Text box (one undo step each, except while typing; see Undo while typing), or set the next Text box when none is selected. While the keyboard is up, the toolbar and its panel sit above it, and changing font, colour or size keeps the keyboard up.
- **Colour:** the Symbol palette and its colour picker, with a current colour of its own. It is black whenever a Sheet opens, even if black isn't in the palette (then no swatch is ringed); a colour picked lasts until the Sheet is closed. The ring shows the selected box's colour, or else the current one, and + Add colour recolours the selected box.
- **Size:** at 100 % a new box is 2.2 staff spaces at its Page's Symbol scale (detection and the AA slider) when it is placed; the Aa value, 100 % when a Sheet opens, applies to the next box; the size slider runs from 50 % to 200 % in 5 % steps, 100 % being the size a new box would get on that Page now. A placed box that falls outside that range after an AA change shows its true value with the knob at the nearest end, and changes only when the slider is moved. The Symbol scale sets only this starting size: moving the AA slider, or a staff detection that finishes later, never resizes text already placed.
- **Changing:** with the Text tool, tap a Text box to select it; drag to move, handles set the box width (text wraps inside; the size slider sets the font size, and the box grows in height to fit; at the bottom of its Page it moves up as it grows, so it stays inside the Page), delete button in the toolbar. Double-tap to edit the words (the cursor goes to the end). Text is left-aligned with a 1.2 line height and is never rotated; a box taller than its Page is cut off at the Page's bottom edge. The Eraser never removes Text boxes, and with the Text tool the S Pen side button does nothing.
- **Links:** a "Link" button on a selected Text box opens a field in the panel for a web URL (http or https only: anything else shows an error under the field and Save stays disabled), with Cancel, Save and, when the box already has a Link, Remove link. The whole box becomes the Link and is drawn underlined. A **finger** tap on a Link shows an "Open \<site\>?" bar above the toolbar (not a dialog); confirming opens the browser. A finger tap on a Link follows the edge-tap palm rules (lifts within 0.25 s; ignored within 0.15 s of the pen). A **pen** tap only selects it. A finger tap on a Link always opens it, even inside the page-turn edge area, unless the box is being typed in, a panel is open while typing (see Typing for both), or the Link is out of view on a hidden layer. A see-through Link opens.

### Layers, undo and saving

- There are three layers, each with a show/hide toggle: **Ink**, **Edit** and **Text**. Covers sit under Symbols on the Edit layer, so hiding it brings back the Printed markings under the Covers. Hiding all three shows the Sheet exactly as printed, until a tool is used on the Page or picked (see see-through below).
- Every Annotation stays inside its Page: placing, moving, resizing or rotating it stops its whole frame at the Page edge (a slur's frame includes its arch), so nothing drawn on one Page shows over the next one in a spread (#33). The frame is the Annotation's own drawn bounds; a selection frame drawn outside them may cross the edge. A slur flipped near an edge is pushed back inside; dragging a slur's end dot stops once its arch reaches the edge. When the Symbol scale slider grows Symbols near an edge, they are drawn pushed inside, but their saved places don't change, so turning the slider back returns them to where they were; a move or resize starts from where the Symbol is drawn and saves that place. In a multiple selection, a member that is already across an edge (see below) is pushed inside while the rest move as dragged, in the same undo step. A stroke drawn across into the other Page is split at the edge, so each part stays on its Page (see Ink mode). Annotations saved across an edge before this rule keep their saved place, but are drawn, tapped and erased pushed inside their Page; the first time they are moved or resized, the pushed place is saved (#33 Q15).
- Stacking, bottom to top: Page → Covers → Symbols → Text boxes → Ink. The highlighter blends (multiply) so the notes under it stay sharp.
- The toggles are switches in the panel, opened by the **Layers** button at the right end of the toolbar (a dot on the button shows when a layer is hidden); the panel opens and closes like the others. Any layer can be hidden, the current tool's included. Only the switches turn a layer on or off.
- **A hidden layer the selected tool works on shows see-through** (at 70 % opacity), and goes out of view again once neither the selected tool nor its target uses it. Switching a layer off always hides it fully first, also when the selected tool works on it; it then shows see-through once that tool is used on the Page (that first touch already works on it), another tool that works on it is picked, or the target is changed to one that includes it. A Sheet opened with a layer off starts with it fully hidden in the same way. Undo, Redo and Paste work on a layer out of view too. When they select items on it, it shows see-through until those items are deselected, whatever the target; when they select nothing there, it stays out of view. The drawing tools work on their mode's layer, the Eraser and the Lasso on their target's layers (All: Ink and Edit for the Eraser, also Text for the Lasso). While the side button is held, the eraser's target counts too (not with the Text tool). See-through items can be selected, changed and erased, and new ones look see-through too. A see-through Cover lets the Printed marking under it show through.
- Layer toggles are remembered per Sheet.
- Each Sheet has its own undo/redo history, covering Ink (including lasso actions), Symbols, Covers and Text boxes. It lasts while the Sheet is open and is cleared on close.
- Saving is automatic. There is no Save button.

### Settings

A full page opened from a gear icon on the home screen. It holds app-wide Settings: the defaults every Sheet starts with. A change of the chosen tool, colour or size in a Sheet's toolbar lasts only while that Sheet is open (palettes, size presets and the lasso switch are app-wide and saved at once), and per-Sheet choices (layer toggles, Symbol scale slider) stay in the Sheet. The eraser has no Setting: its last mode and size carry over to the next Sheet while the app runs.

- Each feature declares its own Settings (name, type, default). The page is built from those declarations, grouped by feature, and the type picks the control (toggle, slider, choice, palette, size presets). A palette control shows its colours and the same custom colour picker as the toolbar.
- Changes are saved instantly and covered by Android backup. There is no user-editable config file.
- V1.0 Settings:
  - **Reading:** landscape turns advance two Pages or one.
  - **Ink:** the pen and highlighter palettes, the size presets, and "Include partly enclosed strokes" for the lasso. A Sheet opens with the pen and highlighter on their palette's first colour and their middle size preset; there is no separate default to set. The palettes are edited here without an edit mode: tapping a swatch opens its colour panel with Delete, Cancel and Save (the last colour left has no Delete), hold and drag reorders (the hold gives a short vibration, and the other swatches slide aside while one is dragged; dragging a colour to the front makes Sheets start with it), and **+ Add colour** opens the same picker with Cancel and Save. Each palette keeps at least one colour, and a deletion shows an Undo bar with the deleted colour's swatch. The hint under each palette reads "Tap a colour to edit or delete it; hold and drag to reorder." The size presets of the pen, highlighter and eraser are edited here too, each shown with a stroke preview at its size; tapping one opens its slider, and they re-sort small to large on release. One "Restore default palettes and presets" button brings back the factory values (and keeps saved colours), after a confirmation in place (the button turns into "Restore? Cancel / Restore", not a dialog). Strokes already drawn keep their colour whatever is deleted.
  - **Edit:** the Symbol palette, edited like the Ink palettes (its first colour is the one new Symbols start in).
  - **Text:** default font (italic or regular; starts italic).
  - **Links:** ask "Open \<site\>?" before opening (on by default), or open straight away.

### Post-V1.0

- Export and import of Settings.
- Per-Sheet settings (including per-Page ones) that override the app-wide Settings, such as advancing by one Page in landscape.
- **Sharps/flats/naturals** as Symbols, with spacing adjustment. Making room may need notes or barlines moved, which needs the music data below.
- Pasting Ink into another Sheet.
- Linked parts: the parts of a stroke split at a Page edge selected, moved and resized as one, with a selection spanning both Pages of a spread.
- Recognising a palm by its contact size (revisit for V1.0 if palms still get through after #24).
- **Handwriting to Symbols:** write a marking by hand and have it converted to a printed-look Symbol, possibly using a small on-device model.
- **Gesture Covers:** a scribble or cross over a Printed marking applies a Cover automatically. Which gesture is undecided.
- Free-form Cover shapes.
- **Erasing Printed markings:** the Eraser on target Symbols also removes Printed markings it touches, by covering them automatically. Related to Gesture Covers.
- **Automatic bar counting:** detect barlines and number every bar.
- **Music data:** notes and barlines as a hidden layer the app reads but never displays, from MusicXML import and/or optical music recognition (OMR) on the PDF. Needed for bar counting, sharps/flats spacing and playback. Decided together with Feature 3.
- Export a Sheet with its Annotations as a flattened PDF.
- Folders and set lists.

## Feature 2: Sheet fixing (Post-V1.0)

Scanned Pages may be skewed, discoloured, or printed small.

- Apply perspective correction and mesh warp to straighten Pages, and fill discoloured areas. Existing Annotations must move with the Page.
- **Crop and enlarge:** a saved crop per Page that trims margins and empty space so the music fills more of the screen, with "apply to all Pages". The PDF is not changed and Annotations stay in the original Page coordinates, so removing a crop loses nothing.

## Feature 3: Automatic page flipping (Post-V1.0)

- Listen through the microphone and turn the page at the right time. The music may come from the whole orchestra, not just the violin. The approach (following notes from music data, or aligning to an imported recording) is decided when this feature is grilled.
- Accept page-turn signals (left/right) from a Bluetooth device, custom or off-the-shelf.

## Feature 4: Metronome (Post-V1.0)

A built-in metronome.

## Nice-to-have

Built only once the app is stable after deploying. Specifics are not decided yet.

- **Page navigation:** partial page flipping (the upper half turns first), coda jumps integrated with page flipping, reflow (detect each system and lay systems out again, larger or continuous across Page breaks).
- **Page editing:** page deletion, merging Pages from several Sheets into one Sheet.
- **Annotation extras:** custom Symbols, note-name Symbols (F#, G…), handwriting beautification (smooth jagged edges).
- **Playback and audio:** MIDI-like playback of selected bars (optionally looping, with or without delays) or the whole Sheet, with or without a synced metronome; imported audio playing in the background with a red line showing progress; built-in tuner.
- **Recording:** front-camera recording for practice and concerts, playable in the app, showing the battery level when low.
- **Practice:** practice streak.
- **Appearance:** custom background around the Page, including an imported image with adjustable opacity.
- **Ensemble:** conductor score integration with the other features.
