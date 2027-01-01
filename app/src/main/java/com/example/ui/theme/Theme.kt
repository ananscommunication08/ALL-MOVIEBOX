package com.example.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private class NoIndicationNode : Modifier.Node(), DrawModifierNode {
    override fun ContentDrawScope.draw() {
        drawContent()
    }
}

private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = NoIndicationNode()
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

val LocalClayColors = staticCompositionLocalOf { ClayColors.Light }
val LocalMiniPlayerVisible = staticCompositionLocalOf { false }

@Composable
fun Modifier.statusBarPaddingIfNoMiniPlayer(): Modifier =
    if (LocalMiniPlayerVisible.current) this else this.statusBarsPadding()

fun hideSystemUI(activity: Activity?) {
    val window = activity?.window ?: return
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

fun showSystemUI(activity: Activity?) {
    val window = activity?.window ?: return
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
    controller.show(WindowInsetsCompat.Type.systemBars())
    ViewCompat.requestApplyInsets(window.decorView)
}

object ClayTheme {
    val colors: ClayColors
        @Composable
        @ReadOnlyComposable
        get() = LocalClayColors.current
}

object ClayThemePrefs {
    private const val PREFS_NAME = "moviebox_clay_theme_prefs"
    private const val KEY_IS_DARK = "is_dark_theme_obsidian_v2"

    fun isDarkTheme(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_IS_DARK, true)

    fun setDarkTheme(context: Context, isDark: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IS_DARK, isDark)
            .apply()
    }
}

private val ClayLightColorScheme = lightColorScheme(
    primary = ClayPalette.BrandEmerald,
    onPrimary = Color(0xFF042117),
    primaryContainer = ClayColors.Light.surfaceElevated,
    onPrimaryContainer = ClayColors.Light.textPrimary,
    secondary = ClayPalette.BrandCyan,
    onSecondary = Color(0xFF061E24),
    secondaryContainer = ClayColors.Light.canvasDeep,
    onSecondaryContainer = ClayColors.Light.textPrimary,
    tertiary = ClayPalette.Gold,
    onTertiary = Color.White,
    background = ClayColors.Light.canvas,
    onBackground = ClayColors.Light.textPrimary,
    surface = ClayColors.Light.surface,
    onSurface = ClayColors.Light.textPrimary,
    surfaceVariant = ClayColors.Light.surfaceElevated,
    onSurfaceVariant = ClayColors.Light.textSecondary,
    outline = ClayColors.Light.insetBorder,
    outlineVariant = ClayColors.Light.specularBorder
)

private val ClayDarkColorScheme = darkColorScheme(
    primary = ClayPalette.BrandEmerald,
    onPrimary = Color(0xFF042117),
    primaryContainer = ClayColors.Dark.surfaceElevated,
    onPrimaryContainer = ClayColors.Dark.textPrimary,
    secondary = ClayPalette.BrandCyan,
    onSecondary = Color(0xFF061E24),
    secondaryContainer = ClayColors.Dark.canvasDeep,
    onSecondaryContainer = ClayColors.Dark.textPrimary,
    tertiary = ClayPalette.Gold,
    onTertiary = Color(0xFF1A1200),
    background = ClayColors.Dark.canvas,
    onBackground = ClayColors.Dark.textPrimary,
    surface = ClayColors.Dark.surface,
    onSurface = ClayColors.Dark.textPrimary,
    surfaceVariant = ClayColors.Dark.surfaceElevated,
    onSurfaceVariant = ClayColors.Dark.textSecondary,
    outline = ClayColors.Dark.insetBorder,
    outlineVariant = ClayColors.Dark.specularBorder
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val clayColors = if (darkTheme) ClayColors.Dark else ClayColors.Light
    val colorScheme = if (darkTheme) ClayDarkColorScheme else ClayLightColorScheme

    CompositionLocalProvider(
        LocalClayColors provides clayColors,
        LocalIndication provides NoIndication,
        LocalRippleConfiguration provides null
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
