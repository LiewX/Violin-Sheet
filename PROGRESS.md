# Progress

Status overview. Scope is in [`docs/SPECS.md`](docs/SPECS.md); detailed work items are in GitHub Issues.

| Feature | Sub-feature | Status | Next Step |
|---|---|---|---|
| Setup | Docs: spec, glossary, ADR 0001–0003, agent skills, directory layout (`CLAUDE.md`), [workflow ideas](docs/workflow-ideas.md), [orchestration](.claude/skills/orchestrate/SKILL.md) with `model:` labels on #7–#21, `implementer`/`reviewer` agent types and the token review (2026-11-26); spec re-reviewed 2026-11-26; cleanup 2026-11-28 (workflow ideas 60–63 written, 65–66 added); cleanup 2026-11-29 (token review idea 102; ideas 103–105 open, to grill); cleanup 2026-12-03 (token review idea 178; ideas 179–183 grilled and written; 184–185 open); workflow-ideas grilling 2026-12-04 (98 of 106 open ideas closed, helpers in #41, test Sheet "Test Paper" added, 928ab39; ideas 260–264, grilled and written in 330f0f3; ideas 268–270 (one-part issues skip the full script run, graphify as a command, reviewer's `gh --json`) in 5fd5d85); second workflow-ideas grilling 2026-12-04 (every open idea closed: rules 17b76d5, test helpers 775045a, script helpers 1ef4f28; idea 274 open) | Done | V1.0 is broken into GitHub issues #1–#21 (`ready-for-agent`, with blocking links) |
| Setup | Project skeleton (Kotlin Multiplatform modules, Compose Multiplatform, Room storage — ADR 0003) | Done | #1 verified on the Galaxy Tab S9+ 2026-11-26. Android Ink API 1.0 added in #6 |
| 1. Annotation editing | Sheet import and list (rename, delete with undo bar, backup without PDFs + hash reattach) | Done | #1, #3. A real Google backup/restore is only simulated (PDF files deleted); see `docs/manual-checks.md` |
| 1. Annotation editing | PDF Page rendering, zoom/pan, page turns, 1-up/2-up layout | Done | #2, #4 |
| 1. Annotation editing | Ink mode: pen, highlighter, eraser, side-button erase | Done | #6, #8 |
| 1. Annotation editing | Ink lasso: move, resize, rotate, copy/paste within a Sheet, delete | Done | #10 lasso, tap to select, move/resize/rotate/delete; #11 Copy/Paste (paste on the pen's last Page, steps on its source Page, clamped/scaled to fit). Next: #12 (toolbar layout chosen 2026-11-28, in SPECS → Modes) |
| 1. Annotation editing | Colour picker and size sliders | Done | #9: HSV picker and size sliders in a panel above the toolbar; the same picker on the Settings page. Token use to compare with #8 at the next cleanup |
| 1. Annotation editing | Saved colour palettes and editable size presets | Done | #22: palettes with + Add colour and editing in the Sheet; Settings → Ink edits palettes (tap to edit or delete, hold and drag to reorder, Undo) and size presets; Sheets start on the first colour and middle preset (no stored defaults) |
| 1. Annotation editing | Fixes from use (2026-11-27): toolbar keeps one width, palm rejection for navigation, strokes split at Page edges | Done | #23 toolbar, #24 palm rules, #25 strokes split at Page edges |
| 1. Annotation editing | Symbols: fingerings | Done | #12: Edit mode (Symbol, Select, Eraser; Cover greyed until #18), mode switch and one-width bar across modes, fingerings 0–4 in Bravura, place/select/move/resize/erase with undo; Symbol table (DB v7). Next: #13 |
| 1. Annotation editing | Fixes from the manual check (2026-11-28) | Done | #27 done: drag-to-place, Edit Lasso (move/delete several; recolour swatches in #14), side button erases Symbols, finger tap clears the selection. #28 done: palm window 0.15 s, the panel closes only on a pen touch or a navigating finger (a middle tap only closes it). #29 done: size circle under the hovering pen. #30 done: text-free panels, Restore confirmation, reorder feedback, mosaic Cover icon. Next: #13 |
| 1. Annotation editing | Symbols: articulations, bowings, dynamic letters | Done | #13: tenuto, staccato, accent, fermata; down-bow, up-bow, retake (breath comma); pp–ff, sfz, fp, in Bravura, placed and edited like fingerings |
| 1. Annotation editing | Symbols: colour | Done | #14: Symbol palette (black, blue, red; Settings → Edit), the Symbol tool's colour panel (sets the placing colour, recolours a selected Symbol), Edit Lasso swatches recolour the selection. #31 done: the Edit selection frame sits 6 dp outside the Symbols. The debug "Hands off: testing" label is done. #32 done: fixes from the 2026-11-29 manual check (Symbol tap target, hover pointer hidden, Dynamic buttons one size, Lasso ring). Script helpers (`sheet_id`, `delete_strokes`, `clear_staff_spaces`, `diffbox`) done. |
| 1. Annotation editing | Symbols: ties/slurs | Done | #16: one Slur button; drag or two taps; always horizontal, arch height from printed-music spacing (scaled by the AA slider), flip-only direction dot outside the arch; Eraser/tap on the drawn curve only. #33 (duplicate Symbol at a Page edge) needs triage. |
| 1. Annotation editing | Symbols: hairpins | Done | #34 done (Symbol tool selects only the chosen group; a selected slur moves by its frame). #33 done (every Symbol stays inside its Page; drawn place vs stored place). #17 done (crescendo/decrescendo, automatic opening, end drag inverts; Q16 short-hairpin end dots open in manual checks). Undo after a two-tap Symbol's first tap cancels only that tap (b2d10e8). #35 done (at fit the Page sits above the toolbar). |
| 1. Annotation editing | Symbol scale (staff-line detection + overrides) | Done | #15: staff space detected per Page (stored, DB v8), 5 pt fallback, per-Sheet AA slider 50–200 %. Size match on real Sheets is in `docs/manual-checks.md` |
| 1. Annotation editing | Covers | Done | #18: draw, move, resize, delete, Edit Lasso with Covers, sampled paper colour, Symbols under a new Cover erased in the same step (database v9). A still tap reaches a Symbol on a selected Cover (fix after #18). Next: #19 |
| 1. Annotation editing | Toolbar: tool row without a mode switch, shared Eraser/Lasso target (Ink, Symbols, All), copying Symbols and Covers | In Progress | #36 done: tool row, shared Eraser/Lasso target (Ink, Symbols), tap cycling, one Lasso slot, misfit selections move and delete. #19 (Text boxes) done. #37 done: target All (Eraser erases Ink and Symbols in one undo step, side button and size circle with every tool; Lasso selects Ink, Symbols, Covers and Text boxes together, taps cycle across kinds, a mixed selection moves as one group clamped at the Page edge and deletes in one step, Undo reselects Text boxes). #42 done: check scripts skip unchanged APK installs, `seed_text_box`, `delete_symbols`, several side-button runs per call (about 3× faster). #38 done: Copy and Paste for Symbols and Covers (one clipboard, pasted Covers resample the paper, one undo step, Copy greyed for mixed or Text selections, Paste on every target). #20 (Links) done. #21 (Layers) done: every toolbar panel pops up above its button, within the bar's width |
| 1. Annotation editing | Text mode: Text boxes (italic/regular) and Links | Done | #19 done: place, type, edit, restyle (font, colour, Aa size), width, move, delete, all undoable; keyboard lift; finger taps while typing; no handles, pen drag selects (database v10, with the Link column). Deferred: TalkBack touch area of a half-scrolled slot button overlaps the Lasso button. Real S Pen keyboard fix done (63b4bee). #40 done: with the Text tool, finger taps place, select and open Text boxes; a pen tap on the selected box opens it. #41 done: check-script helpers (cached `ui` lookups, `enabled_of`, `shot_still`, `scripts/test-counts.py`). #20 done: Link button and field (http/https only), underlined linked boxes, finger tap shows "Open <site>?" above the toolbar (wins over the edge turn; pen only selects), Setting "Ask before opening Links"; the hidden-layer rule comes with #21 |
| 1. Annotation editing | Layers (Ink, Edit, Text) and visibility toggles | Done | #21 done: switches per Sheet (DB v11), see-through at 70 % for the tool's layers, the target moves off a switched-off layer, side-button hover, see-through message with Toggle back, out-of-view Links don't open. Manual checks in `docs/manual-checks.md` |
| 1. Annotation editing | AA as a per-Page setting | Not Started | #39, to be discussed before any design |
| 1. Annotation editing | Settings page (feature-declared app-wide defaults) | In Progress | Page, registry and Reading Setting done (#5); Ink, Edit and Text (default font, #19) done; Links Setting done (#20) |
| 1. Annotation editing | Undo/redo | In Progress | Undo stack, Ink draw/highlight/erase (#7, #8), lasso (#10, #11) Symbol (#12), Cover (#18) and Text box (#19) commands done |
| 1. Annotation editing | Autosave | Not Started | — |
| 1. Annotation editing | Fixes from the manual checks of 2026-12-05 | In Progress | Grilled and in SPECS; #56 toolbar done (portrait Symbol row follows the group, slot panels stay where they opened, badge clear of the ring); next #57 slurs, #58 frames and Covers, #59 Lasso, in that order, before #55 |
| 1. Annotation editing | Release (signed APK, dev package, R8, icon) | In Progress | Decided 2026-12-05 (SPECS → Release, ADR 0004); #53 build setup done (dev package `com.violinsheet.debug`, 1.0.0, R8, `scripts/make-release-key.sh` and `sign-release.sh`); the user creates the release key; #54 icon (mockup with the user), #55 tablet switch-over (with the user) |
| 1. Annotation editing | Sharps/flats/naturals with spacing adjustment | Post-V1.0 | Needs music data |
| 1. Annotation editing | Paste Ink across Sheets | Post-V1.0 | — |
| 1. Annotation editing | Export/import Settings | Post-V1.0 | — |
| 1. Annotation editing | Handwriting to Symbols | Post-V1.0 | — |
| 1. Annotation editing | Gesture Covers (scribble/cross) | Post-V1.0 | Decide which gesture |
| 1. Annotation editing | Free-form Cover shapes | Post-V1.0 | — |
| 1. Annotation editing | Covering Printed markings with the Eraser (automatic Cover) | Post-V1.0 | Researched (`docs/research/erasing-printed-markings.md`); issues #43–#52; 16 of 24 questions grilled (#45), the rest after #43/#44 |
| 1. Annotation editing | Automatic bar counting | Post-V1.0 | — |
| 1. Annotation editing | Music data (MusicXML and/or OMR, hidden layer) | Post-V1.0 | Decide with Feature 3 |
| 1. Annotation editing | Flattened PDF export | Post-V1.0 | — |
| 1. Annotation editing | Folders and set lists | Post-V1.0 | — |
| 1. Annotation editing | Per-Sheet and per-Page settings | Post-V1.0 | — |
| Platform | iPad port (Apple Pencil) | Post-V1.0 | Decide hold-to-erase trigger; recheck Compose `UIKitView` interop |
| 2. Sheet fixing | Perspective correction, mesh warp, discolour fill | Post-V1.0 | — |
| 2. Sheet fixing | Crop and enlarge per Page | Post-V1.0 | — |
| 3. Automatic page flipping | Microphone listening | Post-V1.0 | Grill: music data vs recording alignment |
| 3. Automatic page flipping | Bluetooth page-turn device | Post-V1.0 | — |
| 4. Metronome | Built-in metronome | Post-V1.0 | — |
| Nice-to-have | Page navigation (partial flip, coda jumps, reflow) | Nice-to-have | — |
| Nice-to-have | Page editing (page deletion, merge across Sheets) | Nice-to-have | — |
| Nice-to-have | Annotation extras (custom/note-name Symbols, beautification, Edit-mode lasso) | Nice-to-have | — |
| Nice-to-have | Playback and audio (MIDI bars, synced metronome, imported audio, tuner) | Nice-to-have | — |
| Nice-to-have | Recording (front camera) | Nice-to-have | — |
| Nice-to-have | Practice streak | Nice-to-have | — |
| Nice-to-have | Appearance (custom background) | Nice-to-have | — |
| Nice-to-have | Ensemble (conductor score) | Nice-to-have | — |
