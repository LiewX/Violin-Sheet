# feature/viewer — UI/UX

- **Input split:** the pen draws and edits; fingers only navigate (turn pages, zoom, open Links), except that a finger tap clears the selection, inside the Text box being typed in it places the cursor, and with the Text tool it places, selects or opens a Text box as a pen tap does (a tap on a Link opens the Link instead). Rely on the platform's palm rejection for pen input; finger navigation adds the palm rules in `docs/SPECS.md` (pen-near window, tap and flick timing, pinch threshold). Verify that finger touches during pen input do not create strokes.
- **Page transitions:** pre-render at least the next Page so page turns are instant and silent. Automatic page flipping (Feature 3) needs zero blank-flash latency.
- **Surround:** neutral dark grey (not pure black) around the Sheet to reduce eye strain. Never invert the Sheet itself.
