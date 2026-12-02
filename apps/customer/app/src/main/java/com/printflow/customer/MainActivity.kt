package com.printflow.customer

import android.os.Bundle
import android.widget.*
import android.graphics.Color
import androidx.activity.ComponentActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class MainActivity : ComponentActivity() {
    private var shopCode = ""
    private lateinit var status: TextView

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        val raw: String? = result.contents
        if (raw.isNullOrBlank()) {
            status.text = "Scan cancelled."
        } else {
            shopCode = Regex("[?&](shop|shopId)=([A-Za-z0-9-]+)")
                .find(raw)?.groupValues?.get(2) ?: raw.trim()
            status.text = "Shop QR scanned: $shopCode. Confirm the shop name before sending a job."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(26, 40, 26, 24)
            setBackgroundColor(Color.rgb(12, 20, 15))
        }
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.printflow_logo)
            contentDescription = "PrintFlow logo"
            layoutParams = LinearLayout.LayoutParams(76, 76)
        })
        root.addView(TextView(this).apply {
            text = "PrintFlow"
            textSize = 30f
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "PRINT DOCUMENTS NEAR YOU"
            textSize = 12f
            setTextColor(Color.rgb(100, 225, 150))
            setPadding(0, 10, 0, 26)
        })
        status = TextView(this).apply {
            text = "Scan the QR displayed by a PrintFlow Connector."
            textSize = 16f
            setTextColor(Color.WHITE)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Scan shop QR"
            setOnClickListener {
                scanner.launch(
                    ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Scan the shop's PrintFlow QR")
                        .setBeepEnabled(false).setOrientationLocked(false)
                )
            }
        })
        listOf("Front", "Front & Back").forEach { label ->
            root.addView(Button(this).apply {
                text = label
                setOnClickListener {
                    status.text = "Selected $label. Scan a shop QR first, then upload and configure your document."
                }
            })
        }
        listOf("A4", "Photo Paper", "ID Card Paper").forEach { label ->
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { status.text = "Paper selected: $label" }
            })
        }
        root.addView(TextView(this).apply {
            text = "Colour / B&W is selected in print settings. UPI payment must be verified before printing."
            setTextColor(0xFFB9C8BE.toInt())
            setPadding(0, 18, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }
}