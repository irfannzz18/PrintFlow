package com.printflow.connector

import android.Manifest
import android.app.Activity
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.core.view.WindowCompat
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
    private var leCallback: ScanCallback? = null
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
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = 0xFFF5F6F0.toInt()
        window.navigationBarColor = 0xFFF5F6F0.toInt()
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        screen()
        requestPermissionsIfNeeded()
    }

    private fun screen() {
        val root = LinearLayout(this).apply { orientation = 1; setPadding(22,24,22,28); setBackgroundColor(0xFFF5F6F0.toInt()) }
        val header = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.printflow_logo); layoutParams = LinearLayout.LayoutParams(62,62) })
        val brand = LinearLayout(this).apply { orientation = 1; setPadding(12,0,0,0) }
        brand.addView(TextView(this).apply { text = "PrintFlow Connector"; textSize = 21f; setTextColor(0xFF151A12.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        brand.addView(TextView(this).apply { text = "S H O P   P R I N T E R   L I N K"; textSize = 10f; setTextColor(0xFF73796D.toInt()) })
        header.addView(brand, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(TextView(this).apply { text = "●  ONLINE"; textSize = 11f; setTextColor(0xFF75A91B.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        root.addView(header)
        val hero = LinearLayout(this).apply { orientation = 1; setPadding(24,24,24,22); background = GradientDrawable().apply { setColor(0xFF151A10.toInt()); cornerRadius = 30f } }
        hero.addView(TextView(this).apply { text = "P R I N T E R   C O N N E C T O R"; textSize = 10f; setTextColor(0xFF9CA48F.toInt()) })
        hero.addView(TextView(this).apply { text = "Connect once.\nReceive print jobs."; textSize = 31f; setTextColor(0xFFF7FBEF.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,18,0,10) })
        hero.addView(TextView(this).apply { text = "Connect the shop printer, display its unique QR code, and receive customer files through the internet."; textSize = 14f; setTextColor(0xFFC5CBBB.toInt()); setPadding(0,0,0,18) })
        hero.addView(Button(this).apply { text = "⌁   Connect printer"; isAllCaps = false; textSize = 17f; setTextColor(0xFF10140D.toInt()); background = GradientDrawable().apply { setColor(0xFFC4F53A.toInt()); cornerRadius = 18f }; setOnClickListener { discover() } })
        status = TextView(this).apply { text = "Select Connect printer to find nearby devices."; textSize = 11f; setTextColor(0xFFD0D6C8.toInt()); setPadding(0,12,0,0) }
        hero.addView(status)
        root.addView(hero, LinearLayout.LayoutParams(-1,-2).apply { topMargin = 22; bottomMargin = 18 })
        val scanTitle = TextView(this).apply { text = "AVAILABLE PRINTERS"; textSize = 10f; letterSpacing = .18f; setTextColor(0xFF777D72.toInt()); setPadding(4,4,4,8) }
        root.addView(scanTitle)
        deviceList = LinearLayout(this).apply { orientation = 1 }
        root.addView(deviceList)
        val queueTitle = TextView(this).apply { text = "CONNECTED PRINTERS"; textSize = 10f; letterSpacing = .18f; setTextColor(0xFF777D72.toInt()); setPadding(4,18,4,8) }
        root.addView(queueTitle)
        connectedList = LinearLayout(this).apply { orientation = 1 }
        root.addView(connectedList)
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root) })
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
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_FOUND), Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_FOUND))
            val leScanner = bt.bluetoothLeScanner
            if (leScanner != null) {
                leCallback?.let { try { leScanner.stopScan(it) } catch (_: Exception) {} }
                leCallback = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult) {
                        val found = result.device
                        if (found != null) { devices[found.address] = found; renderDevices() }
                    }
                    override fun onBatchScanResults(results: MutableList<ScanResult>) {
                        results.forEach { result -> result.device?.let { devices[it.address] = it } }
                        renderDevices()
                    }
                }
                leCallback?.let { leScanner.startScan(it) }
            }
            if (bt.startDiscovery()) status.text = "Scanning nearby Bluetooth devices…"
            else status.text = "Showing paired devices and BLE scan results."
        } catch (e: Exception) { status.text = "Bluetooth permission or adapter issue: " + (e.message ?: "") }
    }

    private fun renderDevices() {
        runOnUiThread {
            deviceList.removeAllViews()
            if (devices.isEmpty()) deviceList.addView(TextView(this).apply { text = "No nearby devices yet. Turn on Bluetooth and tap Connect printer to scan."; textSize = 13f; setTextColor(0xFF73796D.toInt()); setPadding(8,12,8,12) })
            devices.values.forEach { d ->
                val row = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL; setPadding(12,8,10,8); background = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = 16f; setStroke(1,0xFFE5E8E0.toInt()) } }
                row.addView(TextView(this).apply { text = (d.name ?: "Bluetooth device") + "\n" + d.address; textSize = 14f; setTextColor(0xFF151A12.toInt()); setPadding(14,12,8,12) }, LinearLayout.LayoutParams(0,-2,1f))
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
                runOnUiThread { status.text = "Could not connect. Check that the printer is powered on and supports Bluetooth printing." }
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
                prefs.edit().putString(address, lines.joinToString("\n")).apply()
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
            connectedList.addView(TextView(this).apply { text = "No printer connected yet."; textSize = 13f; setTextColor(0xFF73796D.toInt()); setPadding(4,12,4,12) })
            return
        }
        sockets.keys.toList().forEach { address ->
            val d = devices[address]
            val shop = shopIds[address] ?: ""
            val card = LinearLayout(this).apply { orientation = 1; setPadding(18,18,18,18); background = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = 24f; setStroke(1,0xFFE5E8E0.toInt()) } }
            val row = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply { text = "●  " + (d?.name ?: "Shop printer"); textSize = 16f; setTextColor(0xFF151A12.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(0,-2,1f))
            row.addView(Button(this).apply { text = "Disconnect"; isAllCaps = false; textSize = 11f; setOnClickListener {
                Thread { try { sockets.remove(address)?.close() } catch (_: Exception) {}
                    runOnUiThread { status.text = "Printer disconnected."; renderConnected(); renderDevices() }
                }.start()
            } })
            card.addView(row)
            card.addView(TextView(this).apply { text = shop.ifBlank { address }; textSize = 12f; setTextColor(0xFF78A51B.toInt()); setPadding(0,6,0,8) })
            if (shop.isNotBlank()) qrBitmap(api + "/?shop=" + shop)?.let { bitmap ->
                card.addView(ImageView(this).apply { setImageBitmap(bitmap); setPadding(10,10,10,10); background = GradientDrawable().apply { setColor(-1); cornerRadius = 16f }; layoutParams = LinearLayout.LayoutParams(220,220).apply { gravity = Gravity.CENTER; topMargin = 8; bottomMargin = 8 } })
            }
            val historyHeader = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
            historyHeader.addView(TextView(this).apply { text = "PRINT HISTORY"; textSize = 10f; letterSpacing = .16f; setTextColor(0xFF777D72.toInt()) }, LinearLayout.LayoutParams(0,-2,1f))
            historyHeader.addView(Button(this).apply { text = "Refresh"; isAllCaps = false; textSize = 11f; setOnClickListener { if (shop.isNotBlank()) Thread { loadHistory(address, shop) }.start() } })
            card.addView(historyHeader)
            card.addView(TextView(this).apply { text = prefs.getString(address,"")?.ifBlank { "No print jobs yet." } ?: "No print jobs yet."; textSize = 12f; setTextColor(0xFF353B31.toInt()); setPadding(0,6,0,2) })
            connectedList.addView(card, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = 14 })
        }
    }

    override fun onDestroy() {
        try { if (adapter?.isDiscovering == true) adapter?.cancelDiscovery() } catch (_: Exception) {}
        try { leCallback?.let { adapter?.bluetoothLeScanner?.stopScan(it) } } catch (_: Exception) {}
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}