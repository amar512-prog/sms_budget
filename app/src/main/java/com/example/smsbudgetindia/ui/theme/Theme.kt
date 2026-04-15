package com.example.smsbudgetindia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val AppColorScheme = lightColorScheme(
    primary = SaffronDeep,
    onPrimary = Sand,
    secondary = Teal,
    tertiary = Coral,
    background = Sand,
    surface = Mint,
    onBackground = Ink,
    onSurface = Ink,
)

@Composable
fun SmsBudgetIndiaTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = AppTypography,
        content = content,
    )
}
