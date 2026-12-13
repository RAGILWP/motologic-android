package com.motologic.serviceflow.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Skala jarak, sudut, elevasi, ikon, dan target sentuh terpusat untuk MotoLogic.
 * Seluruh layar menggunakan token ini agar konsisten di berbagai ukuran layar dan fontScale.
 */
object Dimens {
    // Spacing scale (kelipatan 4.dp, plus xxs 2.dp untuk jeda teks mikro)
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val smMd = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp

    // Padding standar BottomSheet
    val sheetHorizontal = 20.dp
    val sheetBottom = 28.dp

    // Corner radius
    val radiusXs = 6.dp
    val radiusSm = 8.dp
    val radiusMd = 12.dp
    val radiusLg = 16.dp
    val radiusXl = 20.dp

    // Elevation
    val elevationSm = 1.dp
    val elevationMd = 2.dp
    val elevationLg = 4.dp

    // Ukuran ikon & indikator
    val iconXs = 14.dp
    val iconSm = 16.dp
    val iconMd = 20.dp
    val iconLg = 32.dp
    val iconXl = 44.dp
    val spinnerSm = 16.dp
    val spinnerMd = 20.dp
    val strokeThin = 2.dp

    // Target sentuh minimum aksesibilitas Material 3 (48.dp)
    val minTouchTarget = 48.dp
}
