package com.example.extradim

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var label: TextView
    private lateinit var seek: SeekBar
    private lateinit var button: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("dim", MODE_PRIVATE)

        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            prefs.edit().putString("crash", Log.getStackTraceString(e)).commit()
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(1)
        }

        val saved = prefs.getString("crash", null)
        if (saved != null) {
            showError(saved)
            return
        }
        try {
            setup(prefs)
        } catch (e: Throwable) {
            showError(Log.getStackTraceString(e))
        }
    }

    private fun showError(text: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 96, 32, 32)
        }
        val clear = Button(this).apply {
            this.text = "Clear error"
            setOnClickListener {
                getSharedPreferences("dim", MODE_PRIVATE).edit().remove("crash").apply()
                finish()
            }
        }
        val tv = TextView(this).apply {
            this.text = text
            textSize = 11f
        }
        root.addView(clear)
        root.addView(ScrollView(this).apply { addView(tv) })
        setContentView(root)
    }

    private fun setup(prefs: SharedPreferences) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(64, 160, 64, 64)
        }
        val title = TextView(this).apply {
            text = "Extra Dim"
            textSize = 30f
        }
        label = TextView(this).apply {
            textSize = 18f
            setPadding(0, 80, 0, 24)
        }
        seek = SeekBar(this).apply {
            max = 80
            progress = prefs.getInt("level", 40)
        }
        button = Button(this)

        root.addView(title)
        root.addView(label)
        root.addView(seek)
        root.addView(button)
        setContentView(root)

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                prefs.edit().putInt("level", p).apply()
                if (DimService.running) {
                    startService(Intent(this@MainActivity, DimService::class.java).putExtra("level", p))
                }
                refresh()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        button.setOnClickListener {
            if (DimService.running) {
                stopService(Intent(this, DimService::class.java))
                DimService.running = false
            } else if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            } else {
                startForegroundService(
                    Intent(this, DimService::class.java).putExtra("level", seek.progress)
                )
                DimService.running = true
            }
            refresh()
        }

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::button.isInitialized) refresh()
    }

    private fun refresh() {
        label.text = "Dim level: ${seek.progress}%"
        button.text = if (DimService.running) "Turn OFF" else "Turn ON"
    }
}

class DimService : Service() {

    companion object {
        var running = false
    }

    private var overlay: View? = null
    private var wm: WindowManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val given = intent?.getIntExtra("level", -1) ?: -1
        val level = if (given >= 0) given
        else getSharedPreferences("dim", MODE_PRIVATE).getInt("level", 40)

        startForeground(1, buildNotification())

        if (overlay == null) {
            val manager = getSystemService(WINDOW_SERVICE) as WindowManager
            val v = View(this)
            v.setBackgroundColor(Color.BLACK)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            manager.addView(v, lp)
            wm = manager
            overlay = v
        }
        overlay?.alpha = level / 100f
        running = true
        return START_STICKY
    }

    override fun onDestroy() {
        overlay?.let { wm?.removeView(it) }
        overlay = null
        running = false
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("dim", "Extra Dim", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "dim")
            .setContentTitle("Extra Dim is on")
            .setContentText("Tap to adjust")
            .setSmallIcon(android.R.drawable.ic_menu_day)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }
}
