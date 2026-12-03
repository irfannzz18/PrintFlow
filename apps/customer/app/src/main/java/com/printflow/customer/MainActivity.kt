package com.printflow.customer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.*
import androidx.activity.ComponentActivity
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
        if (raw.isNullOrBlank()) { status.text = "Scan cancelled. Tap Scan shop QR to try again."; return@registerForActivityResult }
        shop = Regex("[?&](shop|shopId)=([A-Za-z0-9-]+)").find(raw)?.groupValues?.get(2) ?: raw.trim()
        if (shop.matches(Regex("[A-Za-z0-9-]{2,20}"))) options() else { shop = ""; status.text = "Invalid PrintFlow QR." }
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
    private fun home() {
        panel("Your documents.\\nReady when you are.", "Choose a print option, customize your paper and collect it nearby.")
        status.text = if (shop.isBlank()) "Scan the QR at your print shop to get started." else "✓  Connected to shop  " + shop
        val hero = LinearLayout(this).apply { orientation = 1; setPadding(18,18,18,18); background = GradientDrawable().apply { setColor(0xFF151C11.toInt()); cornerRadius = 24f } }
        hero.addView(TextView(this).apply { text = "P R I N T   M A D E   S I M P L E"; textSize = 10f; setTextColor(0xFFC4F53A.toInt()) })
        hero.addView(TextView(this).apply { text = "Scan your shop QR to begin"; textSize = 18f; setTextColor(-1); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,10,0,4) })
        hero.addView(TextView(this).apply { text = "Your selected printer and available services will load automatically."; textSize = 12f; setTextColor(0xFFBBC4B5.toInt()) })
        root.addView(hero)
        button(if(shop.isBlank()) "▣   Scan shop QR" else "✓   Shop connected · " + shop) {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan the PrintFlow shop QR").setBeepEnabled(false).setOrientationLocked(false))
        }
        if (shop.isNotBlank()) {
            root.addView(TextView(this).apply { text = "QUICK START"; textSize = 10f; letterSpacing = .18f; setTextColor(0xFFB5C0AE.toInt()); setPadding(0,22,0,4) })
            root.addView(TextView(this).apply { text = "What do you need?"; textSize = 23f; setTextColor(-1); typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0,0,0,10) })
            optionsGrid()
            root.addView(TextView(this).apply { text = "✓   Connected to shop   " + shop; textSize = 12f; setTextColor(0xFFD8F78A.toInt()); setPadding(14,14,14,14); background = GradientDrawable().apply { setColor(0xFF293718.toInt()); cornerRadius = 15f } })
        }
        root.addView(TextView(this).apply { text = "⌂\\nHome"; gravity = android.view.Gravity.CENTER; textSize = 12f; setTextColor(0xFFC4F53A.toInt()); setPadding(0,28,0,12) })
    }
    private fun optionsGrid() {
        val grid = GridLayout(this).apply { columnCount = 2 }
        listOf("1\\nSingle side" to "single", "2\\nFront & back" to "duplex", "3\\nBlack & white" to "bw", "4\\nFull colour" to "color").forEach { pair ->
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
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); home() }
}