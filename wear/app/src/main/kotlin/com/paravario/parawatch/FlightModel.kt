package com.paravario.parawatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.paravario.core.AutoEnd
import com.paravario.core.ClimbAlert
import com.paravario.core.DemoFlight
import com.paravario.core.FOOT_M
import com.paravario.core.LinkMonitor
import com.paravario.core.WatchPacket

/** Holds the latest reading and the watch's own settings, and decides when to vibrate. Main thread only. */
class FlightModel(private val context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val haptics = Haptics(context)
    private val main = Handler(Looper.getMainLooper())
    private val link = VarioLink(
        context, { status = it }, ::receiveFromVario,
        paired = { pairedVario },
        onPaired = { address, name ->
            pairedName = name
            pairedVario = address
        },
        onVolume = { varioVolume = it; volumeShownAt = SystemClock.elapsedRealtime() },
        onName = { address, name ->
            if (address == pairedVario && name != pairedName) {
                pairedName = name
                savePairedName()
            }
        },
    )

    /** The vario this watch belongs to, once it has connected to one. */
    private var pairedState by mutableStateOf(prefs.getString("pairedVario", null))
    var pairedVario: String?
        get() = pairedState
        private set(v) {
            pairedState = v
            if (v == null) pairedName = null
            savePairedName()
            prefs.edit { putString("pairedVario", v) }
        }

    /** The paired vario's name as it advertises itself, for the switches screen. */
    var pairedName by mutableStateOf(prefs.getString("pairedName", null))
        private set
    private fun savePairedName() = prefs.edit { putString("pairedName", pairedName) }

    /** To use another vario: the next one found is paired instead. */
    fun forgetVario() {
        pairedVario = null
        if (session) link.research()
    }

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
    var watchBatteryPct by mutableStateOf<Int?>(null)
        private set

    private var feetState by mutableStateOf(prefs.getBoolean("feet", true))
    private var screenState by mutableStateOf(prefs.getBoolean("screenOn", false))
    private var thresholdState by mutableStateOf(prefs.getInt("thresholdCms", 30))
    private var ceilingState by mutableStateOf(prefs.getInt("ceilingFt", 50))
    private var autoEndState by mutableStateOf(prefs.getInt("autoEndMin", 20))
    private var scaleState by mutableStateOf(prefs.getInt("climbScale", 5))
    private var rotateState by mutableStateOf(prefs.getInt("rotateDeg", 0))

    /** Turns the height and wind screens, for reading with the arm raised: 0, -90 or +90 degrees. */
    var rotateDeg: Int
        get() = rotateState
        set(v) { rotateState = v; prefs.edit { putInt("rotateDeg", v) } }

    /** The vario's volume, %; null with older vario firmware or before it has said. */
    var varioVolume by mutableStateOf<Int?>(null)
        private set
    /** When the volume last changed, so the screen can show it for a moment. */
    var volumeShownAt by mutableStateOf(0L)
        private set

    /** From the bezel: + louder, - quieter, 5 % a step. */
    fun stepVolume(steps: Int) {
        if (!fresh || demoRunning) return
        link.stepVolume(steps)
        // No tick at the ends (0 and 100 %), so you feel when it will go no further.
        val v = varioVolume
        if (v == null || (steps > 0 && v < 100) || (steps < 0 && v > 0)) haptics.tick()
    }

    /** Climb bar: m/s at its ends. */
    var climbScale: Int
        get() = scaleState
        set(v) { scaleState = v; prefs.edit { putInt("climbScale", v) } }

    /** Minutes on the ground before the session ends by itself; 0 = never. */
    var autoEndMin: Int
        get() = autoEndState
        set(v) { autoEndState = v; prefs.edit { putInt("autoEndMin", v) }; autoEnd.timeoutS = timeout() }

    /** Goes up each time the app should close (the screen watches it). */
    var quitCount by mutableStateOf(0)
        private set

    private fun timeout() = autoEndMin.takeIf { it > 0 }?.let { it * 60.0 }
    private val autoEnd = AutoEnd(null)

    /** Long press or ground timeout: ends the session and closes the app. False while flying. */
    val flyingNow: Boolean get() = fresh && packet?.flying == true

    fun quit(): Boolean {
        if (flyingNow) return false
        FlightService.stop(context)
        quitCount += 1
        return true
    }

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

    init {
        apply()
        // Sticky broadcast: delivers the current level at once, then on every change.
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) watchBatteryPct = level * 100 / scale
            }
        }, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    val armed: Boolean
        get() = fresh && session && packet?.let { alert.isArmed(it) } == true

    /** Off mutes the vario; on puts back the mode (auto or on) it last had. */
    fun setVarioAudio(on: Boolean) = link.setVarioMode(if (on) lastAudibleMode else 0)

    // Session: from FlightService, which keeps the watch awake while it runs.

    fun startSession() {
        if (session) return
        session = true
        problem = null
        if (!demoRunning) resetReadings()
        autoEnd.timeoutS = timeout()
        autoEnd.start(now)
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
        autoEnd.packet(p.flying, now)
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
        if (alert.update(p, time)) haptics.climb()
    }

    private val staleCheck = object : Runnable {
        override fun run() {
            if (!demoRunning) {
                val warn = monitor.check(now)
                fresh = monitor.fresh
                if (warn) haptics.lost()
                if (session && autoEnd.due(now)) { quit(); return }
            }
            main.postDelayed(this, 500)
        }
    }

    private fun apply() {
        alert.thresholdMs = thresholdCms / 100.0
        alert.ceilingM = ceilingFt * FOOT_M
    }
}
