package com.gituploader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val GitShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),   // buttons, inputs, chips (GitHub's 6dp radius)
    medium = RoundedCornerShape(8.dp),  // cards
    large = RoundedCornerShape(12.dp),  // dialogs, sheets
    extraLarge = RoundedCornerShape(16.dp),
)
