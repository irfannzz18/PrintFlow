package com.printflow.customer

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class MainActivity : ComponentActivity() {
    private var shopCode = ""
    private var selectedSide = ""
    private var selectedColor = ""
    private var selectedPaper = "A4"
    private lateinit var status: TextView
    private lateinit var paperSection: LinearLayout
    private lateinit var optionViews: MutableMap<String, TextView>

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        if (raw.isNullOrBlank()) {
            status.text = "Scan cancelled."
        } else {
            shopCode = Regex("[?&](shop|shopId)=([A-Za-z0-9-]+)")
                .find(raw)?.groupValues?.get(2) ?: raw.trim()
            status.text = "Connected shop: $shopCode"
        }
    }

    private fun rounded(fill: Int, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = 22f
            if (stroke != Color.TRANSPARENT) setStroke(2, stroke)
        }

    private fun option(label: String, group: String): TextView {
        val view = TextView(this).apply {
            text = label
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(27, 39, 31), Color.rgb(64, 83, 69))
            setPadding(12, 25, 12, 25)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (group == "side") selectedSide = label else selectedColor = label
                refreshOptions()
                paperSection.visibility = View.VISIBLE
                status.text = "Selected: ${if (selectedSide.isNotEmpty()) selectedSide else "—"} · ${if (selectedColor.isNotEmpty()) selectedColor else "—"}"
            }
        }
        optionViews[label] = view
        return view
    }

    private fun refreshOptions() {
        optionViews.forEach { (label, view) ->
            val selected = label == selectedSide || label == selectedColor
            view.background = rounded(
                if (selected) Color.rgb(196, 245, 58) else Color.rgb(27, 39, 31),
                if (selected) Color.rgb(196, 245, 58) else Color.rgb(64, 83, 69)
            )
            view.setTextColor(if (selected) Color.rgb(8, 10, 6) else Color.WHITE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        optionViews = linkedMapOf()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 20)
            setBackgroundColor(Color.rgb(12, 20, 15))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.printflow_logo)
            contentDescription = "PrintFlow logo"
            layoutParams = LinearLayout.LayoutParams(52, 52)
        })
        header.addView(TextView(this).apply {
            text = "PrintFlow"
            textSize = 23f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setPadding(12, 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "⌖"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(196, 245, 58))
            background = rounded(Color.rgb(27, 39, 31))
            layoutParams = LinearLayout.LayoutParams(46, 46).apply { marginEnd = 8 }
            setOnClickListener { status.text = "Location permission can be enabled in Android app settings." }
        })
        header.addView(TextView(this).apply {
            text = "▦"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(8, 10, 6))
            background = rounded(Color.rgb(196, 245, 58))
            layoutParams = LinearLayout.LayoutParams(46, 46)
            setOnClickListener {
                scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setPrompt("Scan the shop's PrintFlow QR").setBeepEnabled(false).setOrientationLocked(false))
            }
        })
        root.addView(header)

        status = TextView(this).apply {
            text = "Choose your print options"
            textSize = 14f
            setTextColor(Color.rgb(185, 200, 190))
            setPadding(2, 28, 2, 18)
        }
        root.addView(status)

        val grid = GridLayout(this).apply {
            columnCount = 2
            rowCount = 2
            useDefaultMargins = false
        }
        val labels = listOf("Front" to "side", "Front & Back" to "side", "B&W" to "color", "Colour" to "color")
        labels.forEach { (label, group) ->
            val card = option(label, group)
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = -2
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(5, 5, 5, 5)
            }
            grid.addView(card, params)
        }
        root.addView(grid)

        paperSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 22, 0, 0)
        }
        paperSection.addView(TextView(this).apply {
            text = "Paper"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(2, 0, 0, 12)
        })
        val papers = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("A4", "Photo Paper", "ID Card").forEach { paper ->
            val chip = TextView(this).apply {
                text = paper
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (paper == selectedPaper) Color.rgb(8, 10, 6) else Color.WHITE)
                background = rounded(if (paper == selectedPaper) Color.rgb(196, 245, 58) else Color.rgb(27, 39, 31))
                setPadding(12, 14, 12, 14)
                setOnClickListener {
                    selectedPaper = paper
                    status.text = "Paper selected: $paper"
                    for (i in 0 until papers.childCount) {
                        val child = papers.getChildAt(i) as TextView
                        val active = child.text == selectedPaper
                        child.background = rounded(if (active) Color.rgb(196, 245, 58) else Color.rgb(27, 39, 31))
                        child.setTextColor(if (active) Color.rgb(8, 10, 6) else Color.WHITE)
                    }
                }
            }
            papers.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 6 })
        }
        paperSection.addView(papers)
        root.addView(paperSection)

        val spacer = Space(this)
        root.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Home"
            gravity = Gravity.CENTER
            textSize = 13f
            setTextColor(Color.rgb(196, 245, 58))
            setPadding(0, 16, 0, 8)
        })
        setContentView(root)
    }
}
