package com.violinsheet.core.data.symbol

data class Cover(
    val id: Long,
    val pageIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val colour: Int,
)
