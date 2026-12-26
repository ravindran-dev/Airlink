package com.android.airlink.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing

object Motion {
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Standard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val Decelerate = CubicBezierEasing(0f, 0f, 0f, 1f)
    val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}
