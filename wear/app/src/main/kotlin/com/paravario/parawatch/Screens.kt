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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.ToggleChip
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
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                when (page) {
                    0 -> Box { Rim(model); AltitudeScreen(model) }
                    1 -> Box { Rim(model); WindScreen(model) }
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
        markers.lzDeg?.let { marker(it, 22.dp.toPx(), 16.dp.toPx(), Green) }
        markers.windDeg?.let { marker(it, 12.dp.toPx(), 11.dp.toPx(), Orange) }   // smaller, drawn on top
    }
}

@Composable
private fun AltitudeScreen(model: FlightModel) {
    val p = model.packet.takeIf { model.fresh }
    val height = p?.takeIf { it.aglOk }?.let {
        String.format(Locale.UK, "%.0f", if (model.useFeet) it.aglM / FOOT_M else it.aglM)
    } ?: "--"
    val footer = when {
        model.demoRunning -> "DEMO - not real"
        !model.session -> model.problem ?: "No session"
        !model.fresh -> if (model.status == "Connected") "No data" else model.status
        model.armed -> "ALERT ARMED"
        model.hapticsOn -> "Connected"
        else -> "Haptics off"
    }
    val footerColour = when {
        model.demoRunning || !model.fresh || !model.session || !model.hapticsOn -> Orange
        model.armed -> Yellow
        else -> Grey
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Line(if (model.useFeet) "AGL ft" else "AGL m", 16, Grey)
        // Smaller for long numbers, so they stay on one line on the round screen.
        Line(height, if (height.length > 4) 52 else 68, if (model.fresh) Color.White else Grey, bold = true)
        if (p != null && p.baroOk) {
            Line(String.format(Locale.UK, "%+.1f m/s", p.climbMs), 20, if (p.climbMs >= 0) Green else Red)
        }
        Line(footer, 13, footerColour)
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
        Line(relative?.label ?: if (wind == null) "No wind yet" else "Not moving", 15, bold = true)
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

private fun <T> List<T>.after(v: T): T = this[(indexOf(v) + 1) % size]

@Composable
private fun ControlsScreen(model: FlightModel, onSession: (Boolean) -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item {
            // Shows what the vario reports, so it only moves once the vario has really changed.
            Toggle(
                "Vario audio", (model.packet?.varioMode ?: 0) != 0,
                enabled = model.fresh && !model.demoRunning,
            ) { model.setVarioAudio(it) }
        }
        item { Toggle("Haptics", model.hapticsOn) { model.hapticsOn = it } }
        item {
            Action("Climb trigger", String.format(Locale.UK, "%.1f m/s", model.thresholdCms / 100.0)) {
                model.thresholdCms = thresholds.after(model.thresholdCms)
            }
        }
        item {
            Action("Alert below", "${model.ceilingFt} ft") { model.ceilingFt = ceilings.after(model.ceilingFt) }
        }
        item { Toggle("Height in feet", model.useFeet) { model.useFeet = it } }
        item { Toggle("Screen stays on", model.screenStaysOn) { model.screenStaysOn = it } }
        item { Action("Test buzz") { model.testBuzz() } }
        item {
            Action(if (model.demoRunning) "Stop demo" else "Demo flight (20 s)") {
                if (model.demoRunning) model.stopDemo() else model.startDemo()
            }
        }
        item { Action(if (model.session) "End session" else "Start session") { onSession(!model.session) } }
        item { Line(model.problem ?: model.packet?.let { "Vario battery ${it.batteryPct}%" } ?: "", 12, Grey) }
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
