package com.motologic.serviceflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Token warna semantik MotoLogic untuk status stok, badge Work Order, role, dan kartu ringkasan.
 * Memiliki pasangan palet Light & Dark dengan kontras tinggi agar tetap terbaca di kedua mode.
 */
@Immutable
data class MotoLogicColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val roleOwnerContainer: Color,
    val onRoleOwnerContainer: Color,
    val roleAdminContainer: Color,
    val onRoleAdminContainer: Color,
    val roleCashierContainer: Color,
    val onRoleCashierContainer: Color,
    val roleMechanicContainer: Color,
    val onRoleMechanicContainer: Color,
    val bannerContainer: Color,
    val onBanner: Color,
    val onBannerMuted: Color,
    val bannerPillContainer: Color,
    val bannerDisabledContainer: Color,
    val bannerDisabledContent: Color,
    val bannerAccentInfo: Color,
    val bannerAccentWarning: Color,
    val bannerAccentSuccess: Color,
)

private val LightSemanticColors = MotoLogicColors(
    success = Color(0xFF15803D),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF166534),
    warning = Color(0xFFD97706),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF92400E),
    info = Color(0xFF1D4ED8),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFDBEAFE),
    onInfoContainer = Color(0xFF1D4ED8),
    roleOwnerContainer = Color(0xFF0F172A),
    onRoleOwnerContainer = Color(0xFFFFFFFF),
    roleAdminContainer = Color(0xFF7C3AED),
    onRoleAdminContainer = Color(0xFFFFFFFF),
    roleCashierContainer = Color(0xFF2563EB),
    onRoleCashierContainer = Color(0xFFFFFFFF),
    roleMechanicContainer = Color(0xFFD97706),
    onRoleMechanicContainer = Color(0xFFFFFFFF),
    bannerContainer = Color(0xFF0F172A),
    onBanner = Color(0xFFFFFFFF),
    onBannerMuted = Color(0xFFCBD5E1),
    bannerPillContainer = Color(0xFF1E293B),
    bannerDisabledContainer = Color(0xFF334155),
    bannerDisabledContent = Color(0xFF94A3B8),
    bannerAccentInfo = Color(0xFF60A5FA),
    bannerAccentWarning = Color(0xFFFBBF24),
    bannerAccentSuccess = Color(0xFF4ADE80),
)

private val DarkSemanticColors = MotoLogicColors(
    success = Color(0xFF4ADE80),
    onSuccess = Color(0xFF052E16),
    successContainer = Color(0xFF14532D),
    onSuccessContainer = Color(0xFFBBF7D0),
    warning = Color(0xFFFBBF24),
    onWarning = Color(0xFF451A03),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFEF3C7),
    info = Color(0xFF60A5FA),
    onInfo = Color(0xFF172554),
    infoContainer = Color(0xFF1E3A8A),
    onInfoContainer = Color(0xFFDBEAFE),
    roleOwnerContainer = Color(0xFF334155),
    onRoleOwnerContainer = Color(0xFFF8FAFC),
    roleAdminContainer = Color(0xFF6D28D9),
    onRoleAdminContainer = Color(0xFFF5F3FF),
    roleCashierContainer = Color(0xFF1D4ED8),
    onRoleCashierContainer = Color(0xFFEFF6FF),
    roleMechanicContainer = Color(0xFFB45309),
    onRoleMechanicContainer = Color(0xFFFFFBEB),
    bannerContainer = Color(0xFF1E293B),
    onBanner = Color(0xFFF8FAFC),
    onBannerMuted = Color(0xFFCBD5E1),
    bannerPillContainer = Color(0xFF0F172A),
    bannerDisabledContainer = Color(0xFF334155),
    bannerDisabledContent = Color(0xFF94A3B8),
    bannerAccentInfo = Color(0xFF93C5FD),
    bannerAccentWarning = Color(0xFFFCD34D),
    bannerAccentSuccess = Color(0xFF86EFAC),
)

private val LocalMotoLogicColors = staticCompositionLocalOf { LightSemanticColors }

private val MotoLogicLightColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F172A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
)

private val MotoLogicDarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B192E),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF1E293B),
    onSecondary = Color(0xFFF8FAFC),
    secondaryContainer = Color(0xFF334155),
    onSecondaryContainer = Color(0xFFF1F5F9),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

object MotoLogicThemeDefaults {
    val colors: MotoLogicColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMotoLogicColors.current
}

@Composable
fun MotoLogicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MotoLogicDarkColorScheme else MotoLogicLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalMotoLogicColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
