package com.example.telegramalarm

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }

        val prefs = getSharedPreferences("settings", MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 56, 56, 56)
        }

        val title = TextView(this).apply {
            text = "Telegram Alarm"
            textSize = 26f
        }

        val hint = TextView(this).apply {
            text = "Enter exact chat or group names, separated by commas.\nExample: Mom, Family Group"
        }

        val edit = EditText(this).apply {
            hint = "Chat name(s)"
            setText(prefs.getString("chat_name", ""))
        }

        val save = Button(this).apply {
            text = "1. Save chat name(s)"
            setOnClickListener {
                prefs.edit().putString("chat_name", edit.text.toString().trim()).apply()
                Toast.makeText(this@MainActivity, "Saved", Toast.LENGTH_SHORT).show()
            }
        }

        val notifAccess = Button(this).apply {
            text = "2. Grant Notification Access"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        val fullScreen = Button(this).apply {
            text = "3. Allow Full-screen Alarm"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 29) {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (e: Exception) {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:$packageName")
                            )
                        )
                    }
                } else {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        }

        val battery = Button(this).apply {
            text = "4. Disable Battery Optimization"
            setOnClickListener {
                val pm = getSystemService(PowerManager::class.java)
                if (pm.isIgnoringBatteryOptimizations(packageName)) {
                    Toast.makeText(this@MainActivity, "Already allowed", Toast.LENGTH_SHORT).show()
                } else {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (e: Exception) {
                        startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        )
                    }
                }
            }
        }

        val test = Button(this).apply {
            text = "5. Test Alarm Now"
            setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, AlarmActivity::class.java)
                        .putExtra("chat", edit.text.toString())
                        .putExtra("message", "Test alarm")
                )
            }
        }

        root.addView(title)
        root.addView(hint)
        root.addView(edit)
        root.addView(save)
        root.addView(notifAccess)
        root.addView(fullScreen)
        root.addView(battery)
        root.addView(test)

        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
    }
}
