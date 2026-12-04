package com.violinsheet.core.data.text

data class TextBox(
    val id: Long,
    val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float?,
    val text: String,
    val italic: Boolean,
    val size: Float,
    val colour: Int,
    val link: String? = null,
)
