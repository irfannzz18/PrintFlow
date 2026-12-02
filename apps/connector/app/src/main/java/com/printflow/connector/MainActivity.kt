package com.printflow.connector

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import java.util.UUID

class MainActivity : Activity() {
    private val adapter: BluetoothAdapter? by lazy { BluetoothAdapter.getDefaultAdapter() }
    private val devices = mutableListOf<BluetoothDevice>()
    private var connected: BluetoothSocket? = null
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = 1
            setPadding(28, 36, 28, 24)
            setBackgroundColor(0xFF101713.toInt())
        }
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.printflow_logo)
            contentDescription = "PrintFlow logo"
            layoutParams = LinearLayout.LayoutParams(76, 76)
        })
        root.addView(TextView(this).apply {
            text = "PrintFlow Connector"
            textSize = 26f
            setTextColor(0xFFFFFFFF.toInt())
        })
        root.addView(TextView(this).apply {
            text = "PAIR A SHOP PRINTER"
            textSize = 12f
            setTextColor(0xFF6BE39A.toInt())
            setPadding(0, 12, 0, 22)
        })
        status = TextView(this).apply {
            text = "Find a paired Bluetooth printer to begin."
            textSize = 15f
            setTextColor(-1)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Find paired Bluetooth printers"
            setOnClickListener { discoverPaired() }
        })
        list = LinearLayout(this).apply { orientation = 1 }
        root.addView(list)
        root.addView(Button(this).apply {
            text = "Disconnect printer"
            setOnClickListener {
                try { connected?.close() } catch (_: Exception) {}
                connected = null
                status.text = "Printer disconnected."
            }
        })
        setContentView(ScrollView(this).apply { addView(root) })
        requestBtPermissions()
    }

    private fun requestBtPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            val permissions = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (permissions.isNotEmpty()) requestPermissions(permissions.toTypedArray(), 41)
        }
    }

    private fun discoverPaired() {
        if (adapter == null) {
            status.text = "This phone has no Bluetooth adapter."
            return
        }
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestBtPermissions()
            return
        }
        devices.clear()
        list.removeAllViews()
        try {
            devices.addAll(adapter!!.bondedDevices)
            if (devices.isEmpty()) status.text = "No paired printers found. Pair the printer in Android Bluetooth settings, then refresh."
            devices.forEach { device ->
                list.addView(Button(this).apply {
                    text = device.name ?: device.address
                    setOnClickListener { connect(device) }
                })
            }
        } catch (e: Exception) {
            status.text = "Bluetooth permission required: ${e.message}"
        }
    }

    private fun connect(device: BluetoothDevice) {
        Thread {
            try {
                val socket = device.createRfcommSocketToServiceRecord(spp)
                socket.connect()
                connected = socket
                runOnUiThread {
                    status.text = "Connected: ${device.name ?: device.address}. This connection supports Bluetooth SPP printers; other printer protocols need their vendor driver."
                }
            } catch (_: Exception) {
                runOnUiThread {
                    status.text = "Could not connect using Bluetooth SPP. This printer may use BLE or a vendor-specific protocol."
                }
            }
        }.start()
    }
}