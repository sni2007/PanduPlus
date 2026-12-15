package com.panduplus.auto

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.panduplus.auto.license.LicenseManager

class MainActivity : AppCompatActivity() {

    private lateinit var licenseManager: LicenseManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        licenseManager = LicenseManager(this)

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1001)
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
            setBackgroundColor(Color.parseColor("#090C10"))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "PANDU+ MALAYSIA"
            textSize = 24f
            setTextColor(Color.parseColor("#10B981"))
        }

        val statusText = TextView(this).apply {
            text = if (licenseManager.isPro()) {
                "STATUS: VERSI PRO (${licenseManager.getRegisteredEmail()})"
            } else {
                "STATUS: VERSI PERCUMA (FREE)"
            }
            textSize = 15f
            setTextColor(if (licenseManager.isPro()) Color.parseColor("#10B981") else Color.parseColor("#F59E0B"))
            setPadding(0, 16, 0, 24)
        }

        val deviceType = licenseManager.getDeviceType()
        val deviceText = TextView(this).apply {
            text = "Jenis Telefon: $deviceType"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 16)
        }

        val emailInput = EditText(this).apply {
            hint = "Masukkan Alamat E-mel Anda"
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setPadding(24, 24, 24, 24)
            setText(licenseManager.getRegisteredEmail())
        }

        val copyBtn = Button(this).apply {
            text = "Salin E-mel & Jenis Telefon"
            setOnClickListener {
                val em = emailInput.text.toString().trim()
                val info = "E-mel: $em\nJenis Telefon: $deviceType"
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Info Lesen Pandu+", info))
                Toast.makeText(this@MainActivity, "Maklumat disalin! Hantar kepada penjual.", Toast.LENGTH_SHORT).show()
            }
        }

        val codeInput = EditText(this).apply {
            hint = "Masukkan Kod (cth: PND-XXXX-XXXX)"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setPadding(24, 24, 24, 24)
        }

        val activateBtn = Button(this).apply {
            text = "Aktifkan Pandu+ Pro"
            setOnClickListener {
                if (licenseManager.activateLicense(emailInput.text.toString(), codeInput.text.toString())) {
                    statusText.text = "STATUS: VERSI PRO (${licenseManager.getRegisteredEmail()})"
                    statusText.setTextColor(Color.parseColor("#10B981"))
                    Toast.makeText(this@MainActivity, "Tahniah! Pandu+ Pro berjaya diaktifkan.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@MainActivity, "E-mel, jenis telefon atau kod tidak sah.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(deviceText)
        layout.addView(emailInput)
        layout.addView(copyBtn)
        layout.addView(codeInput)
        layout.addView(activateBtn)

        setContentView(layout)
    }
}
