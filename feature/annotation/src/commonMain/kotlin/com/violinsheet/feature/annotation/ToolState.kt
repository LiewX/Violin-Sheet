package com.violinsheet.feature.annotation

import com.violinsheet.feature.annotation.edit.EditTool

enum class Tool { Pen, Highlighter, Symbol, Cover, Text, Eraser, Lasso }

enum class Target { Ink, Symbols, All }

internal val TARGET_TOOLS = listOf(Tool.Eraser, Tool.Lasso)

internal fun nextTarget(target: Target): Target = Target.entries[(target.ordinal + 1) % Target.entries.size]

data class ToolState(val tool: Tool = Tool.Pen, val target: Target = Target.Ink) {
    fun tapped(tool: Tool): ToolState =
        if (tool == this.tool && tool in TARGET_TOOLS) copy(target = nextTarget(target)) else picked(tool)

    fun picked(tool: Tool): ToolState = ToolState(
        tool,
        if (target == Target.All) target else when (tool) {
            Tool.Pen, Tool.Highlighter -> Target.Ink
            Tool.Symbol, Tool.Cover -> Target.Symbols
            Tool.Text, Tool.Eraser, Tool.Lasso -> target
        },
    )

    val inkActive: Boolean
        get() = when (tool) {
            Tool.Pen, Tool.Highlighter -> true
            Tool.Eraser, Tool.Lasso -> target != Target.Symbols
            Tool.Symbol, Tool.Cover, Tool.Text -> false
        }

    val textActive: Boolean get() = tool == Tool.Text

    val allTarget: Boolean get() = target == Target.All && tool != Tool.Text

    val editTool: EditTool?
        get() = when (tool) {
            Tool.Symbol -> EditTool.Symbol
            Tool.Cover -> EditTool.Cover
            Tool.Eraser -> EditTool.Eraser.takeIf { target == Target.Symbols }
            Tool.Lasso -> EditTool.Lasso.takeIf { target != Target.Ink }
            Tool.Pen, Tool.Highlighter, Tool.Text -> null
        }
}
