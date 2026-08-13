package com.dmcdev.yama.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme =
    darkColorScheme(primary = Purple80, secondary = PurpleGrey80, tertiary = Pink80)

private val LightColorScheme =
    lightColorScheme(
        primary = Purple40, secondary = PurpleGrey40, tertiary = Pink40

        /* Other default colors to override
        background = Color(0xFFFFFBFE),
        surface = Color(0xFFFFFBFE),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onTertiary = Color.White,
        onBackground = Color(0xFF1C1B1F),
        onSurface = Color(0xFF1C1B1F),
        */
    )

@Composable
fun MaplibreComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    activeColorPreset: ActiveColorPreset = DefaultActiveColorPreset,
    content: @Composable () -> Unit
) {
    val activeColor = activeColorPreset.color
    val onActiveColor = if (activeColor.luminance() > 0.5f) Color.Black else Color.White
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) {
                    dynamicDarkColorScheme(context).copy(
                        primary = activeColor,
                        onPrimary = onActiveColor,
                        secondary = AppDarkGray,
                        onSecondary = Color.White,
                    )
                } else {
                    dynamicLightColorScheme(context).copy(
                        primary = activeColor,
                        onPrimary = onActiveColor,
                        secondary = AppLightGray,
                        onSecondary = AppDarkGray,
                    )
                }
            }

            darkTheme ->
                DarkColorScheme.copy(
                    primary = activeColor,
                    onPrimary = onActiveColor,
                    secondary = AppDarkGray,
                    onSecondary = Color.White,
                )

            else ->
                LightColorScheme.copy(
                    primary = activeColor,
                    onPrimary = onActiveColor,
                    secondary = AppLightGray,
                    onSecondary = AppDarkGray,
                )
        }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            @Suppress("DEPRECATION")
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
