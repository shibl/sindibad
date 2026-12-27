package org.sindibad.android.ui

import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.res.ResourcesCompat
import org.sindibad.android.R

// What every native picture needs. Look here before writing a new helper; the pen itself is ui/science/Pen.kt.

/** "#rrggbb" → a colour (pure Kotlin, so the picture tables load in JVM tests). */
internal fun hex(h: String) = Color(0xFF000000 or h.removePrefix("#").toLong(16))

/** The game's bold font for words drawn on a canvas: Arabic, or [R.font.baloo_latin_800] for digits. */
@Composable
fun rememberCanvasFont(@FontRes id: Int = R.font.baloo_arabic_800): Typeface {
    val context = LocalContext.current
    return remember(id) { runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
}

/** SVG path data → a path; each is parsed once. */
internal object SvgPaths {
    private val cache = HashMap<String, Path>()
    fun of(d: String): Path = synchronized(cache) { cache.getOrPut(d) { PathParser().parsePathString(d).toPath() } }
    fun clear() = synchronized(cache) { cache.clear() }
}

/** A row that reads left to right inside the Arabic screen (English, music, numbers). */
@Composable
fun Ltr(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

/** English words inside the Arabic screen. */
fun enStyle(style: TextStyle) = style.copy(textDirection = TextDirection.Ltr, localeList = LocaleList("en"))
