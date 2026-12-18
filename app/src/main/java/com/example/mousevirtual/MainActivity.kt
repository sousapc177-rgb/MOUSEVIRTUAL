package com.example.mousevirtual

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        status = TextView(this).apply { textSize = 16f }
        root.addView(status)

        fun addBtn(t: String, onClick: () -> Unit) {
            root.addView(Button(this).apply {
                text = t
                setOnClickListener { onClick() }
            })
        }

        addBtn("1. Permitir exibir sobre outros apps") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        addBtn("2. Ativar serviço de acessibilidade") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Procure por \"Mouse Virtual\" e ative", Toast.LENGTH_LONG).show()
        }
        addBtn("3. Iniciar mouse virtual") { startMouse() }
        addBtn("Parar mouse virtual") {
            stopService(Intent(this, OverlayService::class.java))
            updateStatus()
        }

        setContentView(ScrollView(this).apply { addView(root) })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun startMouse() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Falta a permissão de sobrepor apps (passo 1)", Toast.LENGTH_LONG).show()
            return
        }
        if (MouseAccessibilityService.instance == null) {
            Toast.makeText(this, "Falta ativar a acessibilidade (passo 2)", Toast.LENGTH_LONG).show()
            return
        }
        startForegroundService(Intent(this, OverlayService::class.java))
        window.decorView.postDelayed({ updateStatus() }, 400)
    }

    private fun updateStatus() {
        val overlay = Settings.canDrawOverlays(this)
        val acc = MouseAccessibilityService.instance != null
        status.text = "Sobrepor apps: ${if (overlay) "OK" else "falta"}\n" +
            "Acessibilidade: ${if (acc) "OK" else "falta"}\n" +
            "Mouse: ${if (OverlayService.running) "ligado" else "desligado"}\n"
    }
}
