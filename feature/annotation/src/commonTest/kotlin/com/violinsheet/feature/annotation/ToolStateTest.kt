package com.violinsheet.feature.annotation

import com.violinsheet.feature.annotation.edit.EditTool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ToolStateTest {
    private fun reachable(): Set<ToolState> {
        val found = linkedSetOf(ToolState())
        while (true) {
            val next = found.flatMap { state ->
                val targets = if (state.tool == Tool.Eraser || state.tool == Tool.Lasso) Target.entries.map { state.copy(target = it) } else emptyList()
                Tool.entries.map(state::picked) + targets
            }
            if (!found.addAll(next)) return found
        }
    }

    @Test fun aSheetOpensWithThePenOnInk() = assertEquals(ToolState(Tool.Pen, Target.Ink), ToolState())

    @Test fun aDrawingToolSetsItsTargetAndTheOthersKeepIt() {
        for (target in listOf(Target.Ink, Target.Symbols)) {
            val from = ToolState(Tool.Lasso, target)
            assertEquals(ToolState(Tool.Pen, Target.Ink), from.picked(Tool.Pen))
            assertEquals(ToolState(Tool.Highlighter, Target.Ink), from.picked(Tool.Highlighter))
            assertEquals(ToolState(Tool.Symbol, Target.Symbols), from.picked(Tool.Symbol))
            assertEquals(ToolState(Tool.Cover, Target.Symbols), from.picked(Tool.Cover))
            assertEquals(ToolState(Tool.Text, target), from.picked(Tool.Text))
            assertEquals(ToolState(Tool.Eraser, target), from.picked(Tool.Eraser))
            assertEquals(ToolState(Tool.Lasso, target), from.picked(Tool.Lasso))
        }
    }

    @Test fun everyToolKeepsAll() {
        for (from in Tool.entries) for (tool in Tool.entries) {
            assertEquals(ToolState(tool, Target.All), ToolState(from, Target.All).picked(tool), "$from -> $tool")
        }
    }

    @Test fun tappingTheSelectedEraserOrLassoStepsInkSymbolsAllInk() {
        for (tool in listOf(Tool.Eraser, Tool.Lasso)) {
            val steps = generateSequence(ToolState(tool, Target.Ink)) { it.tapped(tool) }.take(4).map { it.target }.toList()
            assertEquals(listOf(Target.Ink, Target.Symbols, Target.All, Target.Ink), steps, "$tool")
        }
    }

    @Test fun everyReachableStateHasItsPenInput() {
        val expected = mapOf(
            ToolState(Tool.Pen, Target.Ink) to (true to null),
            ToolState(Tool.Highlighter, Target.Ink) to (true to null),
            ToolState(Tool.Symbol, Target.Symbols) to (false to EditTool.Symbol),
            ToolState(Tool.Cover, Target.Symbols) to (false to EditTool.Cover),
            ToolState(Tool.Eraser, Target.Ink) to (true to null),
            ToolState(Tool.Lasso, Target.Ink) to (true to null),
            ToolState(Tool.Eraser, Target.Symbols) to (false to EditTool.Eraser),
            ToolState(Tool.Lasso, Target.Symbols) to (false to EditTool.Lasso),
            ToolState(Tool.Text, Target.Ink) to (false to null),
            ToolState(Tool.Text, Target.Symbols) to (false to null),
            ToolState(Tool.Pen, Target.All) to (true to null),
            ToolState(Tool.Highlighter, Target.All) to (true to null),
            ToolState(Tool.Symbol, Target.All) to (false to EditTool.Symbol),
            ToolState(Tool.Cover, Target.All) to (false to EditTool.Cover),
            ToolState(Tool.Eraser, Target.All) to (true to null),
            ToolState(Tool.Lasso, Target.All) to (true to EditTool.Lasso),
            ToolState(Tool.Text, Target.All) to (false to null),
        )
        assertEquals(expected, reachable().associateWith { it.inkActive to it.editTool })
        for (state in reachable().filter { it.tool != Tool.Text && it != ToolState(Tool.Lasso, Target.All) }) {
            assertNotEquals(state.inkActive, state.editTool != null, "exactly one pen input: $state")
        }
    }

    @Test fun allTargetHoldsOnAllForEveryToolButText() {
        for (tool in Tool.entries) for (target in Target.entries) {
            val state = ToolState(tool, target)
            assertEquals(target == Target.All && tool != Tool.Text, state.allTarget, "$state")
        }
    }
}
