package com.violinsheet.feature.annotation.edit

import com.violinsheet.feature.annotation.edit.symbol.SymbolGroup
import com.violinsheet.feature.annotation.edit.symbol.SymbolKind

enum class EditTool { Symbol, Lasso, Eraser, Cover }

data class EditTools(
    val group: SymbolGroup = SymbolGroup.Fingering,
    val kind: SymbolKind = SymbolKind.Fingering1,
)
