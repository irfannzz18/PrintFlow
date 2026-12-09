package com.printflow.customer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.activity.result.contract.ActivityResultContracts
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val api = "https://printflow-6gzw.onrender.com"
    private var shop = ""
    private var side = "single"
    private var colour = "bw"
    private var paper = "A4"
    private var file: Uri? = null
    private var fileName = ""
    private var mime = "*/*"
    private var cash = false
    private lateinit var root: LinearLayout
    private lateinit var status: TextView

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        if (raw.isNullOrBlank()) {
            home()
            Toast.makeText(this, "Scan cancelled. You can scan again from Home.", Toast.LENGTH_SHORT).show()
            return@registerForActivityResult
        }
        val code = Regex("[?&](shop|shopId)=([A-Za-z0-9-]+)").find(raw)?.groupValues?.get(2) ?: raw.trim()
        if (!code.matches(Regex("[A-Za-z0-9-]{2,20}"))) {
            home()
            Toast.makeText(this, "This is not a valid PrintFlow shop QR.", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(api + "/api/shops/" + code).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 12000; readTimeout = 12000
                }
                if (connection.responseCode !in 200..299) throw Exception("Shop QR is not registered.")
                val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                if (!data.optBoolean("available", true)) throw Exception("This shop is not accepting print jobs right now.")
                shop = code
                getSharedPreferences("printflow_customer", MODE_PRIVATE).edit().putString("last_shop", code).apply()
                runOnUiThread { options() }
            } catch (e: Exception) {
                runOnUiThread {
                    home()
                    Toast.makeText(this, e.message ?: "Could not verify this shop. Check your internet.", Toast.LENGTH_LONG).show()
                }
            } finally { connection?.disconnect() }
        }.start()
    }
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            file = uri
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            fileName = "shared-file"
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) fileName = c.getString(i) ?: fileName
            }
            mime = contentResolver.getType(uri) ?: "*/*"
            customize()
        }
    }

    private fun panel(title: String, sub: String) {
        root = LinearLayout(this).apply { orientation = 1; setPadding(20,22,20,24); setBackgroundColor(0xFF080B08.toInt()) }
        val head = LinearLayout(this).apply { orientation = 0; gravity = android.view.Gravity.CENTER_VERTICAL }
        head.addView(ImageView(this).apply { setImageResource(R.drawable.printflow_logo); layoutParams = LinearLayout.LayoutParams(58,58) })
        val brand = LinearLayout(this).apply { orientation = 1; setPadding(12,0,0,0) }
        brand.addView(TextView(this).apply { text = "PrintFlow"; textSize = 23f; setTextColor(-1); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        brand.addView(TextView(this).apply { text = "SMART PRINTING, NEAR YOU"; textSize = 9f; letterSpacing = .15f; setTextColor(0xFF9AA393.toInt()) })
        head.addView(brand)
        root.addView(head)
        root.addView(TextView(this).apply { text = title; textSize = 27f; setTextColor(-1); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,24,0,4) })
        root.addView(TextView(this).apply { text = sub; textSize = 14f; setTextColor(0xFFC3CBBE.toInt()) })
        status = TextView(this).apply { textSize = 12f; setTextColor(0xFFC4F53A.toInt()); setPadding(0,12,0,10) }
        root.addView(status)
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root) })
    }

    private fun button(label: String, click: () -> Unit) {
        root.addView(Button(this).apply {
            text = label; isAllCaps = false; textSize = 14f; setTextColor(0xFF11150D.toInt())
            background = GradientDrawable().apply { setColor(0xFFC4F53A.toInt()); cornerRadius = 16f }
            setPadding(14,12,14,12); setOnClickListener { click() }
        }, LinearLayout.LayoutParams(-1,-2).apply { topMargin = 10 })
    }
    private var lightTheme = false
    private fun home() {
        val bg = if (lightTheme) 0xFFF4F5EF.toInt() else 0xFF080B08.toInt()
        val fg = if (lightTheme) 0xFF171B14.toInt() else Color.WHITE
        val muted = if (lightTheme) 0xFF697064.toInt() else 0xFFB7C0B1.toInt()
        root = LinearLayout(this).apply { orientation = 1; setPadding(18,18,18,18); setBackgroundColor(bg) }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = 1 }
        val header = LinearLayout(this).apply { orientation = 0; gravity = android.view.Gravity.CENTER_VERTICAL }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.printflow_logo); layoutParams = LinearLayout.LayoutParams(64,64) })
        val name = LinearLayout(this).apply { orientation = 1; setPadding(12,0,0,0) }
        name.addView(TextView(this).apply { text = "PrintFlow"; textSize = 22f; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        name.addView(TextView(this).apply { text = "SMART PRINTING, NEAR YOU"; textSize = 9f; letterSpacing = .15f; setTextColor(muted) })
        header.addView(name, LinearLayout.LayoutParams(0,-2,1f))
        fun roundAction(label: String, action: () -> Unit) = TextView(this).apply {
            text = label; textSize = 21f; gravity = android.view.Gravity.CENTER; setTextColor(fg)
            background = GradientDrawable().apply { setColor(if(lightTheme) 0xFFE8EAE2.toInt() else 0xFF1C2119.toInt()); shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(56,56).apply { leftMargin = 10 }
            setOnClickListener { action() }
        }
        header.addView(roundAction("☼") { lightTheme = !lightTheme; home() })
        header.addView(roundAction("▣") {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan the PrintFlow shop QR").setBeepEnabled(false).setOrientationLocked(true))
        })
        content.addView(header)
        val hero = LinearLayout(this).apply {
            orientation = 0; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(20,20,18,20)
            background = GradientDrawable().apply { setColor(if(lightTheme) 0xFFE8EDDF.toInt() else 0xFF151C11.toInt()); cornerRadius = 30f }
        }
        val heroText = LinearLayout(this).apply { orientation = 1 }
        heroText.addView(TextView(this).apply { text = "P R I N T   M A D E   S I M P L E"; textSize = 10f; letterSpacing = .15f; setTextColor(0xFFC4F53A.toInt()) })
        heroText.addView(TextView(this).apply { text = "Your documents.\nReady when you are."; textSize = 25f; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,12,0,8) })
        heroText.addView(TextView(this).apply { text = "Choose a print option, customize your paper and collect it nearby."; textSize = 13f; setTextColor(muted) })
        hero.addView(heroText, LinearLayout.LayoutParams(0,-2,1f))
        hero.addView(ImageView(this).apply { setImageResource(R.drawable.printflow_logo); layoutParams = LinearLayout.LayoutParams(100,100).apply { leftMargin = 8 } })
        content.addView(hero, LinearLayout.LayoutParams(-1,-2).apply { topMargin = 22 })
        content.addView(TextView(this).apply { text = "Q U I C K   S T A R T"; textSize = 10f; letterSpacing = .2f; setTextColor(muted); setPadding(0,28,0,8) })
        content.addView(TextView(this).apply { text = "What do you need?"; textSize = 25f; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,0,0,14) })
        val grid = GridLayout(this).apply { columnCount = 2 }
        val choices = listOf("1" to "Single side", "2" to "Front & back", "3" to "Black & white", "4" to "Full colour")
        choices.forEachIndexed { index, choice ->
            val tile = LinearLayout(this).apply {
                orientation = 1; setPadding(16,18,14,16)
                background = GradientDrawable().apply { setColor(if(lightTheme) 0xFFFFFFFF.toInt() else 0xFF1B2019.toInt()); cornerRadius = 25f; setStroke(1,if(lightTheme) 0xFFE1E5DA.toInt() else 0xFF343A30.toInt()) }
                setOnClickListener {
                    when(index) { 0 -> { side="single"; colour="bw" }; 1 -> { side="duplex"; colour="bw" }; 2 -> { side="single"; colour="bw" }; else -> { side="single"; colour="color" } }
                    customize()
                }
            }
            tile.addView(TextView(this).apply { text = choice.first; textSize = 18f; gravity = android.view.Gravity.CENTER; setTextColor(0xFF11150D.toInt()); typeface = android.graphics.Typeface.DEFAULT_BOLD; background = GradientDrawable().apply { setColor(0xFFC4F53A.toInt()); cornerRadius = 16f }; layoutParams = LinearLayout.LayoutParams(50,50) })
            tile.addView(TextView(this).apply { text = choice.second; textSize = 15f; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,14,0,0) })
            grid.addView(tile, GridLayout.LayoutParams().apply { width=0; height=142; columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f); setMargins(5,5,5,5) })
        }
        if (shop.isNotBlank()) content.addView(grid) else {
            val scanCard = LinearLayout(this).apply { orientation = 1; setPadding(20,22,20,22); background = GradientDrawable().apply { setColor(if(lightTheme) 0xFFFFFFFF.toInt() else 0xFF1B2019.toInt()); cornerRadius = 24f; setStroke(1,if(lightTheme) 0xFFE1E5DA.toInt() else 0xFF343A30.toInt()) } }
            scanCard.addView(TextView(this).apply { text = "CONNECT TO A PRINTER SHOP"; textSize = 10f; letterSpacing = .16f; setTextColor(0xFFC4F53A.toInt()) })
            scanCard.addView(TextView(this).apply { text = "Scan the shop QR first"; textSize = 21f; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,10,0,8) })
            scanCard.addView(TextView(this).apply { text = "The shop’s connected printer, available print options and job history will appear after scanning."; textSize = 13f; setTextColor(muted) })
            scanCard.setOnClickListener { scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan the PrintFlow shop QR").setBeepEnabled(false).setOrientationLocked(true)) }
            content.addView(scanCard, LinearLayout.LayoutParams(-1,-2).apply { topMargin = 14 })
        }
        if (shop.isNotBlank()) {
            val connectedRow = LinearLayout(this).apply { orientation = 0; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(14,10,10,10); background = GradientDrawable().apply { setColor(0xFF293718.toInt()); cornerRadius = 16f } }
            connectedRow.addView(TextView(this).apply { text = "✓  Connected to " + shop; textSize = 12f; setTextColor(0xFFE0F69B.toInt()) }, LinearLayout.LayoutParams(0,-2,1f))
            connectedRow.addView(Button(this).apply { text = "Disconnect"; isAllCaps = false; textSize = 11f; setOnClickListener { shop = ""; home() } })
            content.addView(connectedRow, LinearLayout.LayoutParams(-1,-2).apply { topMargin=18 })
        } else {
            content.addView(TextView(this).apply { text = "Scan a shop QR to connect and view its available services."; textSize = 12f; setTextColor(muted); setPadding(14,12,14,12) })
        }
        val recent = LinearLayout(this).apply { orientation = 1; setPadding(17,18,17,18); background = GradientDrawable().apply { setColor(if(lightTheme) 0xFFFFFFFF.toInt() else 0xFF1B2019.toInt()); cornerRadius = 24f; setStroke(1,if(lightTheme) 0xFFE1E5DA.toInt() else 0xFF343A30.toInt()) } }
        recent.addView(TextView(this).apply { text = "Recent print jobs"; textSize = 18f; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        recent.addView(TextView(this).apply { text = if(fileName.isBlank()) "No recent print jobs yet." else "▤   " + fileName + "\n      " + shop + " · recent request"; textSize = 12f; setTextColor(muted); setPadding(0,14,0,4) })
        content.addView(recent, LinearLayout.LayoutParams(-1,-2).apply { topMargin=18; bottomMargin=22 })
        content.addView(TextView(this).apply { text = "⌂\nHome"; gravity = android.view.Gravity.CENTER; textSize = 12f; setTextColor(0xFFC4F53A.toInt()); setPadding(0,12,0,16) })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        val bottomNav = LinearLayout(this).apply { orientation = 1; gravity = android.view.Gravity.CENTER; setPadding(0,8,0,6); background = GradientDrawable().apply { setColor(if(lightTheme) 0xFFF0F2EA.toInt() else 0xFF171C14.toInt()) } }
        bottomNav.addView(TextView(this).apply { text = "⌂"; textSize = 23f; gravity = android.view.Gravity.CENTER; setTextColor(0xFFC4F53A.toInt()) })
        bottomNav.addView(TextView(this).apply { text = "Home"; textSize = 12f; gravity = android.view.Gravity.CENTER; setTextColor(fg); typeface = android.graphics.Typeface.DEFAULT_BOLD })
        root.addView(bottomNav, LinearLayout.LayoutParams(-1,62))
        setContentView(root)
    }

    private fun optionsGrid() {
        val grid = GridLayout(this).apply { columnCount = 2 }
        listOf("1\nSingle side" to "single", "2\nFront & back" to "duplex", "3\nBlack & white" to "bw", "4\nFull colour" to "color").forEach { pair ->
            val card = TextView(this).apply {
                text = pair.first; textSize = 16f; gravity = android.view.Gravity.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(-1); setPadding(12,30,12,30)
                background = GradientDrawable().apply { setColor(0xFF1B2119.toInt()); cornerRadius = 23f; setStroke(1,0xFF353D30.toInt()) }
                setOnClickListener { if (pair.second == "single" || pair.second == "duplex") side = pair.second else colour = pair.second; customize() }
            }
            grid.addView(card, GridLayout.LayoutParams().apply { width = 0; height = 150; columnSpec = GridLayout.spec(GridLayout.UNDEFINED,1f); setMargins(5,6,5,6) })
        }
        root.addView(grid)
    }

    private fun options() {
        panel("What do you need?", "Choose your print option.")
        status.text = "Connected to " + shop
        optionsGrid()
        button("Back to Home") { home() }
    }

    private fun customize() {
        panel("Choose your file", "Paper settings and file sharing for the connected shop.")
        status.text = shop + " · " + (if (side == "duplex") "Front & Back" else "Front") + " · " + (if (colour == "color") "Colour" else "B&W")
        val spinner = Spinner(this)
        val papers = listOf("A4","A3","A5","Legal","Photo Paper","ID Card Paper")
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, papers)
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) { paper = papers[pos] }
        }
        root.addView(TextView(this).apply { text = "Paper"; setTextColor(-1); setPadding(0,16,0,4) })
        root.addView(spinner)
        button(if (file == null) "Choose any file" else "Change file: " + fileName) { picker.launch(arrayOf("*/*")) }
        if (file != null) {
            root.addView(TextView(this).apply { text = fileName + "\n" + mime; setTextColor(-1); setPadding(0,12,0,12) })
            button("Continue to payment") { payment() }
        }
        button("Back to options") { options() }
    }
    private fun payment() {
        panel("Payment", "Choose one payment method for this print request.")
        status.text = "Shop: " + shop + " · " + fileName
        button("Pay by UPI app") {
            cash = false
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=6361773665nns@ybl&pn=PrintFlow&cu=INR"))) }
            catch (_: Exception) { status.text = "No UPI app found. You can choose cash instead." }
            button("I returned from UPI · Send request") { sendFile() }
        }
        button("Pay by cash at the shop") { cash = true; sendFile() }
        button("Back") { customize() }
    }
    private fun sendFile() {
        val selected = file ?: return
        status.text = "Sending file…"
        Thread {
            var conn: HttpURLConnection? = null
            try {
                val boundary = "PF" + UUID.randomUUID().toString().replace("-","")
                val id = UUID.randomUUID().toString()
                val token = (100000..999999).random().toString()
                conn = (URL(api + "/api/jobs").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; doOutput = true; connectTimeout = 20000; readTimeout = 60000
                    setRequestProperty("Content-Type","multipart/form-data; boundary=" + boundary)
                }
                val out = conn.outputStream
                fun field(n: String, v: String) {
                    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + n + "\"\r\n\r\n" + v + "\r\n").toByteArray())
                }
                field("job", JSONObject().put("id",id).put("token",token).put("shopId",shop).put("fileName",fileName)
                    .put("paper",paper).put("color",colour).put("sides",side).put("copies",1).put("price",(if(colour == "color") 10 else 2) * (if(side == "duplex") 2 else 1))
                    .put("paymentMethod",if(cash) "cash" else "upi").toString())
                out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName.replace("\"","_") + "\"\r\nContent-Type: " + mime + "\r\n\r\n").toByteArray())
                contentResolver.openInputStream(selected)?.use { it.copyTo(out) } ?: throw Exception("Cannot read selected file")
                out.write(("\r\n--" + boundary + "--\r\n").toByteArray()); out.flush(); out.close()
                val code = conn.responseCode
                if (code !in 200..299) throw Exception("Server returned HTTP " + code)
                runOnUiThread { panel("Request sent", "File shared with shop " + shop); status.text = "Pickup code: " + token + " · " + (if(cash) "Cash at shop" else "UPI"); button("Home") { home() } }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Could not send file: " + (e.message ?: "connection error") }
            } finally { conn?.disconnect() }
        }.start()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = 0xFF080B08.toInt()
        window.navigationBarColor = 0xFF080B08.toInt()
        window.decorView.systemUiVisibility = 0
        shop = getSharedPreferences("printflow_customer", MODE_PRIVATE).getString("last_shop", "") ?: ""
        if (shop.isNotBlank()) {
            Thread {
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(api + "/api/shops/" + shop).openConnection() as HttpURLConnection).apply { connectTimeout = 10000; readTimeout = 10000 }
                    if (connection.responseCode !in 200..299) shop = ""
                } catch (_: Exception) { shop = "" } finally { connection?.disconnect() }
                runOnUiThread { home() }
            }.start()
        } else home()
    }
}