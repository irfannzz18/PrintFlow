package com.printflow.connector

import android.Manifest
import android.app.Activity
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import org.json.JSONObject
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MainActivity : Activity() {
    private val api = "https://printflow-6gzw.onrender.com"
    private val adapter by lazy { BluetoothAdapter.getDefaultAdapter() }
    private val sockets = ConcurrentHashMap<String, BluetoothSocket>()
    private val devices = linkedMapOf<String, BluetoothDevice>()
    private val shopIds = ConcurrentHashMap<String, String>()
    private lateinit var deviceList: LinearLayout
    private lateinit var connectedList: LinearLayout
    private lateinit var status: TextView
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val prefs by lazy { getSharedPreferences("printer_job_history", MODE_PRIVATE) }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                val d = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") (intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE) as? BluetoothDevice)
                if (d != null) { devices[d.address] = d; renderDevices() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen()
        requestPermissionsIfNeeded()
    }

    private fun screen() {
        val root = LinearLayout(this).apply { orientation = 1; setPadding(22,24,22,20); setBackgroundColor(0xFF0C140F.toInt()) }
        root.addView(ImageView(this).apply { setImageResource(R.drawable.printflow_logo); contentDescription = "PrintFlow logo"; layoutParams = LinearLayout.LayoutParams(60,60) })
        root.addView(TextView(this).apply { text = "PrintFlow Connector"; textSize = 25f; setTextColor(-1) })
        root.addView(TextView(this).apply { text = "BLUETOOTH PRINTERS"; textSize = 12f; setTextColor(0xFFC4F53A.toInt()); setPadding(0,20,0,8) })
        status = TextView(this).apply { text = "Find nearby Bluetooth printers."; setTextColor(0xFFCAD4CC.toInt()); textSize = 14f }
        root.addView(status)
        root.addView(Button(this).apply { text = "Find Bluetooth devices"; setOnClickListener { discover() } })
        deviceList = LinearLayout(this).apply { orientation = 1 }
        root.addView(deviceList)
        root.addView(TextView(this).apply { text = "CONNECTED PRINTERS"; textSize = 12f; setTextColor(0xFFC4F53A.toInt()); setPadding(0,22,0,8) })
        connectedList = LinearLayout(this).apply { orientation = 1 }
        root.addView(connectedList)
        setContentView(ScrollView(this).apply { addView(root) })
        renderConnected()
    }

    private fun requestPermissionsIfNeeded() {
        val needed = if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        else if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            listOf(Manifest.permission.ACCESS_FINE_LOCATION) else emptyList()
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 41)
    }

    private fun discover() {
        val bt = adapter
        if (bt == null) { status.text = "Bluetooth is not available on this phone."; return }
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) { requestPermissionsIfNeeded(); return }
        try {
            devices.clear()
            bt.bondedDevices.forEach { devices[it.address] = it }
            renderDevices()
            if (bt.isDiscovering) bt.cancelDiscovery()
            try { unregisterReceiver(receiver) } catch (_: Exception) {}
            registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_FOUND))
            if (bt.startDiscovery()) status.text = "Scanning nearby devices…"
            else status.text = "Showing paired devices. Check Bluetooth is enabled to scan."
        } catch (e: Exception) { status.text = "Bluetooth permission or adapter issue: " + (e.message ?: "") }
    }

    private fun renderDevices() {
        runOnUiThread {
            deviceList.removeAllViews()
            if (devices.isEmpty()) deviceList.addView(TextView(this).apply { text = "No devices found."; setTextColor(-1) })
            devices.values.forEach { d ->
                val row = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
                row.addView(TextView(this).apply { text = (d.name ?: "Bluetooth device") + "\n" + d.address; setTextColor(-1) }, LinearLayout.LayoutParams(0,-2,1f))
                row.addView(Button(this).apply { text = if (sockets.containsKey(d.address)) "Connected" else "Connect"; isEnabled = !sockets.containsKey(d.address); setOnClickListener { connect(d) } })
                deviceList.addView(row)
            }
        }
    }

    private fun connect(device: BluetoothDevice) {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) { requestPermissionsIfNeeded(); return }
        status.text = "Connecting to " + (device.name ?: device.address) + "…"
        Thread {
            var socket: BluetoothSocket? = null
            try {
                adapter?.cancelDiscovery()
                socket = device.createRfcommSocketToServiceRecord(spp)
                socket.connect()
                sockets[device.address] = socket
                val shop = registerShop(device)
                if (shop.isNotBlank()) { shopIds[device.address] = shop; loadHistory(device.address, shop) }
                runOnUiThread { status.text = "Connected: " + (device.name ?: device.address); renderDevices(); renderConnected() }
            } catch (e: Exception) {
                try { socket?.close() } catch (_: Exception) {}
                runOnUiThread { status.text = "Connection failed. This printer may need BLE or its manufacturer's protocol." }
            }
        }.start()
    }

    private fun registerShop(device: BluetoothDevice): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(api + "/api/connector/register").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true; connectTimeout = 15000; readTimeout = 15000
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().put("displayName", device.name ?: "PrintFlow Printer")
                .put("printerType", "bluetooth").put("printerAddress", device.address).toString()
            conn.outputStream.use { it.write(body.toByteArray()) }
            if (conn.responseCode !in 200..299) "" else JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optString("shopId")
        } catch (_: Exception) { "" } finally { conn?.disconnect() }
    }

    private fun loadHistory(address: String, shop: String) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(api + "/api/shops/" + shop + "/jobs").openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000; readTimeout = 12000
            }
            if (conn.responseCode in 200..299) {
                val rows = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                val lines = ArrayList<String>()
                for (i in 0 until rows.length()) {
                    val job = rows.getJSONObject(i)
                    lines.add(job.optString("fileName", "Print job") + " · " + job.optString("status", "queued"))
                }
                prefs.edit().putString(address, lines.joinToString("\\n")).apply()
                runOnUiThread { renderConnected() }
            }
        } catch (_: Exception) {
        } finally { conn?.disconnect() }
    }

    private fun qrBitmap(value: String): Bitmap? = try {
        val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 320, 320)
        Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888).also { b ->
            for (x in 0 until 320) for (y in 0 until 320) b.setPixel(x,y,if(matrix[x,y]) 0xFF080A06.toInt() else -1)
        }
    } catch (_: Exception) { null }

    private fun renderConnected() {
        connectedList.removeAllViews()
        if (sockets.isEmpty()) {
            connectedList.addView(TextView(this).apply { text = "No connected printers yet."; setTextColor(0xFFCAD4CC.toInt()) })
            return
        }
        sockets.keys.toList().forEach { address ->
            val d = devices[address]
            val shop = shopIds[address] ?: ""
            val card = LinearLayout(this).apply { orientation = 1; setPadding(14,14,14,14); setBackgroundColor(0xFF1B271F.toInt()) }
            card.addView(TextView(this).apply { text = d?.name ?: "Bluetooth printer"; textSize = 18f; setTextColor(-1) })
            card.addView(TextView(this).apply { text = address + " · Connected"; textSize = 12f; setTextColor(0xFFC4F53A.toInt()) })
            if (shop.isNotBlank()) {
                card.addView(TextView(this).apply { text = "Customer QR · " + shop; setTextColor(-1); setPadding(0,10,0,4) })
                qrBitmap(api + "/?shop=" + shop)?.let { bitmap -> card.addView(ImageView(this).apply { setImageBitmap(bitmap); layoutParams = LinearLayout.LayoutParams(220,220).apply { gravity = Gravity.CENTER } }) }
            } else card.addView(TextView(this).apply { text = "QR registration failed. Reconnect when internet is available."; setTextColor(0xFFFFCC80.toInt()) })
            card.addView(TextView(this).apply { text = "History for this printer"; setTextColor(-1); setPadding(0,8,0,4) })
            card.addView(TextView(this).apply { text = prefs.getString(address,"")?.ifBlank { "No completed print jobs recorded yet." } ?: "No completed print jobs recorded yet."; setTextColor(0xFFCAD4CC.toInt()) })
            card.addView(Button(this).apply {
                text = "Disconnect"
                setOnClickListener {
                    Thread { try { sockets.remove(address)?.close() } catch (_: Exception) {}
                        runOnUiThread { status.text = "Disconnected " + address; renderConnected(); renderDevices() }
                    }.start()
                }
            })
            connectedList.addView(card, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = 14 })
        }
    }

    override fun onDestroy() {
        try { if (adapter?.isDiscovering == true) adapter?.cancelDiscovery() } catch (_: Exception) {}
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}