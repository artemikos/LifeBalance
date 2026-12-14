package com.lifebalance.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lifebalance.core.Geo
import com.lifebalance.domain.MarkerState
import com.lifebalance.domain.RoutePoint
import com.lifebalance.domain.WorkoutType
import com.lifebalance.ui.components.icon
import com.lifebalance.ui.theme.LbTheme
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Иконка типа активности, отрисованная в Bitmap для маркера. */
@Composable
private fun rememberGlyph(type: WorkoutType, tint: Color): Bitmap {
    val painter = rememberVectorPainter(type.icon)
    val density = LocalDensity.current
    val px = with(density) { 18.dp.roundToPx() }
    return remember(painter, px, tint) {
        val img = ImageBitmap(px, px)
        val canvas = ComposeCanvas(img)
        val sz = Size(px.toFloat(), px.toFloat())
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, sz) {
            with(painter) { draw(size = sz, colorFilter = ColorFilter.tint(tint)) }
        }
        img.asAndroidBitmap()
    }
}

/** Плавная интерполяция позиции и направления между обновлениями GPS. */
@Composable
fun rememberSmoothMarker(target: MarkerState?, enabled: Boolean = true): MarkerState? {
    var shown by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val to = target
        if (to == null) { shown = null; return@LaunchedEffect }
        val from = shown
        if (!enabled || from == null) { shown = to; return@LaunchedEffect }
        Animatable(0f).animateTo(1f, tween(900, easing = LinearEasing)) {
            val b = if (from.bearing != null && to.bearing != null) Geo.lerpAngle(from.bearing, to.bearing, value) else to.bearing
            shown = MarkerState(Geo.lerp(from.lat, to.lat, value), Geo.lerp(from.lon, to.lon, value), b)
        }
        shown = to
    }
    return shown
}

private class MapParams(
    val points: List<RoutePoint>,
    val fraction: Float,
    val gradient: Boolean,
    val marker: MarkerState?,
    val follow: Boolean,
    val fitRoute: Boolean,
    val showEnds: Boolean,
    val highlight: RoutePoint?,
    val fitPaddingPx: Int,
    val dark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val background: Color,
    val slow: Color,
    val glyph: Bitmap?,
)

private fun Color.hex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)

private class MapHolder(private val view: MapView, private val density: Float, private val densityDpi: Int) {
    var map: MapLibreMap? = null
    var style: Style? = null
    var styleDark: Boolean? = null
    var loading = false
    var params: MapParams? = null

    private var routeSrc: GeoJsonSource? = null
    private var dotsSrc: GeoJsonSource? = null
    private var markerSrc: GeoJsonSource? = null

    private var lastPoints: List<RoutePoint>? = null
    private var lastFraction = -1f
    private var lastGradient = false
    private var dotsPoints: List<RoutePoint>? = null
    private var dotsKey: Triple<Boolean, Boolean, RoutePoint?>? = null
    private var markerSet = false
    private var lastMarker: MarkerState? = null
    private var fittedFor: List<RoutePoint>? = null
    private var zoomed = false

    fun attach(m: MapLibreMap) {
        if (map != null) return
        map = m
        m.uiSettings.isLogoEnabled = false
        m.uiSettings.isAttributionEnabled = false
        m.uiSettings.isCompassEnabled = false
        m.uiSettings.isRotateGesturesEnabled = false
        m.uiSettings.isTiltGesturesEnabled = false
        m.setMinZoomPreference(3.0)
        m.setMaxZoomPreference(19.0)
        m.cameraPosition = CameraPosition.Builder().target(LatLng(55.75, 37.62)).zoom(4.0).build()
        loadStyle()
    }

    fun loadStyle() {
        val m = map ?: return
        val p = params ?: return
        loading = true
        m.setStyle(Style.Builder().fromUri(MapConfig.styleUrl(p.dark))) { st ->
            // минимализм: убираем все подписи, значки и номера дорог из базового стиля
            st.layers.filterIsInstance<SymbolLayer>().forEach {
                it.setProperties(PropertyFactory.visibility(Property.NONE))
            }
            routeSrc = GeoJsonSource("lb-route")
            dotsSrc = GeoJsonSource("lb-dots")
            markerSrc = GeoJsonSource("lb-marker")
            st.addSource(routeSrc!!)
            st.addSource(dotsSrc!!)
            st.addSource(markerSrc!!)

            st.addLayer(
                LineLayer("lb-route-casing", "lb-route").withProperties(
                    PropertyFactory.lineColor("#111315"),
                    PropertyFactory.lineWidth(9f),
                    PropertyFactory.lineOpacity(0.75f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                ),
            )
            st.addLayer(
                LineLayer("lb-route-line", "lb-route").withProperties(
                    PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
                    PropertyFactory.lineWidth(5f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                ),
            )
            st.addLayer(
                CircleLayer("lb-dots-layer", "lb-dots").withProperties(
                    PropertyFactory.circleColor(Expression.toColor(Expression.get("fill"))),
                    PropertyFactory.circleRadius(Expression.get("r")),
                    PropertyFactory.circleStrokeColor(Expression.toColor(Expression.get("stroke"))),
                    PropertyFactory.circleStrokeWidth(2.5f),
                ),
            )
            st.addImage("lb-arrow", arrowBitmap(p))
            st.addImage("lb-body", bodyBitmap(p))
            st.addLayer(
                SymbolLayer("lb-arrow-layer", "lb-marker").withProperties(
                    PropertyFactory.iconImage("lb-arrow"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconRotate(Expression.get("bearing")),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    PropertyFactory.iconOpacity(Expression.get("show")),
                ),
            )
            st.addLayer(
                SymbolLayer("lb-body-layer", "lb-marker").withProperties(
                    PropertyFactory.iconImage("lb-body"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                ),
            )

            style = st
            styleDark = p.dark
            loading = false
            lastPoints = null; dotsKey = null; markerSet = false
            sync()
        }
    }

    fun sync() {
        val m = map ?: return
        if (style == null || loading) return
        val p = params ?: return

        // --- маршрут ---
        if (lastPoints !== p.points || lastFraction != p.fraction || lastGradient != p.gradient) {
            lastPoints = p.points; lastFraction = p.fraction; lastGradient = p.gradient
            routeSrc?.setGeoJson(buildRoute(p))
        }

        // --- старт / финиш / подсветка точки графика ---
        val key = Triple(p.showEnds && p.points.size >= 2, p.fraction >= 0.999f, p.highlight)
        if (dotsPoints !== p.points || dotsKey != key) {
            dotsPoints = p.points; dotsKey = key
            dotsSrc?.setGeoJson(buildDots(p))
        }

        // --- маркер позиции ---
        if (!markerSet || lastMarker != p.marker) {
            markerSet = true; lastMarker = p.marker
            markerSrc?.setGeoJson(buildMarker(p.marker))
        }

        // --- камера ---
        if (p.fitRoute && fittedFor !== p.points && p.points.size >= 2 && view.width > 0) {
            fittedFor = p.points
            val lats = p.points.map { it.lat }
            val lons = p.points.map { it.lon }
            if (lats.max() - lats.min() < 1e-5 && lons.max() - lons.min() < 1e-5) {
                m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lats[0], lons[0]), 17.0))
            } else {
                val bounds = LatLngBounds.Builder().includes(p.points.map { LatLng(it.lat, it.lon) }).build()
                m.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, p.fitPaddingPx))
            }
        }
        val mk = p.marker
        if (p.follow && mk != null) {
            val ll = LatLng(mk.lat, mk.lon)
            if (!zoomed) {
                zoomed = true
                m.moveCamera(CameraUpdateFactory.newLatLngZoom(ll, 17.0))
            } else {
                m.moveCamera(CameraUpdateFactory.newLatLng(ll))
            }
        }
    }

    // ---------- данные для слоёв ----------

    private fun buildRoute(p: MapParams): FeatureCollection {
        val pts = p.points
        if (pts.size < 2) return FeatureCollection.fromFeatures(emptyList<Feature>())
        val n = max(2, (pts.size * p.fraction).roundToInt()).coerceAtMost(pts.size)
        val speeds = pts.map { it.speed }
        val lo = speeds.min()
        val hi = max(speeds.max(), lo + 0.1f)
        val segs = min(120, n - 1)
        val accentHex = p.accent.hex()
        val features = ArrayList<Feature>(segs)
        for (s in 0 until segs) {
            val i0 = (s * (n - 1)) / segs
            val i1 = min(n - 1, ((s + 1) * (n - 1)) / segs)
            if (i1 <= i0) continue
            val line = LineString.fromLngLats((i0..i1).map { Point.fromLngLat(pts[it].lon, pts[it].lat) })
            val color = if (p.gradient) {
                var sum = 0f
                for (k in i0..i1) sum += speeds[k]
                val t = (((sum / (i1 - i0 + 1)) - lo) / (hi - lo)).coerceIn(0f, 1f)
                lerp(p.slow, p.accent, t).hex()
            } else accentHex
            features += Feature.fromGeometry(line).also { it.addStringProperty("color", color) }
        }
        return FeatureCollection.fromFeatures(features)
    }

    private fun buildDots(p: MapParams): FeatureCollection {
        val list = ArrayList<Feature>()
        val pts = p.points
        if (p.showEnds && pts.size >= 2) {
            list += dot(pts.first().lat, pts.first().lon, p.text.hex(), p.background.hex(), 6f)
            if (p.fraction >= 0.999f) list += dot(pts.last().lat, pts.last().lon, p.accent.hex(), "#111315", 7f)
        }
        p.highlight?.let { list += dot(it.lat, it.lon, p.accent.hex(), p.text.hex(), 8f) }
        return FeatureCollection.fromFeatures(list)
    }

    private fun dot(lat: Double, lon: Double, fill: String, stroke: String, r: Float): Feature =
        Feature.fromGeometry(Point.fromLngLat(lon, lat)).also {
            it.addStringProperty("fill", fill)
            it.addStringProperty("stroke", stroke)
            it.addNumberProperty("r", r)
        }

    private fun buildMarker(mk: MarkerState?): FeatureCollection {
        if (mk == null) return FeatureCollection.fromFeatures(emptyList<Feature>())
        val f = Feature.fromGeometry(Point.fromLngLat(mk.lon, mk.lat))
        f.addNumberProperty("bearing", mk.bearing ?: 0f)
        f.addNumberProperty("show", if (mk.bearing != null) 1 else 0)
        return FeatureCollection.fromFeatures(listOf(f))
    }

    // ---------- картинки маркера ----------

    private val r get() = 13f * density
    private val ring get() = 2.5f * density

    /** Круг с иконкой типа активности — всегда прямо. */
    private fun bodyBitmap(p: MapParams): Bitmap {
        val side = ceil(2 * (r + ring)).toInt()
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val c = side / 2f
        cv.drawCircle(c, c, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accent.toArgb() })
        cv.drawCircle(c, c, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.background.toArgb(); style = Paint.Style.STROKE; strokeWidth = ring
        })
        p.glyph?.let { cv.drawBitmap(it, c - it.width / 2f, c - it.height / 2f, null) }
        bmp.density = densityDpi
        return bmp
    }

    /** Указатель направления: прозрачный квадрат с треугольником сверху, вращается вокруг центра. */
    private fun arrowBitmap(p: MapParams): Bitmap {
        val side = ceil(2 * (r + 16f * density)).toInt()
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val c = side / 2f
        val path = Path().apply {
            moveTo(c, c - r - 9f * density)
            lineTo(c - 6f * density, c - r + 1f * density)
            lineTo(c + 6f * density, c - r + 1f * density)
            close()
        }
        cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accent.toArgb() })
        cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.background.toArgb(); style = Paint.Style.STROKE
            strokeWidth = 2f * density; strokeJoin = Paint.Join.ROUND
        })
        bmp.density = densityDpi
        return bmp
    }
}

/**
 * Универсальная карта маршрута на MapLibre + OpenFreeMap (минималистичный стиль без подписей).
 * @param drawFraction доля маршрута, которая уже «прорисована» (анимация итога)
 * @param gradient цвет линии от приглушённого к лаймовому по скорости
 */
@Composable
fun RouteMap(
    modifier: Modifier = Modifier,
    points: List<RoutePoint> = emptyList(),
    drawFraction: Float = 1f,
    gradient: Boolean = false,
    marker: MarkerState? = null,
    markerType: WorkoutType = WorkoutType.WALK,
    follow: Boolean = false,
    fitRoute: Boolean = false,
    showEnds: Boolean = false,
    highlight: RoutePoint? = null,
    fitPaddingDp: Int = 56,
    smoothMarker: Boolean = true,
) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = LocalDensity.current
    val c = LbTheme.colors
    val glyph = rememberGlyph(markerType, c.onAccent)
    val shown = rememberSmoothMarker(marker, smoothMarker)
    val slow = if (c.isDark) Color(0xFF8D978F) else Color(0xFF9AA39C)

    val mapView = remember {
        MapConfig.init(ctx)
        MapView(ctx, MapLibreMapOptions.createFromAttributes(ctx).textureMode(true)).also { it.onCreate(null) }
    }
    val holder = remember {
        MapHolder(mapView, density.density, ctx.resources.displayMetrics.densityDpi).also { h ->
            mapView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> h.sync() }
        }
    }

    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> if (!started) { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> if (resumed) { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> if (started) { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        mapView.getMapAsync { holder.attach(it) }
        onDispose {
            lifecycle.removeObserver(obs)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = {
                holder.params = MapParams(
                    points = points, fraction = drawFraction, gradient = gradient, marker = shown,
                    follow = follow, fitRoute = fitRoute, showEnds = showEnds, highlight = highlight,
                    fitPaddingPx = (fitPaddingDp * density.density).roundToInt(), dark = c.isDark,
                    accent = c.accent, onAccent = c.onAccent, text = c.text, background = c.background,
                    slow = slow, glyph = glyph,
                )
                if (holder.map != null) {
                    if (holder.styleDark != null && holder.styleDark != c.isDark && !holder.loading) holder.loadStyle()
                    else holder.sync()
                }
            },
        )
        Text(
            MapConfig.ATTRIBUTION,
            style = TextStyle(fontSize = 10.sp, color = c.textSecondary),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(c.background.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}