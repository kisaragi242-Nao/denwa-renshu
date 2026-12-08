package com.example.denwa

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var phraseInput: EditText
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
    private var toneGenerator: ToneGenerator? = null
    private var state = "idle" // idle | waiting | ringing | talking
    private var count = 0

    private val ringRunnable = object : Runnable {
        override fun run() {
            if (state != "ringing") return
            playRingToneAndVibrate()
            handler.postDelayed(this, 1800L)
        }
    }

    private var waitRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        toneGenerator = ToneGenerator(AudioManager.STREAM_RING, 80)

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
            setPadding(0, 0, 0, 32)
        }
        root.addView(title)

        root.addView(createLabel("発声する社名・挨拶"))
        phraseInput = createEditText("お電話ありがとうございます、〇〇株式会社でございます", InputType.TYPE_CLASS_TEXT)
        root.addView(phraseInput)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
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
        handler.removeCallbacks(ringRunnable)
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
            handler.post(ringRunnable)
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

    private fun playRingToneAndVibrate() {
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 750)
        } catch (_: Exception) {}

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(450)
            }
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        clearAllCallbacks()
        toneGenerator?.release()
        toneGenerator = null
        super.onDestroy()
    }
}
