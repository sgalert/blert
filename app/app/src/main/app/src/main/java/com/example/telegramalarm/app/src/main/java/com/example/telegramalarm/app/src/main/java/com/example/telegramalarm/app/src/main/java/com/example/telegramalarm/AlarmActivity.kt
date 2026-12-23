package com.example.telegramalarm

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.sin

class AlarmActivity : Activity() {

    private var audioThread: Thread? = null
    @Volatile private var running = false
    private var vibrator: Vibrator? = null
    private var savedAlarmVolume: Int = -1
    private val handler = Handler(Looper.getMainLooper())
    private var flashOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val chat = intent.getStringExtra("chat") ?: "Telegram"
        val message = intent.getStringExtra("message") ?: ""

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(56, 56, 56, 56)
            setBackgroundColor(Color.BLACK)
        }

        val text = TextView(this).apply {
            text = "⚠ CODE BLUE ⚠\n\n$chat\n\n$message"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }

        val stop = Button(this).apply {
            text = "STOP ALARM"
            setOnClickListener {
                stopAlarm()
                finish()
            }
        }

        root.addView(text)
        root.addView(stop)
        setContentView(root)

        startFlashing(root)
        startSiren()
        startVibration()
    }

    private fun startFlashing(root: LinearLayout) {
        val runnable = object : Runnable {
            override fun run() {
                flashOn = !flashOn
                root.setBackgroundColor(if (flashOn) Color.RED else Color.BLACK)
                handler.postDelayed(this, 250)
            }
        }
        handler.post(runnable)
    }

    private fun startSiren() {
        // Force alarm stream to maximum
        val am = getSystemService(AudioManager::class.java)
        savedAlarmVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
        am.setStreamVolume(
            AudioManager.STREAM_ALARM,
            am.getStreamMaxVolume(AudioManager.STREAM_ALARM),
            0
        )

        running = true
        audioThread = Thread {
            val sampleRate = 44100
            val segmentSamples = (sampleRate * 0.16).toInt()   // 160 ms per tone
            val pauseSamples = (sampleRate * 0.12).toInt()     // 120 ms pause

            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufBytes = maxOf(minBuf * 4, segmentSamples * 2 * 4)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            try {
                track.play()
            } catch (e: Exception) {
                e.printStackTrace()
                return@Thread
            }

            // Code Blue pattern: 880Hz (hi) 160ms -> 1320Hz (lo) 160ms, repeated 4x, then 120ms silence
            val freqs = doubleArrayOf(880.0, 1320.0)
            val toneBuf = ShortArray(segmentSamples)
            val pauseBuf = ShortArray(pauseSamples)

            while (running) {
                for (rep in 0 until 4) {
                    for (f in freqs) {
                        if (!running) break
                        for (i in 0 until segmentSamples) {
                            val v = sin(2.0 * PI * f * i / sampleRate)
                            toneBuf[i] = (v * Short.MAX_VALUE * 0.99).toInt().toShort()
                        }
                        try {
                            track.write(toneBuf, 0, toneBuf.size)
                        } catch (_: Exception) {}
                    }
                }
                if (running) {
                    try {
                        track.write(pauseBuf, 0, pauseBuf.size)
                    } catch (_: Exception) {}
                }
            }

            try {
                track.stop()
                track.release()
            } catch (_: Exception) {}
        }.also { it.start() }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        // Strong repeating: 1200ms on, 300ms off
        val pattern = longArrayOf(0, 1200, 300)
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun stopAlarm() {
        running = false
        audioThread?.interrupt()
        audioThread = null

        handler.removeCallbacksAndMessages(null)

        vibrator?.cancel()

        val am = getSystemService(AudioManager::class.java)
        if (savedAlarmVolume >= 0) {
            am.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVolume, 0)
            savedAlarmVolume = -1
        }

        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(TelegramAlarmListenerService.ALARM_NOTIFICATION_ID)
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }
}
