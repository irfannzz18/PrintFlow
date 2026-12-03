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
        root = LinearLayout(this).apply { orientation = 1; setPadding(22, 24, 22, 20); setBackgroundColor(Color.rgb(12,20,15)) }
        val head = LinearLayout(this).apply { orientation = 0; gravity = android.view.Gravity.CENTER_VERTICAL }
        head.addView(ImageView(this).apply { setImageResource(R.drawable.printflow_logo); layoutParams = LinearLayout.LayoutParams(54,54) })
        head.addView(TextView(this).apply { text = "PrintFlow"; textSize = 24f; setTextColor(-1); setPadding(12,0,0,0) })
        root.addView(head)
        root.addView(TextView(this).apply { text = title; textSize = 25f; setTextColor(-1); setPadding(0,26,0,5) })
        root.addView(TextView(this).apply { text = sub; textSize = 14f; setTextColor(0xFFB9C8BE.toInt()) })
        status = TextView(this).apply { textSize = 13f; setTextColor(0xFFC4F53A.toInt()); setPadding(0,14,0,10) }
        root.addView(status)
        setContentView(ScrollView(this).apply { addView(root) })
    }
    private fun button(label: String, click: () -> Unit) {
        root.addView(Button(this).apply { text = label; isAllCaps = false; setOnClickListener { click() } },
            LinearLayout.LayoutParams(-1,-2).apply { topMargin = 9 })
    }
    private fun home() {
        panel("Ready to print?", "Scan the QR displayed beside the printer to connect to that shop.")
        status.text = if (shop.isBlank()) "No shop connected" else "Connected shop: " + shop
        button("Scan shop QR") { scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan the PrintFlow shop QR").setBeepEnabled(false).setOrientationLocked(false)) }
        if (shop.isNotBlank()) button("Continue to print options") { options() }
        root.addView(TextView(this).apply { text = "Share documents, photos, videos, audio and other files in their original format. Printing depends on shop support."; setTextColor(0xFFB9C8BE.toInt()); setPadding(0,20,0,0) })
    }
    private fun options() {
        panel("Choose print options", "Select the option you want at this printer.")
        status.text = "Connected to " + shop
        val grid = GridLayout(this).apply { columnCount = 2 }
        listOf("Front" to "single", "Front & Back" to "duplex", "B&W" to "bw", "Colour" to "color").forEach { pair ->
            val card = TextView(this).apply {
                text = pair.first; textSize = 17f; gravity = android.view.Gravity.CENTER
                setTextColor(-1); setPadding(12,32,12,32)
                background = GradientDrawable().apply { setColor(0xFF1B271F.toInt()); cornerRadius = 24f; setStroke(2,0xFF405345.toInt()) }
                setOnClickListener { if (pair.second == "single" || pair.second == "duplex") side = pair.second else colour = pair.second; customize() }
            }
            grid.addView(card, GridLayout.LayoutParams().apply { width = 0; height = -2; columnSpec = GridLayout.spec(GridLayout.UNDEFINED,1f); setMargins(6,8,6,8) })
        }
        root.addView(grid)
        button("Back") { home() }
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