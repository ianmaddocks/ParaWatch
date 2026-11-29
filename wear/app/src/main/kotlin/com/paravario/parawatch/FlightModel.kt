package com.paravario.parawatch

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.paravario.core.ClimbAlert
import com.paravario.core.DemoFlight
import com.paravario.core.FOOT_M
import com.paravario.core.LinkMonitor
import com.paravario.core.WatchPacket

/** Holds the latest reading and the watch's own settings, and decides when to vibrate. Main thread only. */
class FlightModel(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val haptics = Haptics(context)
    private val main = Handler(Looper.getMainLooper())
    private val link = VarioLink(context, { status = it }, ::receiveFromVario)

    var packet by mutableStateOf<WatchPacket?>(null)
        private set
    var fresh by mutableStateOf(false)
        private set
    var status by mutableStateOf("Starting")
        private set
    var session by mutableStateOf(false)
        private set
    var demoRunning by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)

    private var hapticsState by mutableStateOf(prefs.getBoolean("haptics", true))
    private var feetState by mutableStateOf(prefs.getBoolean("feet", true))
    private var screenState by mutableStateOf(prefs.getBoolean("screenOn", false))
    private var thresholdState by mutableStateOf(prefs.getInt("thresholdCms", 30))
    private var ceilingState by mutableStateOf(prefs.getInt("ceilingFt", 50))

    var hapticsOn: Boolean
        get() = hapticsState
        set(v) { hapticsState = v; prefs.edit { putBoolean("haptics", v) } }
    var useFeet: Boolean
        get() = feetState
        set(v) { feetState = v; prefs.edit { putBoolean("feet", v) } }
    var screenStaysOn: Boolean
        get() = screenState
        set(v) { screenState = v; prefs.edit { putBoolean("screenOn", v) } }
    var thresholdCms: Int
        get() = thresholdState
        set(v) { thresholdState = v; prefs.edit { putInt("thresholdCms", v) }; apply() }
    var ceilingFt: Int
        get() = ceilingState
        set(v) { ceilingState = v; prefs.edit { putInt("ceilingFt", v) }; apply() }

    private var alert = ClimbAlert()
    private var monitor = LinkMonitor()
    private var lastAudibleMode = prefs.getInt("lastAudibleMode", 1)
    private val now get() = SystemClock.elapsedRealtime() / 1000.0

    init { apply() }

    val armed: Boolean
        get() = fresh && hapticsOn && session && packet?.let { alert.isArmed(it) } == true

    fun testBuzz() = haptics.climb()

    /** Off mutes the vario; on puts back the mode (auto or on) it last had. */
    fun setVarioAudio(on: Boolean) = link.setVarioMode(if (on) lastAudibleMode else 0)

    // Session: from FlightService, which keeps the watch awake while it runs.

    fun startSession() {
        if (session) return
        session = true
        problem = null
        if (!demoRunning) resetReadings()
        link.start()
        main.post(staleCheck)
    }

    fun stopSession() {
        if (!session) return
        session = false
        link.stop()
        main.removeCallbacks(staleCheck)
        stopDemo()
        resetReadings()         // ending on purpose is not a lost link: no warning
        status = "No session"
    }

    // Demo flight: the real alert logic and vibration, fed with made-up readings.

    private var demoStep = 0
    private val demoTick = object : Runnable {
        override fun run() {
            val p = DemoFlight.packet(demoStep) ?: return stopDemo()
            demoStep += 1
            receive(p)
            main.postDelayed(this, (DemoFlight.STEP_S * 1000).toLong())
        }
    }

    fun startDemo() {
        if (demoRunning || (fresh && packet?.flying == true)) return
        resetReadings()
        demoRunning = true
        demoStep = 0
        main.post(demoTick)
    }

    fun stopDemo() {
        if (!demoRunning) return
        main.removeCallbacks(demoTick)
        demoRunning = false
        resetReadings()
    }

    private fun resetReadings() {
        alert = ClimbAlert()
        apply()
        monitor = LinkMonitor()
        packet = null
        fresh = false
    }

    // Readings

    private fun receiveFromVario(p: WatchPacket) {
        if (demoRunning) {
            if (!p.flying) return
            stopDemo()          // a real flight always wins
        }
        if (p.varioMode != 0 && p.varioMode != lastAudibleMode) {
            lastAudibleMode = p.varioMode
            prefs.edit { putInt("lastAudibleMode", p.varioMode) }
        }
        receive(p)
    }

    private fun receive(p: WatchPacket) {
        val time = now
        packet = p
        fresh = true
        monitor.received(p.flying, time)
        if (alert.update(p, time) && hapticsOn) haptics.climb()
    }

    private val staleCheck = object : Runnable {
        override fun run() {
            if (!demoRunning) {
                val warn = monitor.check(now)
                fresh = monitor.fresh
                if (warn && hapticsOn) haptics.lost()
            }
            main.postDelayed(this, 500)
        }
    }

    private fun apply() {
        alert.thresholdMs = thresholdCms / 100.0
        alert.ceilingM = ceilingFt * FOOT_M
    }
}
