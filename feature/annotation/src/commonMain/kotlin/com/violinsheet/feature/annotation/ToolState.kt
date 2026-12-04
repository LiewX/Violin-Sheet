package com.violinsheet.feature.annotation

import com.violinsheet.feature.annotation.edit.EditTool

enum class Tool { Pen, Highlighter, Symbol, Cover, Text, Eraser, Lasso }

enum class Target { Ink, Symbols }

internal val TARGET_TOOLS = listOf(Tool.Eraser, Tool.Lasso)

internal fun nextTarget(target: Target): Target = Target.entries[(target.ordinal + 1) % Target.entries.size]

data class ToolState(val tool: Tool = Tool.Pen, val target: Target = Target.Ink) {
    fun tapped(tool: Tool): ToolState =
        if (tool == this.tool && tool in TARGET_TOOLS) copy(target = nextTarget(target)) else picked(tool)

    fun picked(tool: Tool): ToolState = ToolState(
        tool,
        when (tool) {
            Tool.Pen, Tool.Highlighter -> Target.Ink
            Tool.Symbol, Tool.Cover -> Target.Symbols
            Tool.Text, Tool.Eraser, Tool.Lasso -> target
        },
    )

    val inkActive: Boolean get() = tool != Tool.Text && target == Target.Ink

    val textActive: Boolean get() = tool == Tool.Text

    val editTool: EditTool?
        get() = if (target != Target.Symbols) null else when (tool) {
            Tool.Symbol -> EditTool.Symbol
            Tool.Cover -> EditTool.Cover
            Tool.Eraser -> EditTool.Eraser
            Tool.Lasso -> EditTool.Lasso
            Tool.Pen, Tool.Highlighter, Tool.Text -> null
        }
}
