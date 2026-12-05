# Size estimates

How big each implementer run was against its plan's `## Size` estimate, so the size rule (orchestrate skill → Loop
step 1 → Split by size too) is tuned on data. The orchestrator adds a part's row when it writes the plan (class,
drivers, estimate, rule version) and fills the finals at the token review (`cleanup` skill) from `scripts/agent-tokens.py` (or
writes "not measured"). Conclusions and proposed fixes go to `docs/workflow-ideas.md`; the numbers stay here.

**Classes:** logic/storage, refactor, UI, gestures (and geometry), investigation (the part's main work is to find
something: a bug's cause, an API's behaviour). A mixed part takes its highest-ratio class (gestures >
logic/storage > UI); a bundle of fixes takes its worst item's class. **Drivers:** source files edited / test files /
check scripts (expected reruns) / unknowns (items that must find something).

**Ratio** = Final ÷ Estimate, both without fix rounds (fix rounds stay out of the estimate). A row whose only figure
includes a fix round leaves Ratio blank and says so in the note.

**Proposals (grilled before written):** a ratio is only comparable between rule versions that multiply the same way
as the class's current one and add the same terms: v11 on for logic/storage, v10 on for the other classes (v9 added +7k per source file beyond 3, so
earlier ratios already hold the overrun it covers, and v10 raised every factor on the v9 ratios). Once a class has 5 or more rows with a Ratio under such versions,
the token review proposes that class's median ratio as a correction to the multiplying factor (the class's current
factor × the median: 2.0 for gestures and logic/storage, 1.65 for the others); the additive items (+7k per source file beyond 3, +10k per
`## For later parts`, +20k per unknown) stay as they are. Once about
15 rows have drivers, it checks whether a formula on the drivers predicts Final better than the class ratios.

## Rule history

| Version | Date | Rule after the change | Driven by |
|---|---|---|---|
| v1 | 2026-11-27 | Split by size too: each part aims under ~150k; a file-split refactor is its own part on sonnet | idea 50 |
| v2 | 2026-11-28 | +25% for a part with new UI or gestures | idea 81 |
| v3 | 2026-11-28 | Margin raised to +40% for new UI or gestures; +10k per earlier `## For later parts` read; fix rounds not estimated; cap ~150k | idea 89 |
| v4 | 2026-11-29 | +30% for a part with 3 or more tablet check scripts (on the base, so +70% with both) | idea 113 |
| v5 | 2026-11-29 | Base ×1.5 before the margins; split at 120k (was 150k); a bundle of 4+ unrelated fixes in 2 parts | ideas 125, 127 |
| v6 | 2026-11-29 | Each part gets a class and its drivers in this table; +20k per unknown on top of the factor | idea 138 |
| v7 | 2026-12-03 | Base ×1.8 for the gestures class (11 rows under v6, median ratio 1.18), ×1.5 for the others; 3 or more earlier `## For later parts` sections are quoted in the plan (no +10k), and a part over 120k is split whatever took it over | ideas 154, 159, 160 |
| v8 | 2026-12-04 | A part with 10 or more test files, or whose own work reruns earlier parts' scripts, is split whatever its estimate; the full script run before the review is its own sonnet step, outside the estimates | ideas 205, 206 |
| v9 | 2026-12-04 | +7k per source file edited beyond 3 (fit on 28 rows: Final ≈ 0.98 × estimate + 6.7k per source file − 19k); the logic/storage and UI factors stay 1.5 although both reached 5 rows (medians 1.21, 1.15), since raising them too would count the overrun twice. Re-check both at the next cleanup | idea 218 |
| v10 | 2026-12-04 | Factors raised about 10%: ×2.0 for gestures (was 1.8), ×1.65 for the others (was 1.5). Under v9 (#19, 14 parts) the medians were gestures 1.14 (5 rows), UI 1.10 (5), logic/storage 1.08 (4), and 5 of 14 parts ended over 120k | idea 249 |
| v11 | 2026-12-05 | ×2.0 for logic/storage (was 1.65): 6 rows under v10 (0.88, 1.54, 1.51, 1.15, 1.16, 1.30; median 1.23), 1.65 × 1.23 ≈ 2.0. UI and refactor stay 1.65. A mixed part's class order is now gestures > logic/storage > UI, so a storage + new UI part gets ×2.0 + 40% | idea 301 |

## Parts

Sizes in k tokens of final context. Backfilled from workflow ideas 45, 50, 81, 89, 102, 107, 110, 113, 125, 127 and 136
and this session's `agent-tokens.py` (session `1a7612be`); blank = not recorded at the time. Classes and drivers of
backfilled rows were assigned afterwards from the issue's content.

| Issue | Part | Model | Class | Drivers (files / tests / scripts / unknowns) | Estimate | Final | After fix | Ratio | Rule | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| #9 | 1 | sonnet | | | | 94 | | | — | before v1 (idea 45) |
| #10 | 1 | opus | | | | 99 | | | — | before v1 (idea 45) |
| #10 | 2 | opus | | | | | ~200 | | — | before v1; includes the fix round and two user changes (idea 45) |
| #23 | 1 | sonnet | | | | 38 | | | — | before v1 |
| #24 | 1 | opus | | | | 85 | | | — | before v1 |
| #25 | 1 | opus | | | | 148 | | | — | before v1 |
| #22 | 1 | opus | | | | 221 | | | — | before v1; ~67k tool output, the rest the agent's own work |
| #11 | 1 | sonnet | | | 110 | 124 | | 1.13 | v1 | |
| #12 | 1 | opus | | | 60 | 38 | | 0.63 | v1 | |
| #12 | 2 | opus | | | 70 | 59 | | 0.84 | v1 | |
| #12 | 3 | opus | | | 100 | 121 | | 1.21 | v1 | |
| #12 | 4 | opus | UI | | 120 | 140 | | 1.17 | v1 | |
| #12 | 5 | opus | gestures | | 130 | 161 | 98 | 1.24 | v1 | fix round fresh |
| #27 | 1 | sonnet | refactor | | 45 | 60 | | 1.33 | v2 | |
| #27 | 2 | opus | gestures | | 85 | 94 | | 1.11 | v2 | |
| #27 | 3 | opus | gestures | | 70 | | 109 | | v2 | only the figure with a fix round recorded |
| #27 | 4 | opus | gestures | | 70 | | 98 | | v2 | only the figure with a fix round recorded |
| #27 | 5 | opus | gestures | | 95 | 132 | | 1.39 | v2 | |
| #27 | 6 | opus | gestures | | 120 | 136 | 150 | 1.13 | v2 | |
| #28 | 1 | opus | | | 77 | 72 | | 0.94 | v3 | |
| #29 | 1 | sonnet | | | 70 | | 72 | | v3 | only the figure with a fix round recorded |
| #30 | 1 | sonnet | | | 77 | | 69 | | v3 | only the figure with a fix round recorded |
| #13 | 1 | sonnet | | | 45 | 52 | | 1.16 | v3 | |
| #14 | 1 | sonnet | | | 105 | 99 | | 0.94 | v3 | |
| #14 | 2 | sonnet | | | 66 | | 90 | | v3 | figure includes the fix round and part 3 |
| testing label | 1 | sonnet | UI | | 70 | | 54 | | v3 | only the figure with a fix round recorded |
| #31 | 1 | sonnet | UI | | 77 | | 84 | | v3 | only the figure with a fix round recorded (idea 107) |
| #15 | 1 | opus | logic/storage | | 60 | 60 | | 1.00 | v3 | |
| #15 | 2 | sonnet | refactor | | 35 | 37 | | 1.06 | v3 | |
| #15 | 3 | opus | logic/storage | | 90 | 99 | | 1.10 | v3 | |
| #15 | 4 (D) | opus | logic/storage | / / 4 / | 95 | 129 | | 1.36 | v3 | storage, a background trigger, a new device test |
| #15 | 5 (E) | opus | logic/storage | / / 1 / | 100 | 92 | 123 | 0.92 | v4 | |
| #32 | 1 | opus | investigation | | 102 | 194 | | 1.90 | v4 | 194k in idea 127, 196k in idea 125; four unrelated fixes, a drawing bug found only by `pixels`, API research |
| #16 | 1 | sonnet | refactor | | 55 | 98 | | 1.78 | v4 | |
| #16 | 2 | opus | gestures | | 87 | 150 | | 1.72 | v4 | |
| #16 | 3 | opus | gestures | | 90 | 149 | | 1.66 | v4 | |
| #16 | 4 | opus | gestures | | 114 | 145 | | 1.27 | v4 | |
| #16 | 5 | opus | gestures | | 80 | 109 | | 1.36 | v4 | |
| #16 | 6 | opus | gestures | 9 / 4 / 9 (8 rerun) / 0 | 120 | 177 | | 1.48 | v4 | drivers from its plan (files) and report (scripts); 116 Bash calls, mostly check scripts |
| helpers | 1 | sonnet | logic/storage | | | 61 | 26 | | v4 | no Size line (outside an issue); fix round fresh (session `1a7612be`) |
| guard | 1 | sonnet | logic/storage | 3 / 0 / 0 / 0 | | | 47 | | v5 | no Size line; one figure with the fix round (session `1a7612be`) |
| #34 | 1 | opus | gestures | 3 / 4 / 2 (several reruns) / 0 | 115 | 130 | 133 | 1.13 | v6 | session `cda32360`; fix round on the same implementer (3 nits) |
| #33 | 1 | opus | gestures | 5 / 1 / 2 / 0 | 105 | 119 | | 1.13 | v6 | session `cda32360` |
| #33 | 2 | opus | gestures | 2 / 2 / 3 / 0 | 112 | 96 | 123 | 0.86 | v6 | session `cda32360`; the fix round (1 should-fix, 5 nits, both parts' files) on the same implementer |
| #17 | 1 | sonnet | refactor | 6 / 1 / 0 / 0 | 53 | 49 | | 0.92 | v6 | session `cda32360` |
| #17 | 2 | opus | gestures | 9 / 4 / 2 / 0 | 105 | 157 | | 1.50 | v6 | check-opening merged into check-place to stay under 120k; 100 tool calls, the eraser check reworked on the tablet (dp reach covers a short wedge) |
| #17 | 3 | opus | gestures | 8 / 2 / 4 (2 reruns of part 2's) / 0 | 115 | 126 | 140 | 1.10 | v6 | session `cda32360`; fix round on the same implementer |
| Q16 | 1 | opus | gestures | 3 / 2 / 1 / 0 | 53 | 96 | 108 | 1.81 | v6 | small fix after #17 (session `cda32360`); one-script fixes have a high fixed cost (reading the skill, calibration) |
| #35 | 1 | sonnet | UI | 4 / 1 / 2 / 0 | 95 | 73 | 83 | 0.77 | v6 | session `ddce08a7`; fix round (a decision finding answered by the user) on the same implementer |
| #18 | 1 | sonnet | refactor | 6 / 12 / 0 / 0 | 60 | 72 | | 1.21 | v6 | session `ddce08a7`; the rename across 12 test files cost more than a move |
| #18 | 2 | opus | logic/storage | 10 / 3 / 1 / 0 | 82 | 99 | | 1.21 | v6 | session `ddce08a7` |
| #18 | 3 | opus | gestures | 8 / 2 / 0 / 0 | 104 | 126 | | 1.21 | v6 | session `ddce08a7` |
| #18 | 4 | opus | UI | 6 / 0 / 3 / 1 | 111 | 110 | | 0.99 | v6 | session `ddce08a7` |
| #18 | 5 | opus | gestures | 8 / 1 / 1 / 1 | 118 | 151 | | 1.28 | v6 | session `ddce08a7` |
| #18 | 6 | opus | gestures | 8 / 1 / 2 / 0 | 128 | 148 | | 1.15 | v6 | over 120k on reads; close fix folded in rather than a ninth part |
| #18 | 7 | opus | gestures | 6 / 1 / 1 / 0 | 94 | 111 | | 1.18 | v6 | session `ddce08a7` |
| #18 | 8 | opus | gestures | 8 / 3 / 2 / 0 | 125 | 177 | 241 | 1.42 | v6 | over 120k on reads; last part, Q24 fix and a file move folded in; 90 tool calls; fix round fresh (4 should-fix, Q25, comments in 39 files, all check scripts) |
| #36 | 1 | sonnet | refactor | 2 / 0 / 0 / 0 | 53 | 43 | | 0.81 | v7 | session `1c8ab557` |
| #36 | 2 | opus | logic/storage | 14 / 18 / 0 / 0 | 105 | 199 | | 1.90 | v7 | 18 test files changed by a script, then checked by hand; 101 tool calls |
| #36 | 3 | opus | logic/storage | 10 / 8 / 0 / 0 | 68 | 112 | | 1.64 | v7 | |
| #36 | 4 | opus | UI | 10 / 0 / 2 / 0 | 105 | 144 | | 1.37 | v7 | |
| #36 | 5 | opus | gestures | 6 / 2 / 1 / 0 | 91 | 130 | | 1.43 | v7 | |
| #36 | 6 | opus | gestures | 8 / 3 / 1 / 0 | 96 | 165 | | 1.72 | v7 | two earlier scripts rerun |
| #36 | 7 | opus | gestures | 8 / 2 / 1 / 0 | 101 | 190 | | 1.88 | v7 | three earlier scripts rerun, and the tablet incident |
| #36 | 8 | opus | UI | 8 / 2 / 3 / 0 | 102 | 213 | 236 | 2.09 | v7 | 213k is code and scripts only (nothing run); the tablet run was a fresh agent, 117k, then 236k with the fix round |
| rules | 1 | opus | logic/storage | 2 / 1 / 0 / 0 | 45 | 41 | | 0.91 | v8 | comment hook; ran alongside part 2 |
| rules | 2 | opus | logic/storage | 3 / 1 / 3 / 1 | 80 | 94 | | 1.17 | v8 | lock, begin_check, full-row guard; a fourth source file (device-run.sh) for the 300-line cap |
| rules | 3 | opus | UI | 4 / 1 / 3 / 0 | 83 | 96 | 121 | 1.15 | v8 | content-desc needed MainActivity too (4 files); mid-issue change Q28 inside the 96k; full script run was a sonnet agent, 38k |
| #19 | 1 | opus | UI | 3 / 0 / 1 / 1 | 89 | 98 | | 1.10 | v9 | keyboard insets |
| #19 | 2 | opus | logic/storage | 5 / 2 / 1 / 0 | 85 | 70 | | 0.82 | v9 | schema 10 |
| #19 | 3 | opus | logic/storage | 6 / 1 / 1 / 0 | 100 | 135 | | 1.35 | v9 | Text state, helpers |
| #19 | 4 | opus | UI | 4 / 1 / 0 / 0 | 76 | 52 | | 0.68 | v9 | font, measuring, drawing |
| #19 | 5 | opus | logic/storage | 5 / 2 / 0 / 0 | 87 | 91 | | 1.05 | v9 | typing logic |
| #19 | 6 | opus | gestures | 3 / 0 / 2 / 1 | 113 | 163 | | 1.44 | v9 | field, tap to place |
| #19 | 7 | opus | UI | 4 / 1 / 1 / 0 | 91 | 102 | | 1.12 | v9 | keyboard lift |
| #19 | 8 | opus | gestures | 3 / 1 / 1 / 0 | 93 | 93 | | 1.00 | v9 | viewer finger taps |
| #19 | 9 | opus | gestures | 2 / 0 / 2 / 1 | 114 | 128 | | 1.12 | v9 | finger in field, Back, rotation; + no handles (Q4) |
| #19 | 10 | opus | gestures | 3 / 2 / 0 / 0 | 73 | 83 | | 1.14 | v9 | move, width, double-tap logic |
| #19 | 12 | opus | logic/storage | 6 / 2 / 0 / 0 | 75 | 83 | | 1.11 | v9 | style, palette, Setting logic |
| #19 | 11 | opus | gestures | 4 / 0 / 2 / 0 | 108 | 130 | | 1.20 | v9 | pen layer drag, frame, handles, double-tap |
| #19 | 13 | opus | UI | 3 / 0 / 3 / 0 | 105 | 134 | | 1.28 | v9 | toolbar slot |
| #19 | 14 | opus | UI | 4 / 0 / 1 / 1 | 103 | 102 | 185 | 0.99 | v9 | Aa vertical slider |
| #40 | 1 | opus | gestures | 3 / 2 / 2 / 0 | 98 | 99 | 104 | 1.01 | v10 | finger taps on Text boxes; Final from the hand-back before the test-only fix round |
| #41 | 1 | sonnet | logic/storage | 4 / 0 / 2 / 1 | 85 | 75 | 86 | 0.88 | v10 | check-script helpers (ui cache, enabled_of, shot_still, test counts); Final from the first hand-back |
| #37 | 1 | opus | UI | 5 / 4 / 1 / 0 | 102 | 84 | | 0.82 | v10 | target All, control, badge; drivers as built (5 source files, 4 test files) |
| #37 | 2 | opus | logic/storage | 6 / 2 / 1 / 0 | 90 | 139 | | 1.54 | v10 | one-step erase on All: UndoStack groups, TargetErasing; drivers as built (+ SideButtonEraseDeviceTest args); script reinstalls the app per device-test run (306 s) |
| #37 | 3 | opus | gestures | 5 / 1 / 1 / 0 | 108 | 139 | 141 (answer on the ring reading) | 1.29 | v10 | side button and size circle on All in EditPenLayer; drivers as planned + SideButtonEraseDeviceTest hover args; script rerun after a clean-up gap |
| #37 | 4 | opus | logic/storage | 9 / 3 / 0 / 0 | 102 | 154 | | 1.51 | v10 | Lasso on All selection model: AllTarget, TextLassoSelection, fit rule, reselect; earlier items quoted |
| #37 | 5 | opus | gestures | 8 / 2 / 0 / 0 | 87 | 112 | 126 (open-group answer) | 1.29 | v10 | group move of a misfit/mixed selection, one undo step with Covers; drivers as built (then-callback through EditPress, SymbolEditing, EditModeState, AllTarget) |
| #37 | 6 | opus | UI | 4 / 1 / 3 / 0 | 105 | 151 | | 1.44 | v10 | union frame, Text measuring hook, Lasso slot; scripts cover parts 4–6 |
| #37 | 7 | opus | gestures | 6 / 2 / 2 / 0 | 112 | 201 | 125 (fresh fix-round implementer) | 1.79 | v10 | pure-Edit layer on All, drag-loops rule in EditPress; + group-frame gap rule (GroupFrame, MisfitPen) from part 6's open question |
| #42 | 1 | sonnet | logic/storage | 8 / 0 / 4 / 0 | 120 | 138 | 153 | 1.15 | v10 | install skip, seed_text_box, delete_symbols, side-button runs, enabled_of swatch, speed comparison; Final includes a stop and resume after auto mode denied a script (idea 297) |
| #38 | 1 | opus | logic/storage | 6 / 2 / 0 / 0 | 104 | 121 | | 1.16 | v10 | one clipboard (Clipboard.kt), Symbol/Cover paste with copied colour |
| #38 | 2 | opus | logic/storage | 4 / 2 / 4 / 0 | 117 | 152 | 73 (fresh fix-round implementer) | 1.30 | v10 | Cover resampling on paste, Copy rule, tablet scripts covering parts 1–2; +30% scripts, +10k part 1's For later parts |
| #20 | 1 | sonnet | logic/storage | 6 / 2 / 0 / 0 | 111 | 54 | | 0.49 | v11 | LinkUrl, TextLinks save/remove, Setting, underline |
| #20 | 2 | sonnet | UI | 5 / 1 / 1 / 0 | 116 | 97 | | 0.83 | v11 | Link button, LinkPanel; +10k part 1's For later parts |
| #20 | 3 | sonnet | gestures | 4 / 3 / 0 / 0 | 105 | 64 | | 0.61 | v11 | linkAt, finger-tap routing, prompt state; parts 1–2 items quoted |
| #20 | 4 | sonnet | gestures | 6 / 2 / 1 / 0 | 105 | 92 | | 0.88 | v11 | Open-site bar, panel + Link tap, stale-Link dismiss; items quoted |
| #20 | 5 | sonnet | gestures | 3 / 1 / 2 / 2 | 110 | 112 | 129 (same implementer) | 1.02 | v11 | pan + rotation dismiss, Back in the Link field, browser and tool scripts; unknowns: pan path, dumpsys browser |
| #21 | 1 | sonnet | refactor | 2 / 0 / 0 / 0 | 50 | 29 | | 0.58 | v11 | finger taps out of the ViewModel |
| #21 | 2 | sonnet | logic/storage | 4 / 1 / 1 / 0 | 87 | 42 | 59 (install after the storage review) | 0.48 | v11 | Sheet.hiddenLayers, DB v11 |
| #21 | 3 | sonnet | logic/storage | 7 / 2 / 1 / 0 | 104 | 138 | 145 (VM block moved out) | 1.33 | v11 | layer state model, target rule, Link filter |
| #21 | 4 | sonnet | UI | 8 / 0 / 2 / 0 | 109 | 142 | | 1.30 | v11 | drawing: Ink/Edit/Text alpha, out of view, Link bar close |
| #21 | 5 | sonnet | gestures | 7 / 1 / 1 / 1 | 118 | 70 | | 0.59 | v11 | side button while hovering; unknown: injected hover with the button |
| #21 | 6 | sonnet | UI | 4 / 2 / 2 / 0 | 115 | 121 | 130 (Target-tap close) | 1.05 | v11 | Layers panel, dot, see-through message |
| #21 | 7 | sonnet | UI | 6 / 2 / 2 / 0 | 113 | 171 | | 1.51 | v11 | every toolbar panel above its button; includes a mid-issue change (bar-width clamp), a pause and 5 failing portrait runs (a Link tap adb couldn't land) |
| #53 | 1 | opus | UI | 8 / 0 / 0 / 0 | 101 | 38 | | 0.38 | v11 | dev package `com.violinsheet.debug`, version 1.0.0, helper package names; no tablet |
| #53 | 2 | opus | UI | 5 / 0 / 0 / 2 | 114 | 49 | 65 (same implementer) | 0.43 | v11 | R8, rotated signing scripts; unknowns: R8 rules, apksigner rotation from Git Bash; +10k part 1 |
| #56 | 1 | sonnet | UI | 5 / 1 / 2 / 0 | 118 | 115 | 131 (same implementer) | 0.97 | v11 | portrait Symbol row, frozen panel anchor, target badge |
| helpers2 | 1 | sonnet | logic/storage | 4 / 0 / 2 / 1 | 87 | 77 | 85 (same implementer) | 0.89 | v11 | slot_swipe, pick_symbol_group, wait_for_desc, empty Settings baseline, screen sleep/wake |
