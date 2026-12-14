package com.lifebalance.ui.map

import android.content.Context
import org.maplibre.android.MapLibre

object MapConfig {
    /** Атрибуция показывается на каждой карте. */
    const val ATTRIBUTION = "© OpenStreetMap contributors · OpenFreeMap © OpenMapTiles"

    /** Единственное место с адресами стилей. */
    private const val STYLE_BASE = "https://tiles.openfreemap.org/styles/"
    const val STYLE_LIGHT = STYLE_BASE + "positron"
    const val STYLE_DARK = STYLE_BASE + "fiord"   // если не грузится или не нравится — поставь positron

    fun styleUrl(dark: Boolean): String = if (dark) STYLE_DARK else STYLE_LIGHT

    fun init(context: Context) {
        MapLibre.getInstance(context)
    }
}