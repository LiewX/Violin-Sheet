package com.violinsheet.feature.annotation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/** What the panel above the toolbar holds (SPECS: Ink mode, The panel). */
sealed interface Panel {
    /** The colour picker for a new Palette colour. */
    data object AddColour : Panel

    /** The colour picker for the Palette colour [argb], the selected one. */
    data class EditColour(val argb: Int) : Panel

    /** The slider for Size preset [index] (0 small, 1 medium, 2 large), the selected one. */
    data class EditPreset(val index: Int) : Panel

    /** Edit mode's six Symbol groups: opened by the Symbol slot's group switch. */
    data object SymbolGroup : Panel

    /** Edit mode's Symbol palette: opened by the Symbol tool's colour swatch. Its picker is [AddColour] or [EditColour]. */
    data object SymbolPalette : Panel

    /** Edit mode's Symbol scale slider for the open Sheet: opened by the Symbol tool's AA button. */
    data object SymbolScale : Panel

    data object TextSize : Panel

    data object Link : Panel

    data object Layers : Panel
}

/**
 * What Save in the colour panel [panel] does with [colour]: the panel opened from the selected swatch edits that
 * Palette colour (replacing it app-wide, never adding one); the one from + Add colour adds it.
 */
fun InkTools.withColourSaved(tool: Tool, panel: Panel, colour: Int): InkTools = when (panel) {
    is Panel.EditColour -> withColourReplaced(tool, panel.argb, colour)
    Panel.AddColour -> withColourAdded(tool, colour)
    is Panel.EditPreset, Panel.SymbolGroup, Panel.SymbolPalette, Panel.SymbolScale, Panel.TextSize, Panel.Link, Panel.Layers -> this
}

/**
 * Which panel is open and the colour being picked in it, unsaved until Save. A pen touch outside the panel
 * ([closesToolPanel]), or a finger tap or navigating finger gesture on the Sheet ([fingerTapped], [fingerNavigated]),
 * closes it and, except a finger tap in the middle, still does its job; a resting hand leaves it open. Tapping what
 * opened a panel again closes it.
 */
@Stable
class ToolPanelState {
    var open by mutableStateOf<Panel?>(null)
        private set

    /** The colour the picker shows: saved only by Save. */
    var draft by mutableIntStateOf(0)

    /** The panel's bounds in root coordinates while it is shown. */
    internal var bounds: Rect? = null
    internal var origin = Offset.Zero

    private var barRect by mutableStateOf<Rect?>(null)
    internal var bar: Rect?
        get() = barRect
        set(value) {
            if (value == barRect) return
            barRect = value
            val shown = open
            if (shown != null) {
                frozenAnchor = anchors[shown]
                retaking = true
            }
        }
    internal val anchors = mutableStateMapOf<Panel, Float>()

    internal var frozenAnchor by mutableStateOf<Float?>(null)
        private set
    private var retaking = false

    internal fun anchorMoved(panel: Panel, centreX: Float) {
        if (retaking && open == panel) {
            frozenAnchor = centreX
            retaking = false
        }
    }

    /** The panel this gesture's first touch closed: the tap that follows, on what opened it, must not reopen it. */
    private var dismissed: Panel? = null

    /** Opens [panel] with the picker on [colour], or closes it if it is open. */
    fun toggle(panel: Panel, colour: Int = draft) {
        val justClosed = dismissed == panel
        dismissed = null
        if (justClosed) return
        if (open == panel) {
            close()
        } else {
            draft = colour
            frozenAnchor = anchors[panel]
            retaking = false
            open = panel
        }
    }

    /** The open panel now shows [panel] instead (a re-sorted preset moved), keeping what it holds. */
    fun follow(panel: Panel) {
        if (open != null) open = panel
    }

    fun close() {
        open = null
    }

    /**
     * A finger tapped the Sheet (palm rules already applied by the viewer): closes an open panel and returns true, so
     * the tap does nothing else (the selection stays); returns false when no panel was open.
     */
    fun fingerTapped(atEdge: Boolean = false, typing: Boolean = false, onLink: Boolean = false): Boolean {
        if (open == null) return false
        if (onLink && !typing) {
            close()
            return false
        }
        if (atEdge && !typing) return false
        close()
        return true
    }

    /** A finger turned the Page or pinched past the threshold (palm rules already applied by the viewer). */
    fun fingerNavigated() = close()

    /**
     * A press event [changes] (positions relative to [closesToolPanel]'s node): a pen or eraser end going down outside
     * the panel closes it, whatever else is down; a finger press never does. The gesture's first pointer forgets
     * [dismissed], so a later tap on the button that opened the panel opens it again.
     */
    internal fun pressed(changes: List<PointerInputChange>) {
        if (changes.count { it.pressed } == 1) dismissed = null
        val pen = changes.firstOrNull { it.isPen() && it.changedToDown() } ?: return
        pressedAt(origin + pen.position)
    }

    private fun PointerInputChange.isPen() = type == PointerType.Stylus || type == PointerType.Eraser

    private fun pressedAt(rootPoint: Offset) {
        dismissed = null
        val shown = open ?: return
        if (bounds?.contains(rootPoint) == true) return
        dismissed = shown
        close()
    }
}

internal fun Modifier.anchorsPanel(panel: ToolPanelState, opens: Panel): Modifier = onGloballyPositioned {
    val centre = it.positionInRoot().x + it.size.width / 2f
    panel.anchors[opens] = centre
    panel.anchorMoved(opens, centre)
}

/**
 * Watches every touch on the screen it is set on without taking it: the pen going down outside the open panel closes
 * it, so the stroke or toolbar button still happens. Fingers never close it here (a resting hand must not): the
 * viewer's finger gestures do, through [ToolPanelState.fingerTapped] and [ToolPanelState.fingerNavigated].
 */
fun Modifier.closesToolPanel(panel: ToolPanelState): Modifier =
    onGloballyPositioned { panel.origin = it.positionInRoot() }.pointerInput(panel) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) panel.pressed(event.changes)
            }
        }
    }
