package com.paravario.parawatch

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

class MainActivity : ComponentActivity() {
    private val model get() = (application as ParaApp).model

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { startSession() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SideEffect {
                if (model.screenStaysOn && model.session) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            // Read here so that a change recomposes this scope and the effect above runs again.
            @Suppress("UNUSED_VARIABLE") val keep = model.screenStaysOn && model.session
            val opened = remember { model.quitCount }
            LaunchedEffect(model.quitCount) { if (model.quitCount != opened) finishAndRemoveTask() }
            ParaScreens(model, onSession = { start -> if (start) requestAndStart() else FlightService.stop(this) })
        }
        if (savedInstanceState == null) requestAndStart()
    }

    private fun requestAndStart() {
        val wanted = arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        if (wanted.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) startSession()
        else askPermissions.launch(wanted)
    }

    private fun startSession() {
        val bluetooth = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        if (bluetooth.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) FlightService.start(this)
        else model.problem = "Allow Nearby devices in Settings"
    }
}
