package com.ks.zipextractor.ui

/** Responsive width classes: compact < 600 dp, medium 600..840 dp, expanded > 840 dp. */
enum class WidthClass { Compact, Medium, Expanded }

fun widthClassOf(widthDp: Float): WidthClass = when {
    widthDp < 600f -> WidthClass.Compact
    widthDp <= 840f -> WidthClass.Medium
    else -> WidthClass.Expanded
}

const val MIN_WINDOW_WIDTH_DP = 480
const val MIN_WINDOW_HEIGHT_DP = 360
