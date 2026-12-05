# Research: Erasing Printed markings

**Status:** research only, for a Post-V1.0 feature. Written 2026-12-05, revised the same day after a review and a second round of prototype measurements. At the time of writing nothing here had been decided by the user; the user's later decisions are in the note below and in `docs/SPECS.md` → Post-V1.0 → Covering Printed markings with the Eraser (#45). Every other choice below is provisional until a grilling (see [Decisions taken in this session without the user](#10-decisions-taken-in-this-session-without-the-user)). This research changed no app code, spec or ADR.

**User decision after the research (2026-12-05):** sharps, flats, naturals and doubles are to be **erasable**, both beside notes and in key signatures. An accidental goes when the rub is aimed at it (covers most of it) and stays protected from rubs aimed at nearby markings. This replaces their place in the protected list below (section 3.2, decision 3 in section 10); the aimed-rub rule is untested and is measured in issue #43. Work is tracked in issues #43–#52.

**The feature** (`docs/SPECS.md`, Post-V1.0): "the Eraser on target Symbols also removes Printed markings it touches, by covering them automatically. Related to Gesture Covers."

**Tags:** *measured* means the Python prototype measured it on a laptop. *Estimate* or *inference* means nobody measured it (my reasoning or a source's). A link means a cited source says it.

## 1. Summary

- **Recommended approach: a classic, stroke-guided pipeline, with no learned model at first.** Once per Page, in the background, the app binarizes the scan, tracks the staff lines (following curves), splits the ink into connected pieces and marks the *protected* music: noteheads, stems, beams, ledger lines, barlines, clefs, accidentals, key and time signatures, rests and dots. When the user rubs with the Eraser, the stroke only *selects* from these cached pieces. Whole small pieces go, long pieces go if the stroke covers enough of them, and anything protected stays. The result is painted out with the paper colour, the staff lines are redrawn through it, and everything is stored as a Cover.
- **Why this one:** the stroke already says *where*, so the app never has to recognise *what* a marking is, only whether it is protected music. That is the easy part of music recognition. The pipeline is deterministic and fast (*measured* 5–8 ms per erase on a laptop, *estimate* 10–40 ms on the tablet), and it needs no training data. Learned detectors collapse on real scans unless a lot of work goes in ([Tuggener et al. 2024](https://transactions.ismir.net/articles/10.5334/tismir.157): 87.6 % → 36.0 % AP from synthetic to real pages). Promptable segmentation (SAM) has no evidence on notation and a consistency problem.
- **How well it works.** The prototype was *measured* on DeepScoresV2 (5 engraving fonts, about 3,200 rubs per condition).
  - Fingerings, articulations, bowings, ornaments and printed text are removed well. Hairpins are removed fairly: high recall, but only 60 % complete.
  - **Damage to music** counts noteheads, stems, beams, ledger lines and clefs ("note damage"), and since round 2 also accidentals, key and time signatures, rests, augmentation dots, clef dots and barlines ("other-symbol damage"). Each was hit by 0.7 % of rubs over markings on clean pages.
  - Results are highly consistent. The same stroke gives a bit-identical result, and jittered rubs agree on the outcome 99–100 % of the time.
- **Weak spots, said plainly:**
  - Only 64 % of rubs remove a marking completely on clean pages, about 50 % on a simulated scan.
  - Ties and slurs that run into noteheads are complete only 40–48 % of the time, and **2.7 % of tie rubs still damage a half notehead** (4.7 % on a curved page).
  - Bold dynamics in heavy fonts and markings fused with a protected symbol (a fingering printed onto a rest) are held back whole.
  - Pencil touching print is mostly not removed.
  - The tail of a time signature is still nicked in most rubs aimed at it.
  - **A second rub almost never helps** (≤ 0.4 % of leftovers). What stays is removed with a manual Cover, which already exists.
- **Curved staff lines barely matter; scan resolution does** (*measured*).
  - Up to a bow of 8 staff spaces across the page, a 3° skew or a 4-staff-space spine curl, recall moves by at most 0.03. At an 8 sp bow the worst page now tracks 97 % of its staff pixels, as on straight pages (the other warps were not re-run with the new seed rules; they were about 92 % in round 1).
  - At an 8-staff-space bow, note damage rises from 0.7 % to 1.2 %, almost all of it hollow noteheads hit by ties.
  - The work image should be the scan's **native resolution, at least about 16.5 px per staff space**. Going down to 13 px costs 6 points of complete erases, and upsampling gains nothing.
- **Representation (provisional):** the result is a Cover with a free-form outline that also carries the redrawn staff-line pieces. It sits on the Edit layer, and one gesture is one undo step. The PDF is never changed, and hiding the Edit layer brings the print back. The per-Page masks do mean the app now *finds* notes and barlines, which ADR 0001 says it doesn't know; question 19 proposes a wording.
- **Plan:**
  - stage 1: the classic pipeline, about 5–7 weeks (*estimate*);
  - stage 2: a graph cut for markings that touch notes, 1–2 more weeks (*estimate*), only if the user's Sheets need it;
  - a learned model only if real Sheets show failures the rules can't fix.

  The first step is a check on the user's own scans and a benchmark on the tablet.

### How to read the numbers

- **sp (staff space):** the distance between two staff lines. All sizes and thresholds are in sp, so they hold at any resolution. **t** is the staff-line thickness.
- **Recall:** the share of a marking's ink that the rub removed. **Complete:** the rub removed at least 95 % of it.
- **IoU:** how much two erase results overlap (1 = identical). Five rubs of the same marking are compared pairwise. **p10** is the worst 10 % of cases, **p95** the 95th percentile.
- **AP@0.25:** a detector's average precision when a box counts as found if it overlaps the true box by at least 25 %.
- **Opening:** shrinks a shape and grows it back, so only parts thicker than the tool survive (used to find solid noteheads and beams). **Skeleton:** the one-pixel-wide centre line of a shape.

## 2. The problem in app terms

The user picks the Eraser with target Symbols and rubs over a Printed marking: a fingering, a bowing, a dynamic, a slur, a pencil note scanned into the PDF. Today that erases only Symbols. With this feature it also places a Cover that hides the Printed marking the stroke touched.

In the glossary, notes are Printed markings too. Here, "the marking to erase" means the non-note ones; notes and other music symbols are Printed markings that are protected.

An erase **must take**:
- the whole marking the user meant, even the parts the pen did not pass over (a "3" rubbed in the middle should vanish as a whole);
- its blurred or anti-aliased edge, so no grey ghost outline is left.

An erase **must spare**:
- staff lines (a marking on the staff crosses them, and the gap must be redrawn);
- notes and music symbols: noteheads, stems, beams, ledger lines, barlines, clefs and clef dots, accidentals, key and time signatures, rests, augmentation and repeat dots;
- other markings next to the one meant (a neighbouring fingering, a slur passing nearby);
- Symbols the user placed: today a rub with target Symbols removes them. Section 6.3 and question 4 cover what happens when such a rub also passes over print.

The asymmetry decides the design: **leaving a fragment costs a manual Cover, while damaging a note changes the music.** So every rule below leans towards holding back, and Undo must make any wrong erase a one-tap fix.

Terms: the result is a **Cover** (the glossary's "paper-coloured patch that hides a Printed marking without altering the Sheet"), not an altered Page. ADR 0001 says "'Removing' a Printed marking means placing a Cover over it. The original pixels stay in the PDF." The **Eraser** never removes Covers (`SPECS.md`, Eraser, Lasso and their target), so an automatic Cover goes with Undo or with the Lasso and Delete. The glossary avoids the word "Erase" for Covers, so the feature's name may need to change (question 18).

## 3. Symbol detection (the core)

Detection here means: given an eraser stroke, find exactly the printed pixels that belong to the marking under it, and make sure none of them belong to music or a staff line.

### 3.1 Options compared

The options are ranked on the user's two practicality criteria:
- **consistency:** the same result for the same stroke and scan, across scan qualities and engraving styles, and how often and how visibly it fails;
- **time:** ms per erase on the tablet, background work per Page, memory, and the effort to build and maintain it.

| Option | What it handles | Consistency | Latency per erase / background per Page | Effort | Licence | Verdict |
|---|---|---|---|---|---|---|
| **A. Pixels under the stroke only** | Anything, but only where the pen passed | Fully deterministic and independent of scan or engraving. Fails visibly (fragments, cuts through the notes and lines it crosses) but never surprisingly | < 5 ms / none (*estimate*) | 1–2 days (*estimate*) | — | A fallback inside the recommended pipeline, not a solution on its own |
| **B. Classic stroke-guided: connected components + protection rules** (recommended, stage 1) | Isolated markings: fingerings, dots, accents, tenuto, bowings, ornaments, small dynamics, hairpins, text, light pencil away from print | Bit-identical for the same stroke and scan (*measured*). Jittered rubs: IoU 0.96–0.97 mean, outcome agreement 99–100 % (*measured*). 4 of 5 engraving fonts alike, the heavy jazz font worse (*measured*). Fails mostly by holding back; damage 0.7 % of rubs for notes, 0.7 % for other symbols (*measured*) | 5–8 ms on a laptop (*measured*), 10–40 ms on the tablet (*estimate*) / 1–3 s per Page (*estimate*); peak 100–150 MB, kept 15–31 MB per Page (*estimate* from measured array sizes) | ~5–7 weeks to build and tune (*estimate*; section 8). Maintenance medium: each failure tempts a new rule | Own code, pure Kotlin in `commonMain` | **Recommended** |
| **B + graph cut** ([Boykov & Jolly 2001](https://doi.org/10.1109/ICCV.2001.937505)) for touching markings (stage 2) | Also markings touching a stem or notehead: it cuts at the thinnest neck, with the stroke as foreground seed and protected parts as background seed | Deterministic for one stroke, but the seeds move with the stroke, so two similar rubs can cut differently (*inference*). Not tried in the prototype | +20–80 ms, only when needed (*estimate*) / nothing extra | +1–2 weeks to build, ~1 week to tune; own max-flow code, as there is no KMP library (*estimate*) | Own code | Stage 2, only if the user's Sheets show many touching ties, slurs or fingerings |
| Flood fill / random walker / GrabCut | Like B or graph cut | Random walker is smoother but costly; GrabCut's colour model gives no signal on black-on-black ink | 50–200 ms for random walker (*estimate*) | Highest (a sparse solver in common code) | — | Not worth it ([Grady 2006](https://doi.org/10.1109/TPAMI.2006.233); [Rother et al. 2004](https://www.microsoft.com/en-us/research/publication/grabcut-interactive-foreground-extraction-using-iterated-graph-cuts/)) |
| **Learned detector or segmenter** (Faster R-CNN, S2A-Net, Mask R-CNN, U-Net, a small fine-tuned detector) | In principle everything, including touching symbols, dark pencil on print and degraded photos | Repeatable on one runtime; GPU/NPU delegates may differ across devices (*inference*). **The main risk is the gap between synthetic training pages and real scans:** S2A-Net reaches 87.6 % AP@0.25 on synthetic pages and 36.0 % on real ones. Scan augmentation brings it to 56.5 %, and augmentation plus a fine-tuning step ("Finalise") to 73.7 % (the abstract says 73.3 %) ([TISMIR 2024](https://transactions.ismir.net/articles/10.5334/tismir.157)). Rare classes and thin objects (stems, slurs) fail ([DeepScoresV2 poster](https://ailb-web.ing.unimore.it/icpr/media/posters/11989.pdf); [Shatri & Fazekas 2024](https://arxiv.org/abs/2408.15002)). Misses are silent | ~10–50 ms on a crop (*estimate*) / ~1 s per Page (*estimate*) | 2–4 weeks, plus labelling (no public data exists for real violin parts or scanned pencil), plus a model pipeline per platform to maintain (*estimate*) | DeepScoresV2 data CC BY 4.0; Ultralytics YOLO **AGPL-3.0**; YOLOX, NanoDet Apache-2.0 (*inference*, not checked per checkpoint) | Only if real Sheets show failures that stages 1–2 can't fix. Even then the mask comes from local thresholding inside the box, never from the network alone |
| **Promptable segmentation (SAM family: MobileSAM, EfficientSAM, EdgeSAM)**, with stroke points as prompts | Unknown: **no published evaluation on music notation** | Its multi-mask output can flip with small stroke changes. On thin line art, a click on a digit touching a staff line likely returns the line or the whole staff (*inference*). [HQ-SAM](https://arxiv.org/abs/2306.01567) reports that SAM is weak on intricate thin structures. Failures would be very visible | A decoder of a few ms after a per-Page encoder; EdgeSAM runs at 38.7 FPS on an iPhone 14 ([repo](https://github.com/chongzhou96/EdgeSAM)); no Snapdragon figure found | 1–2 weeks to prototype (*estimate*) | MobileSAM Apache-2.0 (*inference*), EfficientSAM Apache-2.0; **EdgeSAM NTU S-Lab 1.0** (not an OSI licence, likely non-commercial; needs a legal check) | Not recommended as the core; at most a 20-crop test before ruling it out |
| **oemer protect masks** (2 U-Nets: staff vs. symbols; noteheads, stems, clefs, accidentals) ([repo](https://github.com/BreezeWhite/oemer)) | The *protect* set only (notes, staff); no fingerings, dynamics or articulations | Deterministic on one runtime; unknown on old or yellowed scans; stems fragment | ~0 per erase (a lookup) / seconds per Page on NPU/GPU, more on CPU (*inference*) | ~1 week to convert and wire (*estimate*); checkpoint format and on-device runtime not verified | Code **MIT**; training-data licence of the checkpoints not checked | An option to replace the hand-made protection rules if they mis-protect on the user's Sheets |
| End-to-end OMR (TrOMR, SMT, homr's transformer) | Token sequences, with no pixel locations | — | — | — | homr **AGPL-3.0** | Useless here: no pixels ([SMT](https://arxiv.org/abs/2402.07596), [TrOMR](https://arxiv.org/abs/2308.09370)) |
| Audiveris (classic OMR, Java) | Glyph pixel sets, full recognition | — | — | — | **AGPL-3.0** | Ideas only; not embeddable without making the app AGPL |

Boxes alone don't do: a box around a fingering "3" often contains a staff line, a ledger line or a stem tip, so painting the box would erase those too. Any detector still needs option B's pixel step inside its box.

### 3.2 The recommended pipeline, step by step

The thresholds are in staff spaces (sp) and line thickness (t). *Measured* means the prototype tuned or confirmed the value on DeepScoresV2. *Inference* means it is reasoned only. Where the prototype's values differ from the classic report's starting values, the prototype's are used:
- stem opening 1.8 sp instead of 2 sp;
- notehead opening radius 0.33 sp instead of 0.4 sp, with a minimum area of 0.4 sp² instead of 0.6 sp²;
- ledger lines 1.2–3 sp instead of 1.5–2.5 sp;
- "big and not thin" judged by stroke width > 0.3 sp instead of density < 0.15.

**Per Page, once, in the background.** The results are cached and recomputed when the Page image changes (e.g. after Sheet fixing).

1. **Work image** at the scan's native resolution: the embedded image of the PDF, or a render at the same scale. Never upsample (*measured*, section 4.3: upsampling gains nothing and costs time). Cap at 20 px/sp to bound memory and time (*recommendation*).
2. **Scale:** vertical run-length histograms give the line thickness t (the most common black run) and the staff space (the most common black + white pair) ([Audiveris SCALE](https://audiveris.github.io/audiveris/_pages/explanation/steps/scale); [Gamera rl_simple](https://gamera.informatik.hsnr.de/addons/musicstaves/doc/gamera.toolkits.musicstaves.musicstaves_rl_simple.MusicStaves_rl_simple.html)).
3. **Binarize per Page, not per crop,** with Wolf–Jolion, window 2.5 sp, k = 0.5 (*measured*) ([Wolf & Jolion 2004](https://link.springer.com/doi/10.1007/s10044-003-0197-7)), computed in strips to bound memory.
   - Per crop, the same pixel could binarize differently depending on where the stroke lies.
   - Otsu fails on uneven light, and Niblack turns paper noise into ink ([scikit-image](https://scikit-image.org/docs/stable/auto_examples/segmentation/plot_niblack_sauvola.html)). Sauvola is a close second.
4. **Track the staff lines**, following curves (section 4), and build the **staff mask:** on each tracked line, the vertical black runs no longer than 2t + 1 (after LineTrack Height, [Capela et al. 2008](https://www.scitepress.org/Papers/2008/19378/)). Longer runs are kept, which is how stems and noteheads crossing a line survive.
5. **No-staff image** = binary minus staff mask. Take its **connected components** (8-connected) with their sizes.
6. **Protected mask** (never painted). All rules are *measured* on DeepScoresV2; the second group was added in round 2.

   | Protected object | Test |
   |---|---|
   | Notehead | Fill holes of notehead size (0.3–1.4 sp wide, 0.15–1.0 sp tall, ≥ 0.05 sp²) found in the full binary and, since round 2, also in the image with the staff lines removed, where the hole sizes are 0.3–1.4 sp wide, 0.3–1.0 sp tall and ≥ 0.1 sp² (this catches half notes whose hole a line cuts). Then open with a disc of radius 0.33 sp and keep survivors ≥ 0.4 sp² and ≥ 0.8 sp wide |
   | Stem, barline | Vertical opening of 1.8 sp. Barlines also: vertical strokes ≥ 3.6 sp running from the top to the bottom line (± 0.3 sp) with no notehead at either end |
   | Beam | Rectangle opening of 1 × 0.35 sp, or vertical runs of 0.3–1.2 sp kept over ≥ 1 sp horizontally (this catches slanted beams); only in components that also hold a stem |
   | Ledger line | A thin horizontal piece 1.2–3 sp long on the staff grid, 1–6 sp outside the staff (it should test the whole component's width; see failures) |
   | Clef, other tall dense shapes | Height > 3.5 sp with density ≥ 0.15, or ≥ 2.6 × 1.8 sp with density ≥ 0.2 |
   | Staff symbol: accidentals, key signatures, rests, time-signature digits, clefs, and compact symbols touching them | A component ≤ 1.8 sp wide and 1.5–4.6 sp tall, centred between 0.5 sp above the top line and 0.5 sp below the bottom line, or with ≥ 50 % of its pixels inside the staff |
   | Accidental off the staff | The same size, ≥ 1.8 sp tall, with a vertical stroke ≥ 1.8 sp and a notehead 0–2 sp to its right (centres within 1.5 sp vertically) |
   | Whole and half rests | Density ≥ 0.7, 0.8–1.8 sp wide, 0.3–0.8 sp tall, within 1.5 sp of the staff |
   | Dots: augmentation, repeat, F-clef | A round blob of 0.3–0.75 sp with density ≥ 0.6, protected if it starts 0–1.6 sp right of a notehead (within 0.75 sp of the head centre vertically), rest or protected dot, or lies in the staff within 1.2 sp of a barline or clef. **Never** protected in the staccato position: 0.5–2 sp above or below a notehead and within 0.6 sp of its centre horizontally |
   | Pieces cut off by staff removal | Unprotected pieces ≤ 1.5 sp within t + 3 px vertically and 0.25 sp horizontally of a protected symbol (2 rounds) |

7. **Light ink (pencil):** pixels darker than 0.8 × the local paper level (max filter of 1.5 sp, then a blur), at least 2 px from print (*measured*). Grey level is a hint that loosens the rules for clearly light marks, not a classifier. It fails for dark pencil and for binarized or photocopied scans (*inference*; no source measures graphite against print).
8. **Halo width** (blur and anti-aliasing), estimated from mid-grey pixels at ink edges.

**Per erase**, on the stroke, with an eraser radius of 0.3 sp (*measured*):

1. Crop the stroke's box plus 3 sp, and find the components the stroke touches.
2. **A component holding protected pixels:** remove the protected pixels (+1 px).
   - Drop stem-like sub-pieces (≤ 0.3 sp wide, ≥ 0.6 sp tall).
   - Accept small sub-pieces (≤ 2 sp).
   - Accept longer thin ones if the stroke covers ≥ 30 % of their skeleton.
   - Otherwise take only the pixels under the stroke (fallback A).
3. **An unprotected component:**
   - accept it whole if it is ≤ 1.5 sp;
   - if it is > 6 sp and not thin (stroke width > 0.3 sp), use fallback A;
   - otherwise, if the stroke covers ≥ 30 % of its skeleton, take the whole component when it is thin and long (a slur, a hairpin), else the part within 1.5 sp of the stroke;
   - otherwise use fallback A.

   The 30 % rule stops one rub over the end of a long slur from taking the whole slur unexpectedly.
4. Accept the light-ink components the stroke touches.
5. **Hold back on doubt** (classic report rule 9; **not implemented or measured in the prototype**, *inference*): if a split leaves the candidate with less than half its pixels, use fallback A only.
6. **Paint out** (section 6). Grow the mask by max(0.08 sp, halo) and keep it 1 px away from other ink. Fill with a plane fitted to the paper around it, then redraw the staff lines through it by profile copy.

Effect of the protection changes (*measured*, clean pages):

| Change | Before → after |
|---|---|
| Round 1 (holes from the full binary, ledger rule, beams only with stems, head width filter): note damage on marking rubs | 2.5 % → 0.9 % |
| The same, for tie rubs | 11.8 % → 3.7 % |
| The same, for rubs aimed at half noteheads / ledger lines | 43 % → 14 % / 23 % → 8 % |
| Round 2 (other symbols, hole search with staff removed): note damage on marking rubs | 0.9 % → 0.7 % |
| The same, for tie rubs | 3.7 % → 2.7 % |
| Round 2: other-symbol damage on marking rubs | 2.6 % → 0.7 % |
| Round 2: rubs near a rest that erase part of it | 37.9 % → 2.6 % |
| Round 2: rubs near an augmentation dot that erase it | 15.6 % → 3.6 % |
| Round 2: rubs aimed at accidentals / keys / rests / augmentation dots that erase ≥ 5 px | 79–100 % → 3–8 % |

The cost of protecting more:
- Round 1's ledger rule lowered the hairpin complete rate from 0.91 to 0.60 and the slur complete rate from 0.52 to 0.40, because it keeps short hairpin pieces on staff-grid rows. Testing the whole component's width should recover most of this (*inference*, not done).
- Round 2 holds back about 1 staccato dot in 10, taken for the augmentation dot of a neighbouring note (complete 1.00 → 0.90). It also holds back fingerings printed touching a rest: the merged component is protected whole (fingering complete 0.88 → 0.75).
- Overall complete rate 0.65 → 0.64.

### 3.3 What each marking type gets

Clean engraving at 16.5 px/sp, *measured*. The numbers per class and condition are in [section 5.2](#52-per-class-under-degradation); the final-rule figures are given where round 2 changed them.

| Marking | Stage-1 result | Complete (final rules) | What happens on a miss |
|---|---|---|---|
| Fingering 0–5 | Good | 0.75 (0.88 before round 2) | Printed touching a rest: held back whole. Touching a notehead: fragment left (*inference*: poor without stage 2) |
| Staccato | Good | 0.90 | Taken for a neighbour's augmentation dot: held back |
| Other articulations (accent, tenuto, marcato) | Good | 0.87 | On a staff line: survives only where thicker than the line, and the line is redrawn |
| Bowing (up/down bow) | Good | 1.00 (only 8 instances) | — |
| Ornament (turn) | Good | 1.00 (only 8 instances) | — |
| Printed text (overlay) | Good | 0.83 | Text printed over a notehead (1.2 % note damage) |
| Hairpin | Fair: high recall (0.94), low complete | 0.60 | Short dashes left by the ledger rule |
| Dynamics ("p", "mf", "ff") | Fair | 0.74 | Bold glyphs survive the notehead test, so they are held back and nothing is erased |
| Slur | Fair to poor | 0.42 | Crossing a stem: held back. Ending on a notehead: fragment |
| Tie | **Poor, and the class that damages notes most** | 0.48, note damage 2.7 % | A hollow (half) notehead on a staff line can lose its protection and be cut with the tie |
| Pencil (overlay), away from print | Fair | 0.40 | Touching print: its dark part joins the print component, and nothing is erased |
| Dark pencil over notes or lines | Poor (*inference*) | — | Same grey as print; needs a learned model |

**Staff damage by class** (round 1, clean: ≥ 5 staff pixels lost after the redraw): 1.5 % of all marking rubs, but tie 4.1 % and pencil 6.4 % (*measured*).

**What stays protected, and what the user does about it.** Measured on the same per-Page data, a second rub over exactly the pixels the first one left completes ≤ 0.4 % of leftovers, and adds no note damage (0–0.4 % other-symbol damage; 0 % at 13 px/sp). The decisions are per component and come from a fixed precompute, so rubbing again repeats them. What is left is one of three things:
- the pixels of a component that holds protected pixels (e.g. a tie end merged with a notehead);
- a whole protected component (a bold "ff", a fingering fused with a rest);
- the 1 px ring kept clear next to other ink.

**In the planned app the recourse is a manual Cover** (V1.0, Edit mode) over the leftover, or Undo if something was damaged. An override that "erases exactly under the pen" and ignores protection would remove any leftover but can also erase notes. That is a design choice for the user (questions 2 and 3). The UI hint after a partial erase should say "cover it", not "rub again".

## 4. Staff lines

### 4.1 Detection and curved staves

Scanned Sheets rarely have straight staves. A book spine curls the lines near the gutter, a phone photo adds perspective and bowing, and a copier adds skew. The method has to follow each line as a curve, not fit one straight line per staff.

**What the prototype does (*measured* to work):**
- **Seeds:** five evenly spaced line peaks (≥ 50 % ink) in narrow 0.5 sp strips at 9 positions across the Page, with a spacing of sp ± 20 %. Since round 2, a seed may skip one missing line. A conflicting seed replaces a tracked staff only if more of its lines are found, and a staff with a line found in < 15 % of columns is dropped.
- **Tracking:** each staff is followed left and right in 0.5 sp steps, searching ± 0.25 sp around the predicted position for thin runs (≤ 2t + 1).
  - The five lines move together (median shift), and each line's offset from the staff centre adapts slowly (5 % per step).
  - The prediction uses the slope over the last 4 sp, and tracking stops after 4 sp without ≥ 3 lines.
- **Smoothing:** the offsets are smoothed with a 15 sp running median, so a tie lying along a line doesn't pull the line model onto the tie.
- **Per column,** the line centre is measured within 1 + ⌈t/3⌉ px ([Capela et al. 2008](https://www.scitepress.org/Papers/2008/19378/)). Where a symbol covers the line, the centre is interpolated. The result is a dense curve per line.

This is a simple form of line tracking. The literature's stronger option for badly curved or broken lines is **stable paths**, which finds each line as the shortest path across the Page in an ink-weighted graph ([Cardoso et al. 2009](https://repositorio.upt.pt/entities/publication/090ea399-f415-42c2-b3fb-e980faf83c3f)). The classic report, from the full paper (not the abstract), says that LineTrack Height with stable paths beat the skeleton method of [Dalitz et al. 2008](https://doi.org/10.1109/TPAMI.2008.76) and ran twice as fast ([Capela et al. 2008](https://www.scitepress.org/Papers/2008/19378/)). Stable paths are the fallback if tracking loses staves on real Sheets.

**Curvature results, round 1** (*measured*, 20 DeepScoresV2 pages with synthetic warps, about 3,200 rubs per condition):

| Condition | Recall | Complete | Note damage | Staff px tracked, mean (worst page) | Redraw join step median / p95 px |
|---|---|---|---|---|---|
| Straight, clean | 0.84 | 0.65 | 0.9 % | 99.5 % (97.0) | 0.03 / 1.27 |
| Bow 1 sp + skew 1° | 0.84 | 0.65 | 0.8 % | 99.1 % (~92) | 0.07 / 1.29 |
| Bow 2 sp + skew 1° | 0.83 | 0.62 | 1.0 % | 99.5 % | 0.07 / 1.25 |
| Bow 4 sp + skew 1.5° | 0.83 | 0.64 | 1.2 % | 99.5 % | 0.09 / 1.22 |
| **Bow 8 sp** | 0.81 | 0.62 | 1.8 % | 99.1 % (91.8) | 0.14 / 1.32 |
| Spine curl 4 sp + bow 1 | 0.82 | 0.62 | 1.1 % | 99.0 % (~92) | 0.09 / 1.22 |
| Wave 0.7 sp | 0.82 | 0.63 | 1.0 % | 99.0 % (~92) | 0.07 / 1.28 |
| Skew 3° | 0.85 | 0.65 | 1.1 % | 99.4 % | 0.08 / 1.18 |
| Bow 2 + skew 1 + simulated scan | 0.72 | 0.50 | 1.3 % | 98.6 % (90.4) | 0.17 / 0.89 |

Blank worst-page cells were not recorded. "~92" means 91.6–91.8 %, as given in the review of the prototype's tables. The warps:
- bow: a parabola across the width, with the given height at the centre;
- spine curl: a quadratic curl over the left 30 % of the width;
- wave: a sinusoid with a period of 0.6 × the width.

**Round 2: per class, straight vs. bow 8 sp** (*measured*, clean; complete / note damage):

| Class | Round 1: straight | Round 1: shift 0.5 px (control) | Round 1: bow 8 sp | Final: straight | Final: bow 8 sp |
|---|---|---|---|---|---|
| Tie | 0.49 / 3.7 % | 0.44 / 5.3 % | 0.46 / **8.8 %** | 0.48 / 2.7 % | 0.46 / **4.7 %** |
| Slur | 0.40 / 0 % | 0.27 / 0.3 % | 0.36 / 0.7 % | 0.42 / 0 % | 0.39 / 0 % |
| Articulation | 0.91 / 0 % | 0.93 / 0 % | 0.84 / 0 % | 0.88 / 0 % | 0.81 / 0 % |
| Dynamic | 0.74 / 0 % | 0.68 / 0 % | 0.67 / 0 % | 0.74 / 0 % | 0.67 / 0 % |
| Pencil | 0.37 / 1.3 % | 0.28 / 1.2 % | 0.38 / 2.0 % | 0.40 / 1.3 % | 0.42 / 2.4 % |
| All markings | 0.65 / 0.9 % | 0.61 / 1.1 % | 0.62 / 1.8 % | 0.64 / 0.7 % | 0.62 / 1.2 % |
| Other-symbol damage | 2.6 % | 3.0 % | 2.8 % | 0.7 % | 0.8 % |
| Staff tracking, mean (worst page) | 99.5 % (97.0) | 99.0 % (91.2) | 99.1 % (91.8) | 99.5 % (97.0) | 99.5 % (97.0) |

What this says:
- **Recall barely moves under curvature** (≤ 0.03 in every warp).
- **Note damage rises with curvature, through ties.** With the final rules, it goes from 0.7 % to 1.2 % at an 8 sp bow, and tie damage from 2.7 % to 4.7 %.
  - About half of round 1's rise also appears with a half-pixel shift and no curvature at all. Its cause is resampling: a hollow notehead on a staff line whose hole opens or closes with the sub-pixel position.
  - It is concentrated in about 6 of 98 tie instances, so ± 2 points is the noise level of this number (*estimate*).
- **Worst-page tracking (~92 % in round 1) was a seeding problem, not a tracking one.** A false 5-line group (3 real lines + 2 ledger lines) blocked a staff with a partly missing line. The round-2 seed rules fixed it: 97.0 % on the worst page, straight or at an 8 sp bow (the other warps were not re-run). The first threshold tried (30 %) dropped two real staves on a heavy-font page, so this threshold matters.
- **A real phone photo** with perspective and curl (Audiveris example `BachInvention5.jpg`) tracked 13 of 14 staves; the lost one was partly out of focus.

**Not tested:**
- curl so strong that a line bends more than ~0.25 sp per 0.5 sp step (the search window);
- pages where whole staves are missing on one side;
- real scans with curvature *and* ground truth (none public was found).

Under perspective, the staff space changes down the Page, so one staff space per Page is off by 10–20 % (*inference*). The rules have about 30 % margin, but a staff space per staff would be safer (*inference*).

### 4.2 Restoring lines after an erase

Restoring staff lines is the one restoration worth doing: without it, erasing anything on the staff leaves a hole.

- **Prototype method (*measured*): profile copy.** For each painted column on a tracked line, the prototype copies the line's vertical grey profile from the nearest clean columns on both sides (within 3 sp), blends them linearly and places the result at the local curve position. Thickness, blur and grey then match the scan. A synthetic band (a drawn line of fitted thickness and grey) showed stripes and steps on the phone photo, which is why the prototype switched.
- **Integration report method (*inference*):**
  - fit each line on both sides of the mask (y = a + bx, plus cx² if there is enough support), with median thickness and grey;
  - keep only lines seen on both sides with agreeing fits;
  - redraw them as vector bands, rejecting fits that break the five-line spacing by more than ~15 %.

  This is simpler to store, but the prototype's evidence favours the profile copy on photos (section 6, question 8).
- **Redraw quality (*measured*):** the join step has a median of 0.03–0.23 px and a p95 of 0.8–1.3 px. The true-position error has a p95 of 1.3–1.9 px, which includes about 1 px of centroid noise.
- **Stems and barlines** cut through (seen above and below the mask) can be bridged the same way, rotated (*inference*).
- **Noteheads, beams and flags** partly under a marking can't be rebuilt without music data, so they are kept out of the mask instead (the protection rules), accepting a small leftover. A stem ending inside the mask is left as it is.

### 4.3 Resolution, and what `StaffDetection` keeps today

Round 2 (*measured*, final rules). DeepScoresV2 is rendered at about 16.5 px/sp, so 20 and 26 px/sp could only be made by upsampling.

| Work image | Recall | Complete | Note damage | Other-symbol damage | Worst-page tracking |
|---|---|---|---|---|---|
| 13 px/sp (downsampled) | 0.77 | 0.58 | 0.8 % | 0.7 % | 96.7 % |
| **16.5 px/sp (native)** | **0.83** | **0.64** | 0.7 % | 0.7 % | 97.0 % |
| 20 px/sp (upsampled from 16.5) | 0.80 | 0.60 | 1.2 % | 0.5 % | 97.1 % |
| 26 px/sp (upsampled from 16.5) | 0.82 | 0.63 | 1.0 % | 0.6 % | 96.6 % |
| 13, then upsampled to 20 | 0.76 | 0.58 | 1.0 % | 0.9 % | 94.6 % |

The "13, then upsampled to 20" row ran before the final staff and hole changes, so its tracking (94.6 %) and note damage are not comparable with the other rows.

- **Measured:**
  - Rendering above the source resolution gains nothing.
  - A 13 px/sp source rendered at 20 stays at the 13 px/sp result.
  - 16.5 → 13 px/sp costs 6 points of complete erases (7 in round 1), mostly on dynamics, slurs and ties.
  - Round 1 found 10 px/sp no worse than 13 (0.58), but staff tracking on the worst page fell to 84 %.
- **Not measured:** whether a real 20 px/sp scan beats a 16.5 px/sp one. No ground truth above 16.5 px/sp was available.
- **Recommendation:**
  - run the work image at the scan's native resolution and never upsample;
  - expect a clear loss below ~16 px/sp;
  - use 20 px/sp as a cap for finer scans, to bound memory and time, not as a target.

  Time grows roughly with pixel count: 20 px/sp costs about 1.4× the time of 16.5 px/sp, and 25 px/sp about 2× (*measured*).

A 150–200 dpi scan inside the PDF may give only 3–4 px dots and 1 px lines. Then the work image can't be better than the scan (*inference*).

**What the app does today** (`core/pdf/.../StaffDetection.kt`, `StaffLines.kt`):
- it renders the Page at a fixed 1600 px wide (portrait) or 2200 px (landscape), about 13 px per staff space on A4;
- grey = luminance; paper level = the 90th percentile; ink = grey < 0.6 × paper (one global threshold);
- it groups five evenly spaced lines in each of 16 vertical strips;
- the result is **one number per Page, the staff space**, stored as `PageStaffSpace` (DB v8). Line positions and thickness are computed and then discarded.

**What is needed:**
- a work image at the scan's native resolution (capped at 20 px/sp);
- local (Wolf or Sauvola) binarization, computed in strips;
- run-length line and beam thickness;
- per-line curve tracking and a staff mask;
- connected components and the protection masks.

All of this is cached per Page in memory. Nothing new is stored in the database except the resulting Covers. Reusable: the grey conversion, the paper-level estimate, the five-line grouping as seeds, and the stored staff space.

## 5. Prototype results

The prototype is written in Python (numpy, OpenCV, scikit-image) and implements the pipeline of section 3.2 except the "hold back on doubt" step. It ran on a laptop (Intel Core 7 240H, single thread). **Everything for the tablet is an estimate;** no tablet runs were made.

**Data:**
- **20 pages of the DeepScoresV2 dense test split** ([Zenodo 4012193](https://zenodo.org/records/4012193), CC BY 4.0), synthetic engraving with per-pixel ground truth. The pages came from the Hugging Face mirror `e7mac/omr-deepscores-v2-dense`, because Zenodo was slow; that the mirror matches Zenodo was not checked. There are 4 pages per engraving font: beethoven, emmentaler, gonville, gutenberg1939, lilyjazz. Barlines carry segmentation values missing from the class list, so round 1 did not score them and round 2 did.
- **Synthetic overlays:** printed text in a serif italic, and grey "pencil" (Hershey script digits, circles and arcs at 35–65 % darkness).
- **Six real Audiveris example pages**, for a visual check only ([GitHub `data/examples`](https://github.com/Audiveris/audiveris/tree/master/data/examples)). The repository is AGPL and the scan provenance is not stated, so no images from them are reproduced here.

**Method:** about 650 marking instances per condition, each rubbed 5 times with jittered zig-zag strokes (step 0.4 sp, jitter σ 0.1 sp), in 15 conditions. Rubs aimed directly at notes and symbols were added as probes.

### 5.1 Per degradation (round 1)

| Condition | Recall | Complete | Note damage | Staff damage | Rub IoU mean / p10 | Outcome agree | Probes on notes: damage |
|---|---|---|---|---|---|---|---|
| Clean (16.5 px/sp) | 0.84 | 0.65 | 0.9 % | 1.5 % | 0.97 / 0.90 | 1.00 | 1.9 % of 160 |
| 13 px/sp | 0.77 | 0.58 | 1.6 % | 0.5 % | 0.96 / 0.88 | 1.00 | 0.6 % |
| 10 px/sp | 0.76 | 0.58 | 0.7 % | 0.4 % | 0.96 / 0.86 | 1.00 | 0.6 % |
| Blur σ 1.2 | 0.73 | 0.51 | 1.6 % | 1.2 % | 0.96 / 0.86 | 1.00 | 1.2 % |
| JPEG quality 25 | 0.83 | 0.64 | 0.9 % | 1.2 % | 0.97 / 0.89 | 1.00 | 1.9 % |
| Noise σ 15 + uneven paper | 0.84 | 0.63 | 0.8 % | 2.0 % | 0.95 / 0.84 | 0.99 | 1.2 % |
| Simulated scan (13 px/sp + paper + blur 0.7 + noise 8 + JPEG 50) | 0.73 | 0.52 | 1.7 % | 0.6 % | 0.96 / 0.84 | 0.99 | 3.1 % |

The warped conditions are in section 4.1. With the final rules, the simulated scan at 13 px/sp gives a complete rate of 0.50 and note damage of 1.3 %.

### 5.2 Per class under degradation

Round-1 rules; each cell is recall / complete / note damage. For the final-rule changes see sections 3.2 and 3.3.

| Class | n | Clean | 13 px/sp | Simulated scan | Bow 8 sp | Bow 2 + scan |
|---|---|---|---|---|---|---|
| Fingering | 32 | 0.91 / 0.88 / 0 % | 0.85 / 0.78 / 0 % | 0.82 / 0.78 / 0 % | 0.90 / 0.84 / 0 % | 0.79 / 0.75 / 0 % |
| Articulation | 68 | 0.98 / 0.91 / 0 % | 0.98 / 0.91 / 0.3 % | 0.98 / 0.91 / 0 % | 0.96 / 0.84 / 0 % | 0.98 / 0.93 / 0 % |
| Bowing | 8 | 1.00 / 1.00 / 0 % | 1.00 / 1.00 / 0 % | 0.86 / 0.75 / 0 % | 1.00 / 1.00 / 0 % | 0.88 / 0.88 / 0 % |
| Dynamic letters | 137 | 0.82 / 0.74 / 0 % | 0.66 / 0.54 / 0.1 % | 0.62 / 0.44 / 0.3 % | 0.77 / 0.67 / 0 % | 0.63 / 0.44 / 0.3 % |
| Hairpin | 75 | 0.94 / 0.60 / 0 % | 0.95 / 0.71 / 0 % | 0.95 / 0.71 / 0 % | 0.91 / 0.57 / 0 % | 0.89 / 0.55 / 0 % |
| Slur | 62 | 0.77 / 0.40 / 0 % | 0.70 / 0.27 / 1.9 % | 0.61 / 0.23 / 0.6 % | 0.75 / 0.36 / 0.7 % | 0.61 / 0.24 / 0.6 % |
| Tie | 98 | 0.80 / 0.49 / 3.7 % | 0.74 / 0.44 / 7.6 % | 0.62 / 0.33 / 8.6 % | 0.77 / 0.46 / 8.8 % | 0.58 / 0.28 / 5.7 % |
| Ornament | 8 | 1.00 / 1.00 / 0 % | 1.00 / 1.00 / 0 % | 1.00 / 1.00 / 0 % | 1.00 / 1.00 / 0 % | 1.00 / 1.00 / 0 % |
| Text (overlay) | 80 | 0.92 / 0.83 / 1.2 % | 0.91 / 0.82 / 1.2 % | 0.90 / 0.80 / 1.2 % | 0.92 / 0.83 / 1.2 % | 0.90 / 0.79 / 1.2 % |
| Pencil (overlay) | 72–99 | 0.63 / 0.37 / 1.3 % | 0.46 / 0.25 / 0 % | 0.52 / 0.25 / 1.4 % | 0.60 / 0.38 / 2.0 % | 0.52 / 0.22 / 1.2 % |

**Said plainly:**
- On clean pages, only about two in three rubs remove a marking completely, and about one in two on a simulated scan.
- In round 1, ties got worse with every degradation and damaged a note in 6–9 % of rubs on degraded pages. Round 2 lowered this (bow 8: 8.8 → 4.7 %), but ties remain the class that damages notes.
- These are the numbers that decide whether stage 2 is needed.

### 5.3 Engraving style and rubs aimed at music

| Font (clean, printed classes, round 1) | n | Recall | Complete | Note damage |
|---|---|---|---|---|
| beethoven | 66 | 0.90 | 0.67 | 0 % |
| emmentaler | 142 | 0.86 | 0.68 | 0.7 % |
| gonville | 79 | 0.93 | 0.80 | 0 % |
| gutenberg1939 | 102 | 0.90 | 0.73 | 0 % |
| lilyjazz (heavy, hand-drawn look) | 99 | 0.75 | 0.49 | 2.6 % |

Four of the five fonts behave alike. The heavy jazz font's bold dynamics and thick slurs look like noteheads and beams to the tests.

**Rubs aimed directly at music** (probes; the share of rubs that erase ≥ 5 px of the object):

| Object (n) | Round 1, clean | Final rules: clean / 13 px/sp / scan / bow 8 sp |
|---|---|---|
| Beam (18) | 0 % | — |
| Stem (66) | 0 % | — |
| Filled notehead (56) | 0 % (1.8 % touched a neighbouring note) | — |
| Ledger line (13) | 7.7 % | — |
| Half notehead (7) | 14.3 % | — |
| Accidental (117) | 78.6 % | 2.6 / 2.6 / 3.4 / 5.1 % |
| Key signature (113) | 86.7 % | 3.5 / 8.8 / 5.3 / 3.5 % |
| Rest (134) | 80.6 % | 7.5 / 7.5 / 7.5 / 14.2 % |
| Augmentation dot (135) | 100 % | 4.4 / 8.1 / 5.9 / 5.2 % |
| Repeat dot (26) | 100 % | 0 % everywhere |
| F-clef dot (~110) | 94.6 % | 8.0 / 12.4 / **29.2** / 13.1 % |
| Clef body (158) | 14.6 % | 4.4 / 1.3 / 3.8 / 15.8 % |
| Time signature (24) | 91.7 % | **70.8 / 62.5 / 70.8 / 66.7 %** |
| Barline (159) | 0 % | 0 % everywhere |

Final-rule probes on beams, stems and noteheads were not repeated. Half noteheads are weak (few instances, so the rate is rough), and the round-2 hole fix targets them. With the final rules, the erased fraction of an aimed-at symbol is small (0.01–0.12, except augmentation dots, which go whole when hit: fraction 1.00), but some remain visible:
- **time signatures:** the thin tail of a common-time C or a digit lying along a staff line is nicked in about 70 % of aimed rubs (18 px in one example; the erased fraction fell from 0.47 to 0.07). Time signatures sit only at the start of a line, so this is rare in practice;
- **F-clef dots on poor scans:** blur merges them with the clef or makes them too irregular for the dot test;
- **rests on curved pages:** an 8th rest whose resampled outline falls outside the size window.

### 5.4 Consistency

- **Same stroke, same Page → bit-identical paint mask.** Every per-Page mask is identical when recomputed (*measured* on six pages, with both rule sets).
- **Five jittered rubs** (*measured*):
  - final rules: mean IoU 0.97 (p10 0.92) clean, 0.97 (0.90) at bow 8, 0.96 (0.86) on a simulated scan;
  - the same complete/not-complete outcome in 99–100 % of instances in every condition;
  - round 1: the per-instance standard deviation of recall was 0.002 on average and never above 0.1;
  - the 5 % of instances with IoU < 0.8 are long slurs and hairpins where the rubs end at different places.
- **Real scans** (no ground truth, 40 rubs × 5 per page; *measured*):

  | Page | px/sp | Staves tracked | Rub IoU mean / p10 |
  |---|---|---|---|
  | D0392410 (old print, scan) | 19.9 | 10 / 10 | 0.88 / **0.68** |
  | BachInvention5 (phone photo, curl) | 16.8 | 13 / 14 | 0.92 / 0.77 |
  | carmen (scan) | 21.3 | 9 | 0.95 / 0.77 |
  | chula (scan) | 21.3 | 6 | 0.93 / 0.81 |
  | allegretto (scan) | 21.4 | 6 | 0.94 / 0.83 |
  | Dichterliebe (vector PDF at 300 dpi) | 18.8 | 9 | 0.94 / 0.77 |

  On real scans, one rub in ten overlaps its neighbouring rubs by as little as 0.68–0.83, which is less consistent than on DeepScoresV2.

### 5.5 Timing and memory

**Timing** (round 1, laptop, single thread):

| Work image | Per-Page precompute (Python) | Of which staff tracking (Python loop) | Erase of a marking ≤ 2 sp, median / p95 | Erase of a larger marking, median / p95 |
|---|---|---|---|---|
| 16.5 px/sp | 0.94–3.0 s | 0.38–1.9 s | 2.7–3.5 / 4.4 ms | 3.4–4.1 / 9.3 ms |
| 20 px/sp | 1.3–3.6 s | 0.43–1.9 s | 4.2–5.3 / 7.4 ms | 5.9–8.1 / 16.8 ms |
| 25 px/sp | 1.9–5.0 s | 0.45–2.3 s | 7.2–9.8 / 12.7 ms | 10–12.5 / 23 ms |

- **Round 2 timing** (one page, 3372 × 2385 at 20 px/sp): the precompute rose from 1.32 s to 2.19 s, mostly in Python loops (protection 0.55 → 1.07 s, staff tracking 0.43 → 0.72 s). The erase time stayed the same: 5.2 / 6.7 ms for a small marking and 7.7 / 9.5 ms for a larger one (median / p95).
- **Real scans:** 4.2–5.4 ms median and ≤ 8.5 ms p95 per erase; 1.0–2.5 s per Page (round 1, *measured*, laptop).

**Tablet timing (*estimate*):**
- The Snapdragon 8 Gen 2's single core is roughly 0.7–0.8× this laptop's (a Geekbench-class figure from memory, not checked).
- The prototype's OpenCV parts are SIMD C++, so plain Kotlin loops would be about 2–5× slower for morphology and components. The Python-loop parts would get much faster.
- Net: **about 1–3 s of background work per Page and 10–40 ms per erase**, which feels instant on pen-up.

**Memory** (round 2, *measured* with `tracemalloc` and the process peak; A4 = the largest test page cropped to A4 at a 1.75 mm staff space, which is an assumption):

| Page | Pixels | Python peak during precompute | Kept after (prototype) | Compact layout (measured array sizes) | Compact, no label image |
|---|---|---|---|---|---|
| Largest test page, native 16.6 px/sp | 9.3 Mpx | 655 MB | 124 MB | 36 MB | 17 MB |
| Largest test page at 20 px/sp | 13.5 Mpx | **948 MB** | 179 MB | 51 MB | 24 MB |
| A4 at 20 px/sp | 8.1 Mpx | 574 MB | 109 MB | 31 MB | 15 MB |

- **Compact layout:** uint16 component labels (the pages have 537–745 components; erase results identical on 60 test strokes), bit-packed masks, the grey image and the line models. The light-ink labels are rebuilt on the crop at erase time.
- **No label image:** the stroke crop is also re-labelled at erase time (*estimate*: under 2 ms). If the grey image comes from the bitmap the viewer already holds, the kept state is 7–11 MB per Page.
- **The peak is the problem, not the kept state.** Full-frame float32 Wolf–Jolion alone peaks at 431 MB (13.5 Mpx). In 512-row strips it peaks at 89 MB (*measured*). The rest of the peak is several int32 label images alive at once.
- **Estimate for Kotlin** working in strips, with 16-bit labels and each stage freed: a **peak of 100–150 MB** and a **kept state of 15–31 MB per Page** at A4 and 20 px/sp. A Spread doubles the kept state. All of this comes on top of the viewer's own page bitmaps. Keep only the current Page (two for a Spread), and drop the cache when the Page changes.

### 5.6 Failure modes

The example images (before | after, or before | round 1 | final for the round-2 ones; stroke in orange) are from DeepScoresV2 pages: **DeepScoresV2, Tuggener et al., [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)** ([Zenodo 4012193](https://zenodo.org/records/4012193)), modified by the prototype (rubs drawn, pixels painted out, crops). The first three were made with the round-1 rules.

| Image | What happens | How visible |
|---|---|---|
| ![fingering](erasing-printed-markings/good_fingering_clean.png) | A fingering above the staff, removed whole (no staff line in this crop) | Clean |
| ![slur on bowed page](erasing-printed-markings/good_slur_bow8sp.png) | A slur on a page bowed by 8 sp, removed (it crosses no staff line here) | A faint grey ghost of the slur is visible when enlarged |
| ![tie into a half note](erasing-printed-markings/fail_tie_erases_half_notehead.png) | A tie into a dotted half note on a line. The tie is mostly left (only its lower edge thinned), the half notehead's right side is cut, and a grey seam is left where the tie crossed the barline. The round-2 hole search lowered this kind of damage (tie rubs 3.7 → 2.7 %) but did not remove it | **Worst case: a note damaged** |
| ![sharp kept](erasing-printed-markings/fixed_accidental.png) | A rub over a sharp: round 1 erased the sharp's crossbars, the final rules keep it whole | Fixed |
| ![fingering fused with a rest](erasing-printed-markings/cost_fingering_merged_with_rest.png) | A fingering printed touching an 8th rest: round 1 erased both, the final rules keep both (held back). The recourse is a manual Cover | Visible at once, harmless |

Other failures (no images: they come from synthetic overlays, from real scans of unknown licence, or the five-image limit):
- A bold "ff" in the heavy font survives the notehead test and is held back whole.
- Short hairpin pieces on staff-grid rows are kept by the ledger rule (small dashes).
- A slur crossing a stem is held back whole.
- A pencil circle around a printed fingering: its dark part joins the print component, and nothing is erased.
- A staccato dot taken for a neighbour's augmentation dot is held back.
- **Phone photo** (round 1): mordents and rests were removed, but rests are music, so this was damage that round 2's rules now protect against (not re-checked on the photo). About 10–12 of 40 rubs left visible grey or striped patches, all where the "marking" was a fragment between beams or a staff-line piece. The F-clef dots were erased (round 2 now protects them; 29 % are still hit on a simulated scan). Painting out on photos needs care.
- **Old real scan** (round 1): text, dots and an "f" were removed cleanly, and so were rests and accidentals, which again was damage that round 2 now protects against. No damage to noteheads or stems was seen (judged by eye).

**Limits of the study:**
- DeepScoresV2 is synthetic engraving, and its "scan" conditions are simulated.
- Text and pencil are synthetic overlays; real pencil, with pressure and smudges, is likely harder.
- Some classes have only 8 instances.
- Rubbing is simulated, and real users may rub more loosely.
- The real scans were judged by eye with the round-1 rules.

## 6. Painting out and how it fits the app

### 6.1 Painting out

| Approach | Quality on notation scans | Verdict |
|---|---|---|
| Flat paper fill: the mode of a band around the mask, as Covers sample today in `PaperSample.kt` | Good on flat paper; leaves a "too clean" patch on uneven paper | Same look as manual Covers |
| **Plane fit** to the paper ring around the mask (clamped to median ± 30) | Same as flat on small marks; looked better on the uneven light of the phone photo (seen by eye in the prototype; no flat-vs-plane comparison was measured) | **Recommended default** (cheap), but automatic Covers would then look different from manual ones (question 9) |
| Telea / Navier–Stokes inpainting ([Telea 2004](https://webspace.science.uu.nl/~telea001/uploads/PAPERS/JGT04/paper.pdf)) | Smears staff lines into grey across the gap; needs OpenCV | Not worth it |
| PatchMatch ([Barnes et al. 2009](https://www.cs.princeton.edu/gfx/pubs/Barnes_2009_PAR/)) | Can copy a note fragment into the hole; non-deterministic | No: its failure looks like printed notation |
| LaMa deep inpainting ([Suvorov et al. 2021](https://arxiv.org/abs/2109.07161)) | Untested on engravings; may hallucinate marks; tens of MB and hundreds of ms (*inference*) | No |

Notation is near-binary. Once the mask, grown past the blur halo, is filled with paper colour, the only defect left is a broken staff line, stem or barline, which the line model fixes (*inference*).

Dilation is max(0.08 sp, halo) (*measured*): about 0.4 pt at a 5 pt staff space, which matches the integration report's suggested fixed 0.4 pt. Every pixel of growth can bite a neighbour, so the mask stays 1 px off other ink.

### 6.2 Representation

| | (a) Free-form Cover: mask outline + one colour | (b) Raster patch per erase | (c) Free-form Cover + redrawn staff/stem pieces |
|---|---|---|---|
| Stored | A path in Page points + a colour (~0.2–2 KB) | A small RGBA bitmap at fixed px/pt (~1–3 KB PNG for a fingering at 4 px/pt; ~50–150 KB raw for a slur at 8 px/pt) | (a) + line pieces (~0.3–2.5 KB) |
| Zoom (up to 5×) | Sharp | Fixed resolution: a soft edge at 4 px/pt, 4× bigger at 8 px/pt | Sharp; restored lines can look slightly too clean |
| Restores staff lines | No: leaves a gap on the staff | Yes, baked in (and can hold the prototype's profile copy) | Yes |
| Undo, one step per gesture | Yes | Yes (the bitmap is kept for Redo) | Yes |
| Layer | Edit, under Symbols, with Covers; hiding Edit shows the print | Same | Same |
| Sheet fixing (warp) | The path transforms with the Page | The bitmap must be resampled (lossy) | The path and line pieces transform; or recompute, since detection is deterministic |
| Sheet fixing ("fill discoloured areas") | Re-sample the colour | Re-render | Re-sample the colour and the line grey |
| Work | Smallest; same code path as Free-form Covers | A raster store, a new draw path, a bigger DB | Medium: a line fit and a renderer, reusing Cover storage |

**Recommendation (provisional): (c),** built on the Post-V1.0 Free-form Cover shape so that both items share one Annotation kind.
- It keeps ADR 0001 and the glossary: an erase is a Cover, an overlay.
- It stays sharp at 5× zoom, it is small, it transforms with Feature 2's warp, and it fits the existing one-Command undo.

**Caveat from the prototype:** a synthetic line band showed stripes and steps on a phone photo, which is why the prototype switched to profile copy. If vector pieces look wrong on the user's scans, the restored staff pieces (or the whole erase) can be stored as a small raster patch (b) at 6–8 px/pt. This is decided on the user's own Sheets (question 8).

### 6.3 Fit with the app today

- **Cover storage:** `Cover(id, pageIndex, left, top, right, bottom, colour)`, with `CoverRow` adding `sheetId`; the DB is at version 10. A path (and a line-piece) column needs a new database version with a migration, never a change to v10. Ink points are already a `ByteArray` blob, a precedent for a path blob.
- **Sampling:** `CoverSampling` samples the paper per Cover with a 1 s timeout, and `PdfDocument.samplePaper` renders a band at ≤ 4 px/pt and takes the mode of a colour histogram. The erase can reuse the 1 s rule. SPECS already says that while a moved Cover's colour is being sampled, a pen down to erase does nothing; the same should hold while an automatic Cover is being sampled.
- **Rendering:** `PdfDocument.render(index, width, height, area)` renders any sub-area at any scale. To read the scan's native resolution, the app would need the embedded image's size, or a render at a matching scale (*inference*).
- **Drawing:** `CoverLayer` draws rectangles; a path would use `drawPath` there.
- **Undo:** `Command { apply(); revert() }`. A Cover plus the Symbols it erases is already one Command, so "one gesture erases Symbols and adds N automatic Covers" is one step.
- **Eraser rules that stay:** the Eraser never removes Covers, so rubbing over an earlier automatic Cover does not undo it.
- **Eraser reach (*inference*):** on target Symbols the Eraser has a fixed reach and no area mode. In the code that reach appears to be set in screen units, so in staff spaces it changes with zoom. The prototype's 0.3 sp radius and the 30 % coverage rule would then depend on zoom, unless the reach is converted to staff spaces for printed markings.
- **Interaction with placed Symbols:** target Symbols is set automatically by the Symbol and Cover tools and is used by the side button. So every rub meant to remove a misplaced Symbol would also cover the Printed marking under it. Placed Symbols often sit on or next to printed ones (e.g. a corrected fingering). Question 4 proposes a rule.
- **Related Post-V1.0 items:** Gesture Covers (a scribble or cross applies a Cover) and Free-form Cover shapes. The same detection could serve a Gesture Cover, with the scribble as the stroke (*inference*).

## 7. On-device runtime and licences

- **The classic part: pure Kotlin in `commonMain`.** Binarization, connected components (two-pass union-find), run-lengths and morphology are each roughly 50–150 lines (*inference*). They are shared with the iPad and testable on the JVM. OpenCV (Apache-2.0) would add several MB per ABI and a second iOS build path (*inference*), and it is not needed.
- **The learned part, if ever,** sits behind a `commonMain` interface (crop in, mask out, with a fake in `commonTest`).
  - **ONNX Runtime Mobile** runs one `.onnx` file on Android and iOS ([install](https://onnxruntime.ai/docs/install/)).
  - **LiteRT** (TFLite) is the fastest on this chip with the Qualcomm NPU ([LiteRT NPU docs](https://developers.google.com/edge/litert/android/npu/qualcomm) list SM8550), but it needs per-device checks.
  - Core ML is iOS only.
  - No maintained KMP wrapper was confirmed for any of them; iOS needs manual cinterop.
- **Reference speed on a Galaxy Tab S9** (Snapdragon 8 Gen 2, LiteRT) ([arXiv 2511.13453](https://arxiv.org/html/2511.13453v1)):
  - ResNet18 FP32 takes 26.3 ms on the multi-core CPU, 5.5 ms on the GPU (FP16) and 1.2 ms on the NPU;
  - INT8 is fastest, but it cost YOLO about 7 mAP on natural images (COCO). Thin printed marks may lose more (the source flags this);
  - don't depend on the NPU: GPU FP16 or the CPU is the safe fallback;
  - no absolute Snapdragon figures were found for YOLOv8n/11n, MobileSAM or EdgeSAM.
- **Model size:** a small detector or U-Net is 2–30 MB (*inference*) and fits in the APK. Play Asset Delivery is only needed above ~50 MB (its iOS counterpart is On-Demand Resources).

| Item | Licence | Ships in a closed app? |
|---|---|---|
| **Ultralytics YOLO (v5/v8/11), incl. trained weights** | **AGPL-3.0** or a paid Enterprise licence ([licence](https://www.ultralytics.com/license)) | **No:** AGPL requires publishing the whole app's source |
| **homr** | **AGPL-3.0** ([repo](https://github.com/liebharc/homr)) | **No** |
| **Audiveris** | **AGPL-3.0** ([repo](https://github.com/Audiveris/audiveris)) | **No** (*inference*) |
| oemer | MIT (code); the checkpoints' training-data licences not checked | The code, yes |
| EdgeSAM | NTU S-Lab License 1.0: not an OSI licence, likely non-commercial (*inference*) | Needs a legal check, or avoid it |
| MobileSAM | Apache-2.0 (*inference*) | Yes |
| EfficientSAM | Apache-2.0 | Yes |
| YOLOX, NanoDet, RT-DETR | Apache-2.0 (*inference*; check each repo and checkpoint) | Yes |
| LiteRT, ExecuTorch, MediaPipe | Apache-2.0 (*inference*) | Yes |
| ONNX Runtime | MIT (*inference*) | Yes |
| OpenCV 4.5+ | Apache-2.0 | Yes |
| DeepScoresV2 data | CC BY 4.0 ([Zenodo](https://zenodo.org/record/4012193)) | Yes, with attribution |
| MUSCIMA++ data | CC BY-NC-SA 4.0 ([site](https://ufal.mff.cuni.cz/muscima)) | No (non-commercial) |
| DoReMi data | Not found ([releases](https://github.com/steinbergmedia/DoReMi/releases)) | Unknown |

**Datasets for any learned step:**
- **DeepScoresV2** is the best base: 255k synthetic pages and 135 classes, including `fingering0–5`, `stringsUpBow/DownBow`, `artic*`, `dynamic*`, slurs and ties, with instance masks.
- No public dataset covers scanned pencil on printed music, or real violin parts with pixel masks.
- **RealScores** (12–14 real pages) is evaluation-only ([TISMIR](https://transactions.ismir.net/articles/10.5334/tismir.157)).

The missing data would have to be labelled from the user's own Sheets.

## 8. Staged plan

All effort figures are **estimates** for one developer who knows the code.

**Step 0: validation on the user's own scans and tablet, before any plan.**
1. Run the prototype on 5–10 of the user's own Sheets (export the Pages, with no writes on the tablet) and look at 50–100 rubs over the markings the user really wants gone: fingerings, bowings, pencil, ties into notes. Count the complete erases, the held-back ones and any damage to notes or other symbols.
2. Check the scan resolution inside the user's PDFs (px per staff space). Below ~16 px/sp, expect a clear loss (measured at 13 px/sp, section 4.3), weak results below that whatever the method.
3. Benchmark on the Tab S9+ in a throwaway test build that doesn't touch the user's installed app or its data: a Kotlin port of the per-Page precompute (time and peak memory) and of one per-erase selection. This replaces the tablet estimates.
4. Keep these crops with their expected masks as the start of a test set.

**Stage 1: the classic pipeline, about 5–7 weeks.** The classic report's 3–4 weeks left out the redraw, the Cover-with-path database change and the rules the prototype found necessary.

| Part | Build | Tune |
|---|---|---|
| Fallback A + paper plane fill | 1–2 days | — |
| Work image at native resolution, strip-wise Wolf binarization, run-length scale, curve tracking with the round-2 seed rules, staff mask | ~1 week | 2–3 days on the user's Sheets |
| Components, the protection rules of section 3.2 (both rounds), selection | ~1.5 weeks | ~1 week |
| Profile-copy staff redraw; Cover with a path (new DB version) | ~1 week (*inference*; not in the classic report's breakdown) | — |
| Test set: 50–100 real crops with expected masks, as unit tests | 3–5 days | — |
| Known fixes from the prototype: the ledger rule on the whole component, time-signature tails, the staccato-vs-augmentation-dot case | 2–3 days (*inference*) | — |

The rows add up to about 5.5–6.5 weeks; some tuning overlaps with building the test set, hence ~5–7 weeks.

**Stage 2, only if the user's Sheets show many touching ties, slurs or fingerings** (+1–2 weeks to build, ~1 week to tune): a graph cut on the binary ink between the stroke and the protected part, plus the "hold back on doubt" rule.

**Stage 3, a learned model, only if real Sheets show failures that stages 1–2 can't fix** (dark pencil on print, bold heavy fonts, blurred photos):
- first oemer's MIT U-Nets as protect masks (~1 week);
- then a small Apache- or MIT-licensed segmenter, fine-tuned from DeepScoresV2 with scan augmentation plus a few hundred labelled crops of the user's own parts (2–4 weeks, plus labelling, plus a model pipeline per platform to maintain).

The mask still comes from the classic step inside the model's region.

## 9. Contradictions between the sources and how they were settled

| Point | What the sources say | Settled as |
|---|---|---|
| Effort for the classic pipeline | Learned report: "days, not weeks"; classic report: 3–4 weeks | ~5–7 weeks: the classic report's breakdown plus the redraw, the DB change and the rules the prototype added |
| Resolution | Learned report: "the existing render resolution"; classic report: ≥ 20 px/sp; round 1: ≥ 20 px/sp | Native, at least ~16.5 px/sp (*measured*: upsampling gains nothing, 13 px/sp loses 6 points); 20 px/sp only as a cap |
| Staff fit | Integration report: a local fit of ±3 sp per erase, nothing stored per Page; prototype: per-Page curve tracking, cached | Per-Page tracking cached in memory (deterministic, measured on curves); nothing new in the database except the Covers |
| Staff redraw | Integration report: a vector band from a fitted model; prototype: profile copy (the band showed stripes on a photo) | Profile copy as the method; representation (c) kept provisionally, with (b) as fallback; question 8 |
| Paint fill | Integration report: a flat fill first; prototype: a plane fit | Plane fit as the default (seen to look better on a photo, not measured); question 9 |
| Thresholds | Classic report: stem 2 sp, notehead opening 0.4 sp and area 0.6 sp², ledger 1.5–2.5 sp, size cap by density < 0.15; prototype: 1.8 sp, 0.33 sp, 0.4 sp², 1.2–3 sp, stroke width > 0.3 sp | The prototype's values (tuned on DeepScoresV2 sizes) |
| "Hold back on doubt" | Classic report: rule 9; prototype: not implemented | Kept as an *inference*, for stage 2 |
| Per-erase latency and background work | 1–10 ms (learned), < 50 ms and 0.4–1 s (classic), 10–40 ms and 0.5–2 s (prototype, round 1) | 10–40 ms and ~1–3 s (round-2 estimate from measured laptop timings) |
| Memory per Page | Classic: 15–60 MB; round 1: 40–60 MB | Round 2: peak 100–150 MB, kept 15–31 MB (*estimate* from measured array sizes) |
| Recovery from a held-back marking | Integration and classic reports: "rub again" | A second rub almost never helps (*measured*); a manual Cover is the recourse |
| Barlines in DeepScoresV2 | Round 1: not a class | They are marked (values missing from the class list) and were scored in round 2 (0 % damage) |
| Which Eraser targets | SPECS: target Symbols; integration report: Symbols and All | Open: question 1 |

## 10. Decisions taken in this session without the user

The user was away and asked not to wait. Each decision below is **provisional**, for a later grilling.

1. **The classic stroke-guided pipeline (option B) is the recommended approach.** A graph cut is stage 2, and a learned model comes only if real Sheets show failures. SAM and end-to-end OMR are not used.
2. **Hold back rather than guess:** protected music is never painted, and note damage is treated as far worse than a leftover fragment. The "hold back on doubt" split rule is deferred to stage 2.
3. **Protect all music symbols,** not only notes: accidentals, key and time signatures, rests, dots and barlines too, at the cost of about 1 staccato in 10 and markings fused with a symbol.
4. **A per-Page precompute, with only a selection per erase** (for consistency). Binarization is per Page with Wolf–Jolion, not per crop.
5. **The work image runs at the scan's native resolution** (capped at 20 px/sp, never upsampled), separate from today's 13 px/sp detection render.
6. **Curve-following staff tracking** is the method; stable paths only if tracking fails on real Sheets. The prototype redraws lines by profile copy, which the app can store only with a raster patch (b); with the recommended representation (c) it redraws a fitted band as vector line pieces, and the profile copy then applies only on the fallback (decision 9, question 8).
7. **The thresholds of section 3.2** (the prototype's final values) are the starting point.
8. **Plane-fit paper fill** instead of a flat fill; no inpainting library.
9. **Representation (c):** an automatic Cover with a free-form outline plus restored line pieces, on the Edit layer, with one undo step per gesture; a raster patch (b) as fallback.
10. **Noteheads, beams and flags are never repainted,** only kept out of the mask.
11. **A manual Cover is the recourse for held-back markings;** no override mode is planned.
12. **Pure Kotlin in `commonMain`,** with no OpenCV, and ONNX Runtime Mobile if a model is ever added. No AGPL code or weights (Ultralytics, homr, Audiveris) and no non-commercial data (MUSCIMA++).
13. **The example images in this document come only from DeepScoresV2** (CC BY 4.0), none from the Audiveris scans (their provenance is not stated).

## 11. Questions for a later grilling

Each is phrased so that "yes" accepts the recommended answer.

1. Erase Printed markings with target Symbols and with All (All already covers the Edit layer), never with target Ink?
2. Accept that a marking may be held back (a leftover, or nothing erased) in exchange for almost never damaging a note?
3. When something is held back, is a manual Cover the recourse, with no "erase exactly under the pen" override that ignores protection (it would remove any leftover, but could also erase notes)?
4. When a rub removes a placed Symbol, leave the print under it alone: is print covered only where the gesture touched no Symbol? This also applies to the side button. (An alternative: cover print only when the gesture started on print.)
5. Is the automatic result a Cover in the glossary's sense, with a free-form shape, hiding the print and never altering it?
6. Redraw the staff lines (and the ledger lines seen on both sides) through an erased marking?
7. Bridge a stem or barline that a marking cuts through, when it is seen above and below the mask, and otherwise leave it as it is?
8. Try vector line pieces (c) first on the user's scans, and switch to a raster patch (b) at 6–8 px/pt only if the lines look too clean or show seams?
9. Use a plane fill for automatic Covers, even though manual Covers use a flat fill (so the two may look slightly different on uneven paper)?
10. The Eraser never removes an automatic Cover (Undo, or the Lasso and Delete, do)?
11. Are automatic Covers selectable and deletable, but neither movable nor resizable, since each belongs to one spot on the print?
12. Is one gesture one undo step for everything erased in it, as with the Eraser on All?
13. Show a preview while rubbing: fade the detected printed pixels as the pen passes and apply them at pen lift?
14. Use the Covers' 1 s rule when detection or sampling is slow: on a timeout nothing is erased for that marking (no white blob); while the Page's precompute is still running, a rub erases only Symbols; and while an automatic Cover is being sampled, a pen down to erase does nothing (as for a moved Cover)?
15. Take a long slur or hairpin whole only when the stroke covers at least 30 % of it, and otherwise only what was rubbed?
16. Run the work image at the scan's native resolution, capped at 20 px/sp, accepting a peak of 100–150 MB during the per-Page precompute and 15–31 MB kept per Page (two Pages for a Spread)?
17. Is light pencil away from print enough for stage 1, with pencil touching print waiting for evidence that a model is worth it?
18. Rename the SPECS item "Erasing Printed markings" (the glossary avoids "Erase" for Covers), e.g. to "Covering Printed markings with the Eraser"?
19. Amend ADR 0001's consequence "The app does not know where notes or barlines are" to: "The app finds notes, barlines and staff lines on a Page only as a transient cache for covering Printed markings; it stores no note positions and does not recognise music"?
20. Leave stage 2 (a graph cut for ties and slurs into notes) out until step 0 shows the user's Sheets need it?
21. Add a model only if step 0 or stage 1 show failures on real Sheets that rules can't fix, and never with AGPL or non-commercial parts?
22. After Sheet fixing cleans the paper, re-sample automatic Covers as one undo step with the fix, and recompute them when the Page geometry changes (detection is deterministic)?
23. Use the same detection for Gesture Covers (the scribble is the stroke), and decide the gesture together with this feature?
24. Convert the Eraser's reach on target Symbols to staff spaces for printed markings, so the result doesn't depend on zoom?

## 12. Risks and open points

- **Real Sheets may differ from DeepScoresV2.** All measured numbers come from synthetic engraving with simulated degradations. Real pencil, old editions (Peters, Schirmer), hand-copied parts and low-dpi scans are untested with ground truth. Step 0 is there for this.
- **The complete-erase rate is modest** (0.64 clean, about 0.50 on a simulated scan), and rubbing again doesn't help. The UI must point to a manual Cover after a partial erase.
- **Ties into half notes can damage a note** (2.7 % clean, 4.7 % on an 8 sp bow). Undo must be one tap.
- **Symbols not fully protected:** time-signature tails are still nicked in ~70 % of aimed rubs, F-clef dots are hit in 29 % of aimed rubs on a simulated scan, and rests in 14 % on a curved page. The staccato-vs-augmentation-dot rule is a heuristic.
- **Erasing one's own Symbols:** with target Symbols, a rub meant to remove a misplaced Symbol would also cover the print under it, unless question 4's rule is adopted.
- **Phone photos:** about a quarter of the rubs over non-marking fragments left visible patches (round 1).
- **Memory on the tablet:** the precompute peak (100–150 MB, *estimate*) and the kept state (15–31 MB per Page, ×2 for a Spread) come on top of the viewer's own page bitmaps.
- **All tablet figures are estimates** (latency, background time, memory). Benchmark before planning.
- **Per-Page cache invalidation:** the masks must be dropped when the Page image changes (Sheet fixing, rotation), or results stop being consistent.
- **Threshold edges:** a component just above or below a cap flips with one pixel. Per-Page computation and hysteresis (a partly rubbed component stays a candidate) reduce this (*inference*).
- **Rule creep:** round 2 alone added six rules. Each new failure tempts another; cap the rule count and keep the crop test set.
- **Staff space under perspective** drifts 10–20 % down a photographed Page (*inference*); a staff space per staff may be needed.
- **Untested curvature:** curl stronger than ~0.25 sp per 0.5 sp, and staves missing on one side. The seeding threshold (15 %) matters: 30 % dropped real staves.
- **Grey-level match of redrawn lines:** a seam shows if the grey differs, so the scan's own line profile is used.
- **Free-form Cover overlap:** user-drawn free-form Covers and automatic ones sharing one kind need clear, distinct handles and behaviour in the spec.
- **Database:** the path and line-piece columns need a new database version with a migration.
- **Licences not fully verified:** EdgeSAM's S-Lab licence, MobileSAM, the runtimes' licences, the oemer checkpoints' training data, the YOLOX/NanoDet/RT-DETR checkpoints, DoReMi, and the Play size limits.
- **Not confirmed:**
  - the full ranking in Dalitz et al. 2008 (the PDF was not extractable);
  - DeepScoresV2's exact hairpin and text class names;
  - its full font count (the pages used here have 5 fonts);
  - that the Hugging Face mirror matches Zenodo.

  No published per-class result exists for printed fingerings or bowings.

## 13. Sources

Detection, classic:
- Dalitz, Droettboom, Pranzas, Fujinaga, "A Comparative Study of Staff Removal Algorithms", IEEE TPAMI 30(5), 2008: https://doi.org/10.1109/TPAMI.2008.76 (PDF: https://lionel.kr.hs-niederrhein.de/~dalitz/data/publications/tpami-staffremoval.pdf)
- Capela, Rebelo, Cardoso, Guedes, "Staff line detection and removal with stable paths", SIGMAP 2008: https://www.scitepress.org/Papers/2008/19378/ (the comparison with the skeleton method is from the full paper, per the classic report)
- Cardoso, Capela, Rebelo, Guedes, Costa, "Staff detection with stable paths", IEEE TPAMI 31(6), 2009: https://repositorio.upt.pt/entities/publication/090ea399-f415-42c2-b3fb-e980faf83c3f
- ICDAR/GREC 2013 Music Scores Competition: Staff Removal: https://l3i.univ-larochelle.fr/app/uploads/sites/12/2024/05/LNCS_2013_MusicComp_v2.pdf
- Staff-line reconstruction via horizontal median filters (from a search result, not read in full): https://link.springer.com/article/10.1155/2009/843401
- Rebelo et al., "Optical music recognition: state-of-the-art and open issues", IJMIR 1, 2012: https://repositorio.upt.pt/items/138445ed-34d7-468a-b087-bdff3dc68302/full
- Pinto, Rebelo, Giraldi, Cardoso, "Music score binarization based on domain knowledge", IbPRIA 2011: https://repositorio.inesctec.pt/items/bbeb42bc-ddd1-4fea-a369-c6023ac65ebf/full
- Calvo-Zaragoza, Hajič, Pacha, "Understanding Optical Music Recognition", ACM CSUR 2020: https://arxiv.org/abs/1908.03608 (also https://arxiv.org/abs/2006.07885)
- Calvo-Zaragoza, Toselli, Vidal 2019 (preprint, on segmentation problems): https://rua.ua.es/dspace/bitstream/10045/97032/5/2019_Calvo-Zaragoza_etal_PatternAnalApplic_preprint.pdf
- Gamera MusicStaves: https://gamera.informatik.hsnr.de/addons/musicstaves/ ; rl_simple: https://gamera.informatik.hsnr.de/addons/musicstaves/doc/gamera.toolkits.musicstaves.musicstaves_rl_simple.MusicStaves_rl_simple.html
- Audiveris handbook: SCALE https://audiveris.github.io/audiveris/_pages/explanation/steps/scale ; GRID https://audiveris.github.io/audiveris/_pages/explanation/steps/grid ; HEADS https://audiveris.github.io/audiveris/_pages/explanation/steps/heads/
- Sauvola and Niblack (scikit-image): https://scikit-image.org/docs/stable/auto_examples/segmentation/plot_niblack_sauvola.html
- Wolf & Jolion, PAA 2004: https://link.springer.com/doi/10.1007/s10044-003-0197-7
- Boykov & Jolly, ICCV 2001: https://doi.org/10.1109/ICCV.2001.937505
- Rother, Kolmogorov, Blake, GrabCut, SIGGRAPH 2004: https://www.microsoft.com/en-us/research/publication/grabcut-interactive-foreground-extraction-using-iterated-graph-cuts/
- Grady, "Random walks for image segmentation", IEEE TPAMI 2006: https://doi.org/10.1109/TPAMI.2006.233
- Handwriting vs. print separation (patents): https://patents.google.com/patent/US6909805 ; https://patents.google.com/patent/CA2057243C/en

Detection, learned and promptable:
- DeepScoresV2 (CC BY 4.0): https://zenodo.org/record/4012193 (records page: https://zenodo.org/records/4012193); mirror used by the prototype: Hugging Face `e7mac/omr-deepscores-v2-dense`; ICPR 2020 poster: https://ailb-web.ing.unimore.it/icpr/media/posters/11989.pdf ; baseline code and class lookup: https://github.com/tuggeluk/mmdetection/tree/DSV2_Baseline_FasterRCNN ; obb_anns: https://github.com/yvan674/obb_anns
- CC BY 4.0 licence: https://creativecommons.org/licenses/by/4.0/
- DeepScores v1: https://arxiv.org/abs/1804.00525
- Deep Watershed Detector: https://arxiv.org/abs/1805.10548 ; code https://github.com/tuggeluk/DeepWatershedDetection
- Pacha, Hajič, Calvo-Zaragoza 2018: https://www.mdpi.com/2076-3417/8/9/1488 (PDF: https://repositum.tuwien.at/handle/20.500.12708/20052); code https://github.com/apacha/MusicObjectDetection
- Tuggener et al. 2024, "Real World Music Object Recognition" (TISMIR): https://transactions.ismir.net/articles/10.5334/tismir.157 ; code https://github.com/raember/s2anet
- Shatri & Fazekas 2024: https://arxiv.org/abs/2408.15002
- DoReMi: https://arxiv.org/abs/2107.07786 ; releases https://github.com/steinbergmedia/DoReMi/releases
- MUSCIMA++: https://ufal.mff.cuni.cz/muscima
- oemer: https://github.com/BreezeWhite/oemer ; homr: https://github.com/liebharc/homr
- Audiveris: https://github.com/Audiveris/audiveris ; training https://audiveris.github.io/audiveris/_pages/guides/advanced/training ; ideas https://github.com/Audiveris/audiveris/wiki/6x-Ideas-List ; example scores https://github.com/Audiveris/audiveris/tree/master/data/examples
- Sheet Music Transformer: https://arxiv.org/abs/2402.07596 ; TrOMR: https://arxiv.org/abs/2308.09370
- Ultralytics: https://github.com/ultralytics/ultralytics ; licence https://www.ultralytics.com/license
- SAHI tiling example: https://github.com/CatUnderTheLeaf/musicScanner
- MobileSAM: https://github.com/ChaoningZhang/MobileSAM ; EfficientSAM: https://github.com/yformer/EfficientSAM ; EdgeSAM: https://github.com/chongzhou96/EdgeSAM (paper https://arxiv.org/abs/2312.06660) ; HQ-SAM: https://arxiv.org/abs/2306.01567 (repo https://github.com/SysCV/SAM-HQ)

On-device:
- LiteRT Qualcomm NPU: https://developers.google.com/edge/litert/android/npu/qualcomm
- "Hardware optimisation on Android for inference of AI models" (Galaxy Tab S9): https://arxiv.org/html/2511.13453v1
- ONNX Runtime install: https://onnxruntime.ai/docs/install/

Painting out:
- Telea 2004: https://webspace.science.uu.nl/~telea001/uploads/PAPERS/JGT04/paper.pdf ; https://webspace.science.uu.nl/~telea001/Shapes/Inpainting
- OpenCV inpainting (the fetch returned 403): https://docs.opencv.org/4.x/df/d3d/tutorial_py_inpainting.html
- PatchMatch, Barnes et al. 2009: https://www.cs.princeton.edu/gfx/pubs/Barnes_2009_PAR/
- LaMa, Suvorov et al. 2021: https://arxiv.org/abs/2109.07161

Project: `GLOSSARY.md`; `docs/SPECS.md` (Eraser, Lasso and their target; Covers; Layers, undo and saving; Post-V1.0); `docs/adr/0001-pdf-pages-with-overlay-annotations.md`; `core/pdf/.../StaffDetection.kt`, `StaffLines.kt`, `PaperSample.kt`; `core/data/.../symbol/Cover.kt`; `feature/annotation/.../edit/EditHitTest.kt`, `TargetErasing.kt` (the Eraser's reach).

Inference that no source states, each marked where it is used: the per-erase rules' reasoning, the tablet timings and memory, the effort estimates, the vector-vs-raster trade-offs, SAM's expected behaviour on notation, the pencil grey-level ranges, and the zoom dependence of the Eraser's reach.
