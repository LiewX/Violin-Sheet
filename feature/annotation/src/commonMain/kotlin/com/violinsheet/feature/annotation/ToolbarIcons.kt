package com.violinsheet.feature.annotation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// The toolbar's icons, built here because material-icons-core lacks them and material-icons-extended is large.

// The Material "undo" arrow.
internal val UndoArrow = ImageVector.Builder("Undo", 24.dp, 24.dp, 24f, 24f).addPath(
    addPathNodes(
        "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 " +
            "3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z",
    ),
    fill = SolidColor(Color.Black),
).build()

internal fun toolIcon(tool: Tool) = when (tool) {
    Tool.Pen -> PenIcon
    Tool.Highlighter -> HighlighterIcon
    Tool.Symbol -> SymbolToolIcon
    Tool.Cover -> CoverIcon
    Tool.Text -> TextToolIcon
    Tool.Eraser -> EraserIcon
    Tool.Lasso -> LassoIcon
}

private fun icon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(path), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd)
    .build()

// Material "edit".
private val PenIcon = icon(
    "Pen",
    "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34" +
        "c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z",
)

// A chisel-tip marker.
private val HighlighterIcon = icon(
    "Highlighter",
    "M18.5,1.15C17.97,1.15 17.46,1.34 17.07,1.73L11.26,7.55L16.91,13.2L22.73,7.39C23.5,6.61 23.5,5.35 22.73,4.56" +
        "L19.89,1.73C19.5,1.34 19,1.15 18.5,1.15ZM10.3,8.5L4.34,14.46C3.56,15.24 3.56,16.5 4.36,17.31L0.67,21H6.33" +
        "L7.19,20.14C7.97,20.9 9.22,20.89 10,20.12L15.95,14.16Z",
)

// A block eraser, its rubber end hollow.
private val EraserIcon = icon(
    "Eraser",
    "M16.24,3.56L21.19,8.5C21.97,9.29 21.97,10.55 21.19,11.34L12,20.53C10.44,22.09 7.91,22.09 6.34,20.53L2.81,17" +
        "C2.03,16.22 2.03,14.95 2.81,14.17L13.41,3.56C14.2,2.78 15.46,2.78 16.24,3.56ZM4.22,15.58L7.76,19.11" +
        "C8.54,19.9 9.8,19.9 10.59,19.11L14.12,15.58L9.17,10.63L4.22,15.58Z",
)

private val LassoIcon = icon(
    "Lasso",
    "M3,9a9,6 0 1,0 18,0a9,6 0 1,0 -18,0zM5,9a7,4 0 1,0 14,0a7,4 0 1,0 -14,0z" +
        "M6.3,14.1L8.2,14.6L7.2,21L5.3,20.6Z",
)

internal val TargetInkIcon = ImageVector.Builder("Target Ink", 24.dp, 24.dp, 24f, 24f).addPath(
    addPathNodes("M3,15C5,7 8,5 9.5,8C11,11 8,17 11,18C14,19 14,9 17,9C19,9 18,14 21,14"),
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 3f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()

internal val TargetSymbolsIcon = icon(
    "Target Symbols",
    "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V9" +
        "c2.5,0.8 4,2.4 3.4,6.2c3.2,-4.6 0.6,-7.8 -1.4,-9.4c-1.2,-1 -2,-1.8 -2,-2.8z",
)

private val SymbolToolIcon = icon(
    "Symbol",
    "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z",
)

// A serif "T", for the Text tool.
private val TextToolIcon = icon(
    "Text",
    "M4,3h16v5h-1.4c-0.3,-1.8 -1,-2.8 -3,-2.8H13.4v13c0,1 0.5,1.4 2,1.4V21H8.6v-1.4c1.5,0 2,-0.4 2,-1.4V5.2H8.4" +
        "c-2,0 -2.7,1 -3,2.8H4Z",
)

// A 4x4 checker mosaic, for the Cover tool.
private val CoverIcon = icon(
    "Cover",
    "M4,4h4v4H4ZM12,4h4v4h-4ZM8,8h4v4H8ZM16,8h4v4h-4ZM4,12h4v4H4ZM12,12h4v4h-4ZM8,16h4v4H8ZM16,16h4v4h-4Z",
)

// Material "layers": two stacked sheets.
internal val LayersIcon = icon(
    "Layers",
    "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z",
)

internal val VisibilityOffIcon = icon(
    "Visibility off",
    "M12,7c2.76,0 5,2.24 5,5 0,0.65 -0.13,1.26 -0.36,1.83l2.92,2.92c1.51,-1.26 2.7,-2.89 3.43,-4.75 -1.73,-4.39 -6,-7.5 -11,-7.5 " +
        "-1.4,0 -2.74,0.25 -3.98,0.7l2.16,2.16C10.74,7.13 11.35,7 12,7zM2,4.27l2.28,2.28 0.46,0.46C3.08,8.3 1.78,10.02 1,12" +
        "c1.73,4.39 6,7.5 11,7.5 1.55,0 3.03,-0.3 4.38,-0.84l0.42,0.42L19.73,22 21,20.73 3.27,3 2,4.27zM7.53,9.8l1.55,1.55" +
        "c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.66 1.34,3 3,3 0.22,0 0.44,-0.03 0.65,-0.08l1.55,1.55c-0.67,0.33 -1.41,0.53 -2.2,0.53 " +
        "-2.76,0 -5,-2.24 -5,-5 0,-0.79 0.2,-1.53 0.53,-2.2zM11.84,9.02l3.15,3.15 0.02,-0.16c0,-1.66 -1.34,-3 -3,-3l-0.17,0.01z",
)

// Material "arrow drop down": the group switch's caret.
internal val CaretIcon = icon("Caret", "M7,10l5,5 5,-5z")

// Material "delete".
internal val DeleteIcon = icon(
    "Delete",
    "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z",
)

internal val LinkIcon = icon(
    "Link",
    "M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4V7H7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9H7c-1.71,0 -3.1,-1.39 -3.1,-3.1z" +
        "M8,13h8v-2H8v2zM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4V17h4c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5z",
)

// Material "content copy".
internal val CopyIcon = icon(
    "Copy",
    "M16,1H4C2.9,1 2,1.9 2,3v14h2V3h12V1zM19,5H8C6.9,5 6,5.9 6,7v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7" +
        "C21,5.9 20.1,5 19,5zM19,21H8V7h11V21z",
)

// Material "content paste".
internal val PasteIcon = icon(
    "Paste",
    "M19,2h-4.18C14.4,0.84 13.3,0 12,0c-1.3,0 -2.4,0.84 -2.82,2H5C3.9,2 3,2.9 3,4v16c0,1.1 0.9,2 2,2h14" +
        "c1.1,0 2,-0.9 2,-2V4C21,2.9 20.1,2 19,2zM12,2c0.55,0 1,0.45 1,1s-0.45,1 -1,1s-1,-0.45 -1,-1S11.45,2 12,2z" +
        "M19,20H5V4h2v3h10V4h2V20z",
)
