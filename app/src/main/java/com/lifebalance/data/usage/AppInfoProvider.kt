package com.lifebalance.data.usage

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Названия, иконки и категории приложений через PackageManager (без QUERY_ALL_PACKAGES). */
@Singleton
class AppInfoProvider @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val pm: PackageManager = ctx.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val missing = ConcurrentHashMap.newKeySet<String>()
    private val icons = ConcurrentHashMap<String, ImageBitmap>()

    @Suppress("DEPRECATION")
    val launchers: Set<String> by lazy {
        runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }
                .toSet()
        }.getOrDefault(emptySet())
    }

    fun label(pkg: String): String? {
        labels[pkg]?.let { return it }
        if (pkg in missing) return null
        return try {
            val l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            labels[pkg] = l
            l
        } catch (_: PackageManager.NameNotFoundException) {
            missing += pkg
            null
        }
    }

    fun category(pkg: String): String = try {
        val info = pm.getApplicationInfo(pkg, 0)
        @Suppress("DEPRECATION")
        val isGame = info.flags and ApplicationInfo.FLAG_IS_GAME != 0
        when {
            isGame || info.category == ApplicationInfo.CATEGORY_GAME -> "GAME"
            info.category == ApplicationInfo.CATEGORY_AUDIO -> "AUDIO"
            info.category == ApplicationInfo.CATEGORY_VIDEO -> "VIDEO"
            info.category == ApplicationInfo.CATEGORY_IMAGE -> "IMAGE"
            info.category == ApplicationInfo.CATEGORY_SOCIAL -> "SOCIAL"
            info.category == ApplicationInfo.CATEGORY_NEWS -> "NEWS"
            info.category == ApplicationInfo.CATEGORY_MAPS -> "MAPS"
            info.category == ApplicationInfo.CATEGORY_PRODUCTIVITY -> "PRODUCTIVITY"
            else -> "OTHER"
        }
    } catch (_: Exception) {
        "OTHER"
    }

    fun icon(pkg: String): ImageBitmap? {
        icons[pkg]?.let { return it }
        return try {
            val bmp = pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
            icons[pkg] = bmp
            bmp
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun categoryTitle(key: String): String = when (key) {
            "GAME" -> "Игры"
            "AUDIO" -> "Музыка"
            "VIDEO" -> "Видео"
            "IMAGE" -> "Фото"
            "SOCIAL" -> "Общение"
            "NEWS" -> "Новости"
            "MAPS" -> "Карты"
            "PRODUCTIVITY" -> "Продуктивность"
            else -> "Другое"
        }
    }
}
