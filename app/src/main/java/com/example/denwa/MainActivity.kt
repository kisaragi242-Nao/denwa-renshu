package com.example.denwa

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var phraseInput: EditText
    private lateinit var toneSpinner: Spinner
    private lateinit var minSecInput: EditText
    private lateinit var maxSecInput: EditText
    private lateinit var statusText: TextView
    private lateinit var phraseDisplay: TextView
    private lateinit var countText: TextView
    private lateinit var startBtn: Button
    private lateinit var answerBtn: Button
    private lateinit var nextBtn: Button
    private lateinit var stopBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private var state = "idle" // idle | waiting | ringing | talking
    private var count = 0
    private var ringThread: Thread? = null

    @Volatile
    private var isRingingActive = false

    private var waitRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111418"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
        }

        val title = TextView(this).apply {
            text = "ランダム着信・第一声練習"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 28)
        }
        root.addView(title)

        root.addView(createLabel("発声する社名・挨拶"))
        phraseInput = createEditText("お電話ありがとうございます、〇〇株式会社でございます", InputType.TYPE_CLASS_TEXT)
        root.addView(phraseInput)

        root.addView(createLabel("NTT αZX 着信音パターン"))
        toneSpinner = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#0F1318"))
            setPadding(16, 16, 16, 16)
        }
        val toneOptions = listOf(
            "αZX 外線標準（プルルルル… 電子ベル1）",
            "αZX 外線高め（ピロロロロ… 電子ベル2）",
            "αZX 内線着信（ピピッ・ピピッ 短音2回）"
        )
        val adapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            toneOptions
        ) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val view = super.getView(position, convertView, parent) as TextView
                view.setTextColor(Color.WHITE)
                view.textSize = 15f
                return view
            }

            override fun getDropDownView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val view = super.getDropDownView(position, convertView, parent) as TextView
                view.setTextColor(Color.WHITE)
                view.setBackgroundColor(Color.parseColor("#1B2028"))
                view.setPadding(32, 28, 32, 28)
                view.textSize = 15f
                return view
            }
        }
        toneSpinner.adapter = adapter
        root.addView(toneSpinner)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 12, 0, 0)
        }
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 16
            }
        }
        leftCol.addView(createLabel("着信間隔 最小（秒）"))
        minSecInput = createEditText("3", InputType.TYPE_CLASS_NUMBER)
        leftCol.addView(minSecInput)

        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 16
            }
        }
        rightCol.addView(createLabel("着信間隔 最大（秒）"))
        maxSecInput = createEditText("10", InputType.TYPE_CLASS_NUMBER)
        rightCol.addView(maxSecInput)

        row.addView(leftCol)
        row.addView(rightCol)
        root.addView(row)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#1B2028"))
            setPadding(36, 56, 36, 56)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 24
                bottomMargin = 32
            }
        }

        statusText = TextView(this).apply {
            text = "停止中"
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }
        phraseDisplay = TextView(this).apply {
            text = "「練習開始」を押してください"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        card.addView(statusText)
        card.addView(phraseDisplay)
        root.addView(card)

        startBtn = createButton("練習開始（ランダム着信）", "#2563EB")
        answerBtn = createButton("応答する", "#16A34A")
        nextBtn = createButton("言い終えた（次のランダム着信へ）", "#334155")
        stopBtn = createButton("停止する", "#475569")

        root.addView(startBtn)
        root.addView(answerBtn)
        root.addView(nextBtn)
        root.addView(stopBtn)

        countText = TextView(this).apply {
            text = "発声回数: 0回"
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 24, 0, 0)
        }
        root.addView(countText)

        scrollView.addView(root)
        setContentView(scrollView)

        updateButtons()

        startBtn.setOnClickListener { startWaiting() }
        answerBtn.setOnClickListener { answerCall() }
        nextBtn.setOnClickListener { finishAndNext() }
        stopBtn.setOnClickListener { stopAll() }
    }

    private fun createLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 12, 0, 8)
        }
    }

    private fun createEditText(defaultValue: String, inputType: Int): EditText {
        return EditText(this).apply {
            setText(defaultValue)
            this.inputType = inputType
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0F1318"))
            setPadding(28, 24, 28, 24)
        }
    }

    private fun createButton(label: String, colorHex: String): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(colorHex))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 20
            }
        }
    }

    private fun updateButtons() {
        startBtn.isEnabled = (state == "idle")
        answerBtn.isEnabled = (state == "ringing")
        nextBtn.isEnabled = (state == "talking")
        stopBtn.isEnabled = (state != "idle")

        startBtn.alpha = if (startBtn.isEnabled) 1.0f else 0.35f
        answerBtn.alpha = if (answerBtn.isEnabled) 1.0f else 0.35f
        nextBtn.alpha = if (nextBtn.isEnabled) 1.0f else 0.35f
        stopBtn.alpha = if (stopBtn.isEnabled) 1.0f else 0.35f
    }

    private fun clearAllCallbacks() {
        waitRunnable?.let { handler.removeCallbacks(it) }
        waitRunnable = null
        stopRingLoop()
    }

    private fun startWaiting() {
        clearAllCallbacks()
        state = "waiting"
        updateButtons()

        val minSec = minSecInput.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: 3
        val maxSec = maxSecInput.text.toString().toIntOrNull()?.coerceAtLeast(minSec) ?: 10
        val delaySec = Random.nextInt(minSec, maxSec + 1)

        statusText.text = "ランダム待機中（約${delaySec}秒後に着信）"
        phraseDisplay.text = "息を整えて待機してください"

        val runnable = Runnable {
            if (state != "waiting") return@Runnable
            state = "ringing"
            updateButtons()
            statusText.text = "着信中！"
            phraseDisplay.text = "「応答する」を押してください"
            startRingLoop(toneSpinner.selectedItemPosition)
        }
        waitRunnable = runnable
        handler.postDelayed(runnable, delaySec * 1000L)
    }

    private fun answerCall() {
        if (state != "ringing") return
        clearAllCallbacks()
        state = "talking"
        updateButtons()

        val phrase = phraseInput.text.toString().trim().ifEmpty { "お電話ありがとうございます" }
        statusText.text = "応答しました — 一呼吸置いて声に出してください"
        phraseDisplay.text = phrase
    }

    private fun finishAndNext() {
        if (state != "talking") return
        count += 1
        countText.text = "発声回数: ${count}回"
        startWaiting()
    }

    private fun stopAll() {
        clearAllCallbacks()
        state = "idle"
        updateButtons()
        statusText.text = "停止中"
        phraseDisplay.text = "「練習開始」を押してください"
    }

    private fun buildAlphaZxPcm(sampleRate: Int, toneType: Int): Pair<ShortArray, Long> {
        return when (toneType) {
            // パターン1: αZX 外線高め（ピロロロロ… 澄んだ高音電子ベル）
            1 -> {
                val durationSec = 0.95
                val totalSamples = (sampleRate * durationSec).toInt()
                val pcm = ShortArray(totalSamples)
                val freqA = 1318.5 // E6
                val freqB = 1568.0 // G6
                val switchHz = 20.0
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val freq = if (((t * switchHz) % 1.0) < 0.5) freqA else freqB
                    val wave = sin(2.0 * PI * freq * t) + 0.12 * sin(2.0 * PI * freq * 2.0 * t)
                    val env = when {
                        t < 0.015 -> t / 0.015
                        t > durationSec - 0.03 -> (durationSec - t) / 0.03
                        else -> 1.0
                    }
                    pcm[i] = (wave * 0.50 * env * Short.MAX_VALUE)
                        .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                Pair(pcm, 1850L)
            }

            // パターン2: αZX 内線着信（ピピッ・ピピッ と2回短く鳴る電子音）
            2 -> {
                val durationSec = 0.42
                val totalSamples = (sampleRate * durationSec).toInt()
                val pcm = ShortArray(totalSamples)
                val freq = 1046.5 // C6
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    // 0.00〜0.14s鳴動, 0.14〜0.24s無音, 0.24〜0.38s鳴動
                    val active = (t in 0.0..0.14) || (t in 0.24..0.38)
                    val sampleVal = if (active) {
                        val localT = if (t <= 0.14) t else (t - 0.24)
                        val env = when {
                            localT < 0.01 -> localT / 0.01
                            localT > 0.12 -> (0.14 - localT) / 0.02
                            else -> 1.0
                        }.coerceIn(0.0, 1.0)
                        val wave = sin(2.0 * PI * freq * t) + 0.15 * sin(2.0 * PI * freq * 2.0 * t)
                        (wave * 0.52 * env * Short.MAX_VALUE).toInt()
                    } else {
                        0
                    }
                    pcm[i] = sampleVal.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                Pair(pcm, 1500L)
            }

            // デフォルト（パターン0）: αZX 外線標準（NTTビジネスフォン定番の軽快な「プルルルル…」電子ベル）
            else -> {
                val durationSec = 1.0
                val totalSamples = (sampleRate * durationSec).toInt()
                val pcm = ShortArray(totalSamples)
                val freqA = 987.8  // B5
                val freqB = 1244.5 // D#6（NTT電子着信音らしい長三度インターバル）
                val switchHz = 18.0
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val freq = if (((t * switchHz) % 1.0) < 0.5) freqA else freqB
                    val wave = sin(2.0 * PI * freq * t) + 0.15 * sin(2.0 * PI * freq * 2.0 * t)
                    val env = when {
                        t < 0.015 -> t / 0.015
                        t > durationSec - 0.03 -> (durationSec - t) / 0.03
                        else -> 1.0
                    }
                    pcm[i] = (wave * 0.52 * env * Short.MAX_VALUE)
                        .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                Pair(pcm, 1900L)
            }
        }
    }

    private fun startRingLoop(toneType: Int) {
        stopRingLoop()
        isRingingActive = true

        ringThread = Thread {
            val sampleRate = 22050
            val (pcm, pauseMs) = buildAlphaZxPcm(sampleRate, toneType)
            val burstMs = (pcm.size * 1000L) / sampleRate

            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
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
                .setBufferSizeInBytes(maxOf(minBuffer, pcm.size * 2))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            try {
                track.write(pcm, 0, pcm.size)

                while (isRingingActive && !Thread.currentThread().isInterrupted) {
                    vibrateOnce()
                    track.stop()
                    track.reloadStaticData()
                    track.play()

                    val totalWait = burstMs + pauseMs
                    var elapsed = 0L
                    while (isRingingActive && elapsed < totalWait) {
                        Thread.sleep(40L)
                        elapsed += 40L
                    }
                }
            } catch (_: InterruptedException) {
            } catch (_: Exception) {
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {}
            }
        }.apply { start() }
    }

    private fun stopRingLoop() {
        isRingingActive = false
        ringThread?.interrupt()
        ringThread = null
    }

    private fun vibrateOnce() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(350)
            }
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        clearAllCallbacks()
        super.onDestroy()
    }
}
