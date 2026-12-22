package com.kaigreen.xtraining.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.kaigreen.xtraining.data.RestVoiceMode
import java.util.Locale

/**
 * 休息结束提示音与语音播报纯逻辑（1:1 移植 iOS RestAlert，便于单测）
 */
object RestAlertLogic {
    /** 要不要出声：关=false，仅耳机=戴耳机才出声，总是=true */
    fun shouldSound(mode: RestVoiceMode, headphonesConnected: Boolean): Boolean = when (mode) {
        RestVoiceMode.OFF -> false
        RestVoiceMode.HEADPHONES -> headphonesConnected
        RestVoiceMode.ALWAYS -> true
    }

    /**
     * 播报文字（中英文）：
     * - 中文：「休息结束，下一组 卧推 60 公斤 8 次」
     * - 英文："Rest is over. Next set, Bench Press, 60 kilograms, 8 reps"
     */
    fun speechText(
        exercise: String,
        nextWeight: String?,
        nextReps: Int?,
        isChinese: Boolean
    ): String {
        val cleanEx = exercise.trim()
        val cleanW = nextWeight?.trim().orEmpty()
        return if (isChinese) {
            val next = buildString {
                append("下一组")
                if (cleanEx.isNotEmpty()) append(" ").append(cleanEx)
                if (cleanW.isNotEmpty()) {
                    append(" ").append(
                        cleanW.replace("kg", "公斤").replace("lb", "磅")
                    )
                }
                if (nextReps != null && nextReps > 0) append(" ").append(nextReps).append(" 次")
            }
            "休息结束，$next"
        } else {
            val next = buildString {
                append("Next set")
                if (cleanEx.isNotEmpty()) append(", ").append(cleanEx)
                if (cleanW.isNotEmpty()) {
                    append(", ").append(
                        cleanW.replace("kg", "kilograms").replace("lb", "pounds")
                    )
                }
                if (nextReps != null && nextReps > 0) append(", ").append(nextReps).append(" reps")
            }
            "Rest is over. $next"
        }
    }
}

/**
 * 休息提醒硬件控制器：
 * - 最后 3 秒：轻震一下 + 耳机/外放「嘀」
 * - 到点：连震三下 + 「叮」+ 系统 TTS 语音播报（播报时压低背景音乐，读完恢复；无中文语音包时只响提示音不崩）
 */
class RestAlertPlayer(private val context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    private var focusRequest: AudioFocusRequest? = null

    fun isHeadphonesConnected(): Boolean {
        val am = audioManager ?: return false
        val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull() ?: return false
        return outputs.any { dev ->
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
    }

    /** 倒数最后 3 秒（3, 2, 1） */
    fun onCountdownTick(vibrateOn: Boolean, voiceMode: RestVoiceMode) {
        if (vibrateOn) vibrateLight()
        if (RestAlertLogic.shouldSound(voiceMode, isHeadphonesConnected())) {
            playTone(ToneGenerator.TONE_PROP_BEEP, 90)
        }
    }

    /** 到点提醒：连震三下 + 「叮」+ 语音播报 */
    fun onRestFinished(
        exercise: String,
        nextWeight: String?,
        nextReps: Int?,
        allSetsDone: Boolean,
        vibrateOn: Boolean,
        voiceMode: RestVoiceMode
    ) {
        if (vibrateOn) vibrateTriple()
        if (!RestAlertLogic.shouldSound(voiceMode, isHeadphonesConnected())) return

        playTone(ToneGenerator.TONE_PROP_ACK, 260)

        val isZh = Locale.getDefault().language.startsWith("zh")
        val text = if (allSetsDone) {
            if (isZh) "休息结束，所有组都练完了" else "Rest is over. All sets done."
        } else {
            RestAlertLogic.speechText(exercise, nextWeight, nextReps, isZh)
        }
        speakWithDucking(text, isZh)
    }

    private fun vibrateLight() {
        runCatching {
            val vib = getVibrator() ?: return
            vib.vibrate(VibrationEffect.createOneShot(40L, 120))
        }
    }

    private fun vibrateTriple() {
        runCatching {
            val vib = getVibrator() ?: return
            val pattern = longArrayOf(0L, 160L, 90L, 160L, 90L, 200L)
            val amps = intArrayOf(0, 220, 0, 220, 0, 255)
            vib.vibrate(VibrationEffect.createWaveform(pattern, amps, -1))
        }
    }

    private fun getVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun playTone(toneType: Int, durationMs: Int) {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            tg.startTone(toneType, durationMs)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { tg.release() }
            }, (durationMs + 150).toLong())
        }
    }

    private fun requestDuckFocus() {
        val am = audioManager ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .build()
        focusRequest = req
        runCatching { am.requestAudioFocus(req) }
    }

    private fun abandonDuckFocus() {
        val am = audioManager ?: return
        focusRequest?.let { req ->
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun speakWithDucking(text: String, isZh: Boolean) {
        val locale = if (isZh) Locale.SIMPLIFIED_CHINESE else Locale.US
        if (tts == null) {
            pendingSpeech = text
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts ?: return@TextToSpeech
                        val avail = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                        if (avail == TextToSpeech.LANG_MISSING_DATA || avail == TextToSpeech.LANG_NOT_SUPPORTED) {
                            ttsReady = false
                            pendingSpeech = null
                            return@TextToSpeech
                        }
                        ttsReady = true
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) { abandonDuckFocus() }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) { abandonDuckFocus() }
                        })
                        pendingSpeech?.let { msg ->
                            pendingSpeech = null
                            doSpeak(engine, msg)
                        }
                    }
                }
            }
        } else if (ttsReady) {
            val engine = tts ?: return
            val avail = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (avail != TextToSpeech.LANG_MISSING_DATA && avail != TextToSpeech.LANG_NOT_SUPPORTED) {
                doSpeak(engine, text)
            }
        }
    }

    private fun doSpeak(engine: TextToSpeech, text: String) {
        runCatching {
            requestDuckFocus()
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "xt_rest_done_${System.currentTimeMillis()}")
        }.onFailure {
            abandonDuckFocus()
        }
    }

    fun release() {
        abandonDuckFocus()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        pendingSpeech = null
    }
}
