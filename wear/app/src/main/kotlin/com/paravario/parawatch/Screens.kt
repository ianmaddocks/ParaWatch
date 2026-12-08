package com.paravario.parawatch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import android.os.SystemClock
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.ToggleChip
import com.paravario.core.ClimbDisplay
import com.paravario.core.FOOT_M
import com.paravario.core.RelativeWind
import com.paravario.core.RimMarkers
import java.util.Locale

private val Grey = Color(0xFF9A9A9A)
private val Orange = Color(0xFFFF9F0A)
private val Yellow = Color(0xFFFFD60A)
private val Green = Color(0xFF30D158)
private val Red = Color(0xFFFF453A)

/** Swipe left: altitude, then wind and speed, then switches. */
@Composable
fun ParaScreens(model: FlightModel, onSession: (Boolean) -> Unit) {
    MaterialTheme {
        val pager = rememberPagerState { 3 }
        var askQuit by remember { mutableStateOf(false) }
        if (askQuit) LaunchedEffect(Unit) { delay(6000); askQuit = false }    // no answer: carry on
        if (model.flyingNow) askQuit = false
        // The whole app turns, so swipes, the switches and the dots follow the rotation too.
        Box(Modifier.fillMaxSize().background(Color.Black).rotate(model.rotateDeg.toFloat())) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(pager.currentPage) { if (pager.currentPage < 2) focus.requestFocus() }
            HorizontalPager(
                pager,
                Modifier.fillMaxSize()
                    .onRotaryScrollEvent {
                        // The touch bezel sends one event per click: clockwise louder, anticlockwise quieter.
                        if (pager.currentPage < 2 && it.verticalScrollPixels != 0f) {
                            model.stepVolume(if (it.verticalScrollPixels > 0) 1 else -1)
                            true
                        } else false
                    }
                    .focusRequester(focus)
                    .focusable(),
            ) { page ->
                when (page) {
                    0 -> Box(Modifier.holdToQuit { if (!model.flyingNow) askQuit = true }) {
                        Rim(model); AltitudeScreen(model); VolumePopup(model)
                    }
                    1 -> Box { Rim(model); WindScreen(model); VolumePopup(model) }
                    else -> ControlsScreen(model, onSession)
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(3) {
                    Box(Modifier.size(6.dp).background(if (it == pager.currentPage) Color.White else Color.DarkGray, CircleShape))
                }
            }
            if (askQuit) ConfirmDialog("Quit ParaWatch?", "Ends the session", onYes = { askQuit = false; model.quit() }, onNo = { askQuit = false })
        }
    }
}

@Composable
private fun Line(text: String, size: Int, colour: Color = Color.White, bold: Boolean = false) {
    Text(
        text, color = colour, textAlign = TextAlign.Center, maxLines = 2,
        style = TextStyle(
            fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFeatureSettings = "tnum",
        ),
    )
}

/**
 * Climb bar round the left edge: fills up from the middle (9 o'clock) when climbing, down when sinking,
 * getting thicker the further it goes. Full at `scaleMs`; ticks every 1 m/s (0.5 m/s on the 2 m/s scale).
 */
@Composable
private fun ClimbBar(climbMs: Double, scaleMs: Int, colour: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val span = 55f                          // degrees each way: stops short of the watch battery at the top
        val outer = size.minDimension / 2 - 3.dp.toPx()
        val thin = 3.dp.toPx()
        val thick = 11.dp.toPx()
        fun width(f: Float) = thin + (thick - thin) * f       // f: 0 at the middle, 1 at the end
        fun at(deg: Float, r: Float): Offset {
            val a = Math.toRadians(deg.toDouble())
            return Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
        }
        /** A tapered band from the middle out to fraction `to` (negative: downwards). */
        fun band(to: Float, c: Color) {
            val steps = 40
            val path = Path()
            for (i in 0..steps) {
                val f = to * i / steps
                val p = at(180f + span * f, outer)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            for (i in steps downTo 0) {
                val f = to * i / steps
                val p = at(180f + span * f, outer - width(abs(f)))
                path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, c)
        }
        band(1f, Color(0xFF2A2A2A))
        band(-1f, Color(0xFF2A2A2A))
        val f = (climbMs / scaleMs).toFloat().coerceIn(-1f, 1f)
        if (abs(f) * span >= 1f) band(f, colour)
        val step = if (scaleMs <= 2) 0.5f else 1f
        val ticks = (scaleMs / step).toInt()
        for (i in -ticks..ticks) {
            val tf = i * step / scaleMs
            val deg = 180f + span * tf
            val w = width(abs(tf))
            if (i == 0) drawLine(Color.White, at(deg, outer + 1.dp.toPx()), at(deg, outer - thin - 6.dp.toPx()), 2.dp.toPx())
            else drawLine(Color.Black, at(deg, outer + 1.dp.toPx()), at(deg, outer - w - 1.dp.toPx()), 1.5f.dp.toPx())
        }
    }
}

/** Round the edge, top = direction of travel: green arrow to the landing zone, orange where the wind comes from. */
@Composable
private fun Rim(model: FlightModel) {
    val markers = model.packet.takeIf { model.fresh }?.let { RimMarkers.of(it) } ?: return
    Canvas(Modifier.fillMaxSize()) {
        fun marker(deg: Double, width: Float, height: Float, colour: Color) = rotate(deg.toFloat()) {
            val tip = center.y - size.minDimension / 2 + 2.dp.toPx()
            val path = Path().apply {
                moveTo(center.x, tip)
                lineTo(center.x + width / 2, tip + height)
                lineTo(center.x - width / 2, tip + height)
                close()
            }
            drawPath(path, colour)
        }
        /** The usual wind symbol (three curling gusts) just inside the wind arrow, always upright. */
        fun windIcon(deg: Double) {
            val r = size.minDimension / 2 - 25.dp.toPx()
            val a = Math.toRadians(deg)
            val c = Offset(center.x + (r * kotlin.math.sin(a)).toFloat(), center.y - (r * kotlin.math.cos(a)).toFloat())
            val k = 18.dp.toPx() / 1200f     // drawn on a 1200-unit square
            fun p(x: Float, y: Float) = Offset(c.x + (x - 600f) * k, c.y + (y - 600f) * k)
            fun gust(x0: Float, y: Float, x1: Float, cx: Float, cy: Float, rad: Float, start: Float, sweep: Float) =
                Path().apply {
                    moveTo(p(x0, y).x, p(x0, y).y)
                    lineTo(p(x1, y).x, p(x1, y).y)
                    arcTo(androidx.compose.ui.geometry.Rect(p(cx - rad, cy - rad), p(cx + rad, cy + rad)), start, sweep, false)
                }
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(86f * k, cap = StrokeCap.Round)
            drawPath(gust(213f, 471f, 672f, 672f, 300f, 171f, 90f, -250f), Orange, style = stroke)
            drawPath(gust(128f, 643f, 957f, 957f, 843f, 200f, -90f, 245f), Orange, style = stroke)
            drawPath(gust(42f, 814f, 371f, 371f, 943f, 129f, -90f, 237f), Orange, style = stroke)
        }
        markers.lzDeg?.let { marker(it, 22.dp.toPx(), 16.dp.toPx(), Green) }
        markers.windDeg?.let {
            marker(it, 12.dp.toPx(), 11.dp.toPx(), Orange)     // smaller, drawn on top
            windIcon(it)
        }
    }
}

/** Asks before quitting; covers the whole screen so nothing behind it can be pressed. */
@Composable
private fun ConfirmDialog(question: String, detail: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Line(question, 18, bold = true)
        Line(detail, 12, Grey)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = onNo, colors = ButtonDefaults.secondaryButtonColors()) { Text("No") }
            Button(onClick = onYes, colors = ButtonDefaults.buttonColors(backgroundColor = Red)) { Text("Yes") }
        }
    }
}

/** Hold still for 2 s to ask to end the session and close the app. A swipe or a short tap does nothing. Not in flight. */
private fun Modifier.holdToQuit(onHold: () -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        val released = withTimeoutOrNull(2000) { waitForUpOrCancellation(); true }
        if (released == null) onHold()
    }
}

/** "Volume 45%" for two seconds after the bezel has changed it. */
@Composable
private fun VolumePopup(model: FlightModel) {
    val at = model.volumeShownAt
    val v = model.varioVolume ?: return
    var show by remember(at) { mutableStateOf(at > 0 && SystemClock.elapsedRealtime() - at < 2000) }
    LaunchedEffect(at) { delay(2000); show = false }
    if (!show) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.background(Color(0xE0202020), CircleShape).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Line("Volume $v%", 20, bold = true)
        }
    }
}

@Composable
private fun AltitudeScreen(model: FlightModel) {
    val p = model.packet.takeIf { model.fresh }
    val height = p?.takeIf { it.aglOk }?.let {
        // Rounded to a whole number first, so a small negative reading shows 0, never -0.
        (if (model.useFeet) it.aglM / FOOT_M else it.aglM).roundToInt().toString()
    } ?: "--"
    // Only what needs attention: nothing when all is well.
    val footer = when {
        model.demoRunning -> "DEMO - not real"
        !model.session -> model.problem ?: "No session"
        !model.fresh -> if (model.status == "Connected") "No data" else model.status
        p != null && p.gpsFitted && !p.gpsFix -> "GPS not locked"
        else -> null
    }
    val footerColour = Orange
    val climb = remember { ClimbDisplay() }
    val climbText = p?.takeIf { it.baroOk }?.let { climb.update(it.climbMs) }
    val climbColour = when (climb.trend) {
        ClimbDisplay.Trend.UP -> Green
        ClimbDisplay.Trend.DOWN -> Red
        ClimbDisplay.Trend.LEVEL -> Color.White
    }
    Box(Modifier.fillMaxSize()) {
        if (climbText != null) ClimbBar(p.climbMs, model.climbScale, climbColour)
        // Only once it needs watching (the switches screen always shows it).
        model.watchBatteryPct?.takeIf { it < 50 }?.let {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 14.dp)) {
                Line("Watch $it%", 12, if (it <= 20) Orange else Grey)
            }
        }
        Column(
            Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Line(if (model.useFeet) "AGL ft" else "AGL m", 14, Grey)
            // As large as fits: smaller for long numbers, so they stay on one line on the round screen.
            val size = when { height.length <= 3 -> 90; height.length == 4 -> 64; else -> 52 }
            Line(height, size, if (model.fresh) Color.White else Grey, bold = true)
            if (climbText != null) Line(climbText, 22, climbColour)
            // Its own line under the climb, so the two never overlap.
            if (footer != null) Line(footer, 13, footerColour)
        }
    }
}

@Composable
private fun WindScreen(model: FlightModel) {
    val p = model.packet.takeIf { model.fresh }
    val wind = p?.takeIf { it.windOk }
    val relative = p?.let { RelativeWind.of(it) }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Line("▲", 10, Grey)   // you, travelling up the screen
        Box(Modifier.size(92.dp).border(1.dp, Color.DarkGray, CircleShape), contentAlignment = Alignment.Center) {
            if (relative != null) WindSock(Modifier.fillMaxSize().rotate(relative.sockDeg.toFloat()))
            else Line("--", 24, Grey)
        }
        val label = when {
            relative != null -> relative.label
            wind == null -> "No wind yet"
            RelativeWind.isCalm(wind) -> "Calm"
            else -> "Not moving"
        }
        Line(label, 15, bold = true)
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Value("Wind km/h", wind?.let { kmh(it.windMs) })
            Value("Ground km/h", p?.takeIf { it.speedOk }?.let { kmh(it.groundSpeedMs) })
        }
    }
}

private fun kmh(ms: Double) = String.format(Locale.UK, "%.0f", ms * 3.6)

@Composable
private fun Value(title: String, text: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Line(text ?: "--", 24, bold = true)
        Line(title, 10, Grey)
    }
}

/** A striped sock pointing up the screen: wide mouth at the bottom, narrow tail at the top. */
@Composable
private fun WindSock(modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val mid = size.width / 2
        val mouthY = size.height / 2 + s * 0.38f
        val length = s * 0.76f
        val stripes = 5
        fun halfWidth(f: Float) = s * (0.17f - 0.11f * f)
        for (i in 0 until stripes) {
            val a = i / stripes.toFloat()
            val b = (i + 1) / stripes.toFloat()
            val path = Path().apply {
                moveTo(mid - halfWidth(a), mouthY - length * a)
                lineTo(mid + halfWidth(a), mouthY - length * a)
                lineTo(mid + halfWidth(b), mouthY - length * b)
                lineTo(mid - halfWidth(b), mouthY - length * b)
                close()
            }
            drawPath(path, if (i % 2 == 0) Orange else Color.White)
        }
    }
}

private val thresholds = listOf(20, 30, 40, 50, 70, 100)     // cm/s
private val ceilings = listOf(30, 50, 75, 100)               // ft
private val rotations = listOf(0, -90, 90)                  // degrees
private val scales = listOf(2, 5, 8)                        // m/s
private val autoEnds = listOf(5, 10, 20, 30, 0)              // min, 0 = never

private fun <T> List<T>.after(v: T): T = this[(indexOf(v) + 1) % size]

@Composable
private fun ControlsScreen(model: FlightModel, onSession: (Boolean) -> Unit) {
    var askUnpair by remember { mutableStateOf(false) }
    var askQuit by remember { mutableStateOf(false) }
    if (askQuit) LaunchedEffect(Unit) { delay(6000); askQuit = false }
    if (model.flyingNow) askQuit = false
    if (askUnpair) LaunchedEffect(Unit) { delay(6000); askUnpair = false }    // no answer: keep it
    Box(Modifier.fillMaxSize()) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item {
            // Shows what the vario reports, so it only moves once the vario has really changed.
            Toggle(
                "Vario audio", (model.packet?.varioMode ?: 0) != 0,
                enabled = model.fresh && !model.demoRunning,
            ) { model.setVarioAudio(it) }
        }
        item {
            Action("Climb trigger", String.format(Locale.UK, "%.1f m/s", model.thresholdCms / 100.0)) {
                model.thresholdCms = thresholds.after(model.thresholdCms)
            }
        }
        item {
            Action("Alert below", "${model.ceilingFt} ft") { model.ceilingFt = ceilings.after(model.ceilingFt) }
        }
        item {
            Action("Rotate screen", when (model.rotateDeg) { 0 -> "0°"; -90 -> "-90°"; else -> "+90°" }) {
                model.rotateDeg = rotations.after(model.rotateDeg)
            }
        }
        item {
            Action("Climb bar scale", "${model.climbScale} m/s") { model.climbScale = scales.after(model.climbScale) }
        }
        item { Toggle("Height in feet", model.useFeet) { model.useFeet = it } }
        item {
            Action("Quit when landed", if (model.autoEndMin == 0) "Never" else "After ${model.autoEndMin} min") {
                model.autoEndMin = autoEnds.after(model.autoEndMin)
            }
        }
        item {
            Action("Unpair vario", model.pairedVario?.let { "Paired ${model.pairedName ?: it}" } ?: "Not paired yet") {
                if (model.pairedVario != null) askUnpair = true
            }
        }
        item { Toggle("Screen stays on", model.screenStaysOn) { model.screenStaysOn = it } }
        item {
            Action(if (model.demoRunning) "Stop demo" else "Demo flight (20 s)") {
                if (model.demoRunning) model.stopDemo() else model.startDemo()
            }
        }
        item {
            // Quit ends the session and closes the app; opening the app starts it again. Not while flying.
            if (model.session) Action("Quit", if (model.flyingNow) "Not in flight" else null) {
                if (!model.flyingNow) askQuit = true
            } else Action("Start session") { onSession(true) }
        }
        item {
            val battery = listOfNotNull(
                model.watchBatteryPct?.let { "Watch $it%" },
                model.packet?.let { "Vario ${it.batteryPct}%" },
            ).joinToString("   ")
            Line(model.problem ?: battery, 12, Grey)
        }
        item {
            val context = LocalContext.current
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            Line("ParaWatch $version", 12, Grey)
        }
    }
    if (askUnpair) {
        ConfirmDialog(
            "Unpair vario?", "It then pairs with the next one found",
            onYes = { askUnpair = false; model.forgetVario() }, onNo = { askUnpair = false },
        )
    }
    if (askQuit) {
        ConfirmDialog("Quit ParaWatch?", "Ends the session", onYes = { askQuit = false; model.quit() }, onNo = { askQuit = false })
    }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    ToggleChip(
        checked = on,
        onCheckedChange = change,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        toggleControl = { Switch(checked = on, enabled = enabled) },
    )
}

/** A button; with a value, each tap steps to the next one. */
@Composable
private fun Action(label: String, value: String? = null, tap: () -> Unit) {
    Chip(
        onClick = tap,
        modifier = Modifier.fillMaxWidth(),
        colors = ChipDefaults.secondaryChipColors(),
        label = { Text(label) },
        secondaryLabel = value?.let { { Text(it) } },
    )
}
