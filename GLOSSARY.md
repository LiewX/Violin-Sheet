# ViolinSheet

A violin player's sheet music reader for a pen tablet, used at the orchestra stand to read, mark up and turn pages of their own parts.

## Language

### Sheets

**Sheet**:
One imported PDF of the player's own part for a piece.
_Avoid_: Part, score, file, document

**Page**:
One page of a Sheet.

**Spread**:
Two Pages shown side by side, in landscape.

**Surround**:
The neutral dark grey area around and between the Pages on screen.

**Printed marking**:
Anything already on the imported Sheet: notes, ties, bowings, fingerings, dynamics.
_Avoid_: Default annotation, original annotation

### Annotations

**Annotation**:
Anything the player adds on top of a Sheet: Ink, a Symbol, a Cover or a Text box.

**Ink**:
A freehand pen or highlighter stroke on one Page, kept as drawn (trimmed to its Page).
_Avoid_: Raw annotation, handwriting

**Symbol**:
A printed-look notation mark placed from the palette, such as a fingering, articulation, bowing or tie/slur.
_Avoid_: Converted annotation

**Cover**:
A paper-coloured patch that hides a Printed marking without altering the Sheet. An **automatic Cover** (Post-V1.0) is one the Eraser makes over a rubbed Printed marking: free-form, with the staff lines redrawn through it. Whether Gesture Covers make automatic Covers is decided with their gesture.
_Avoid_: Erase, white-out, mask

**Text box**:
Printed-look typed text placed on a Page.
_Avoid_: Note, comment

**Link**:
A Text box that opens a web URL.

**Symbol scale**:
The size at which Symbols are drawn on a Sheet so they match its printed notation.

### App

**Setting**:
An app-wide default that a new Sheet starts from, declared by the feature it belongs to.
_Avoid_: Preference, config, option

**Palette**:
A tool's app-wide list of colours shown in the toolbar (the Symbol tool's in its panel; the Text tool and the Lasso use the Symbol palette): its factory colours plus colours added with + Add colour. Colours are added and edited (Cancel/Save) from the Sheet or the Settings page; deleted and reordered on the Settings page.
_Avoid_: Presets (for colours), swatches (for the list)

**Size preset**:
One of a tool's three app-wide sizes in the toolbar, editable from the Sheet (tap the selected preset) and the Settings page. Every size drawn with is a preset.

### Modes

**Ink mode**:
The mode the Pen and Highlighter set, for drawing Ink.

**Edit mode**:
The mode the Symbol and Cover tools set, for placing and changing Symbols and Covers.
_Avoid_: Conversion mode, annotation mode

**Text mode**:
The mode the Text tool sets, for placing and changing Text boxes and Links.

**Target**:
What the Eraser and the Lasso act on: Ink, Symbols or All. For the Lasso only, Symbols includes Covers, and All also Text boxes. They share one target and belong to no mode.
_Avoid_: Scope, filter

**Layer**:
One of the three groups Annotations are stacked and hidden in: Ink, Edit (Symbols and Covers) or Text. Each can be hidden without deleting anything.
