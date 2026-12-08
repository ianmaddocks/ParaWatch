package com.paravario.parawatch

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.paravario.core.WatchPacket
import java.util.UUID

/**
 * Connects the watch directly to the vario: no phone involved. Everything runs on the main thread.
 * Only used while FlightService is running, which has already checked the Bluetooth permissions.
 */
@SuppressLint("MissingPermission")
class VarioLink(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onPacket: (WatchPacket) -> Unit,
    /** The paired vario's Bluetooth address; null: take the first vario found, then remember it. */
    private val paired: () -> String?,
    private val onPaired: (address: String, name: String?) -> Unit,
    /** The name the connected device reports for itself (read after every connection). */
    private val onName: (address: String, name: String) -> Unit,
    private val onVolume: (pct: Int) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private var running = false
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    private var command: BluetoothGattCharacteristic? = null
    private var foundName: String? = null            // advertised name, e.g. ParaVario-1A2B
    private var isVario = false                     // the current device has the watch service
    private val notAVario = mutableSetOf<String>()  // other serial gadgets advertising the same UART service

    /** A first connection that gets nowhere is dropped and the search starts again. */
    private val giveUp = Runnable { restart() }

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            notAVario.clear()
            restart()
        }
    }

    fun start() {
        if (running) return
        running = true
        context.registerReceiver(bluetoothState, IntentFilter(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED))
        scan()
    }

    fun stop() {
        if (!running) return
        running = false
        context.unregisterReceiver(bluetoothState)
        drop()
    }

    /** Vario firmware v1.22.0 or later has the volume: older firmware simply has none. */
    /** The watch's time to the vario (command 3: UTC seconds, 4 bytes, little-endian), as the last of the first requests. */
    private fun sendTime(g: BluetoothGatt) {
        val c = command ?: return
        val t = (System.currentTimeMillis() / 1000).toInt()
        val b = byteArrayOf(3, t.toByte(), (t shr 8).toByte(), (t shr 16).toByte(), (t shr 24).toByte())
        g.writeCharacteristic(c, b, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    private fun subscribeVolume(g: BluetoothGatt) {
        val c = g.getService(SERVICE)?.getCharacteristic(VOLUME) ?: return sendTime(g)
        val cccd = c.getDescriptor(CCCD) ?: return sendTime(g)
        g.setCharacteristicNotification(c, true)
        g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
    }

    /** Louder (+) or quieter (-), in steps of 5 %. */
    fun stepVolume(steps: Int) {
        val g = gatt ?: return
        val c = command ?: return
        g.writeCharacteristic(c, byteArrayOf(2, steps.coerceIn(-10, 10).toByte()), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    /** After forgetting the vario: search again for any. */
    fun research() = restart()

    fun setVarioMode(mode: Int) {
        val g = gatt ?: return
        val c = command ?: return
        g.writeCharacteristic(c, byteArrayOf(1, mode.toByte()), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    }

    private fun drop() {
        main.removeCallbacksAndMessages(null)
        if (scanning) {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            scanning = false
        }
        gatt?.close()
        gatt = null
        command = null
        isVario = false
    }

    private fun restart() {
        if (!running) return
        drop()
        main.postDelayed({ scan() }, 1000)
    }

    private fun scan() {
        if (!running || scanning) return
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) {
            onStatus("Bluetooth off")
            return
        }
        onStatus(if (notAVario.isNotEmpty()) "Update vario firmware?" else if (paired() != null) "Searching for your vario" else "Searching")
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(ADVERTISED)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, scanCallback)
        scanning = true
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            if (!scanning || device.address in notAVario) return
            val mine = paired()
            if (mine != null && device.address != mine) return      // someone else's vario
            adapter?.bluetoothLeScanner?.stopScan(this)
            scanning = false
            foundName = result.scanRecord?.deviceName
            onStatus("Connecting")
            connect(device, waitForIt = false)
            main.postDelayed(giveUp, 15_000)
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            onStatus("Search failed")
            main.postDelayed({ scan() }, 10_000)
        }
    }

    private fun connect(device: BluetoothDevice, waitForIt: Boolean) {
        gatt = device.connectGatt(
            context, waitForIt, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, main,
        )
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) return
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                onStatus("Connected")
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
                main.removeCallbacks(giveUp)
                main.postDelayed(giveUp, 15_000)
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (isVario) {
                    // Lost a working link: leave a connection pending until the vario is back.
                    val device = g.device
                    g.close()
                    command = null
                    onStatus("Link lost")
                    connect(device, waitForIt = true)
                } else {
                    restart()
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) return restart()
            val service = g.getService(SERVICE)
            val data = service?.getCharacteristic(DATA)
            val cccd = data?.getDescriptor(CCCD)
            if (data == null || cccd == null) {
                // Not a vario, or old firmware: let go and look for another.
                notAVario.add(g.device.address)
                return restart()
            }
            isVario = true
            if (paired() == null) onPaired(g.device.address, foundName ?: g.device.name)
            command = service.getCharacteristic(COMMAND)
            g.setCharacteristicNotification(data, true)
            g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt) return
            // Subscribed: nothing left that could hang. Otherwise there would be no data: start again.
            if (status != BluetoothGatt.GATT_SUCCESS) return restart()
            main.removeCallbacks(giveUp)
            // One request at a time: subscribed to the data, now the name, then the volume.
            if (d.characteristic.uuid == VOLUME) {
                g.getService(SERVICE)?.getCharacteristic(VOLUME)?.let { g.readCharacteristic(it) }
                return
            }
            val name = g.getService(GAP)?.getCharacteristic(DEVICE_NAME)
            if (name == null || !g.readCharacteristic(name)) subscribeVolume(g)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (g !== gatt || status != BluetoothGatt.GATT_SUCCESS) return
            if (c.uuid == VOLUME) {
                value.firstOrNull()?.let { onVolume(it.toInt() and 0xff) }
                sendTime(g)
                return
            }
            if (c.uuid != DEVICE_NAME) return
            value.toString(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }?.let { onName(g.device.address, it) }
            subscribeVolume(g)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (g !== gatt) return
            if (c.uuid == VOLUME) {
                value.firstOrNull()?.let { onVolume(it.toInt() and 0xff) }
                return
            }
            if (c.uuid != DATA) return
            WatchPacket.decode(value)?.let(onPacket)
        }
    }

    private companion object {
        // The vario advertises the UART service (FlyGaggle's feed); the watch service sits beside it.
        val ADVERTISED: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val SERVICE: UUID = UUID.fromString("7A1E0001-5D3B-4C8E-9F21-6B0A2D9C4E10")
        val DATA: UUID = UUID.fromString("7A1E0002-5D3B-4C8E-9F21-6B0A2D9C4E10")
        val COMMAND: UUID = UUID.fromString("7A1E0003-5D3B-4C8E-9F21-6B0A2D9C4E10")
        val VOLUME: UUID = UUID.fromString("7A1E0004-5D3B-4C8E-9F21-6B0A2D9C4E10")
        val GAP: UUID = UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
        val DEVICE_NAME: UUID = UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
