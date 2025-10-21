package com.example.myapplication

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import androidx.core.net.toUri

object AlarmSoundManager {
    private const val TAG = "ALARM"

    private var player: MediaPlayer? = null
    private var currentResId: Int = 0
    private var isLooping = true

    private const val PREFS = "alarm_prefs"
    private const val KEY_RES_ID = "alarm_res_id"

    /** App 啟動時呼叫；帶入預設音效（raw 資源 ID） */
    fun init(context: Context, defaultResId: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        currentResId = prefs.getInt(KEY_RES_ID, defaultResId)
        prepare(context)
    }

    /** 切換是否循環播放（預設 true） */
    fun setLooping(loop: Boolean) {
        isLooping = loop
        player?.isLooping = loop
    }

    /** 播放（已自動處理音訊焦點） */
    fun play(context: Context) {
        if (requestFocus(context)) {
            if (player == null) prepare(context)
            player?.let {
                if (!it.isPlaying) {
                    it.setVolume(1f, 1f) // 確保不是 0
                    try {
                        it.start()
                        Log.d(TAG, "play() started")
                    } catch (e: Exception) {
                        Log.e(TAG, "play() failed, re-prepare", e)
                        prepare(context)
                        try {
                            it.start()
                        } catch (e2: Exception) {
                            Log.e(TAG, "play() failed again", e2)
                        }
                    }
                } else {
                    Log.d(TAG, "play() ignored: already playing")
                }
            }
        } else {
            Log.w(TAG, "requestAudioFocus() failed")
        }
    }

    /** 停止（保留實例以便下次快速播放），並釋放音訊焦點 */
    fun stop() {
        player?.let {
            if (it.isPlaying) {
                it.pause()
                it.seekTo(0)
                Log.d(TAG, "stop(): paused & rewound")
            }
        }
        abandonFocus()
    }

    /** 變更音效（raw 資源 ID），會立即套用並記住 */
    fun setTone(context: Context, resId: Int) {
        currentResId = resId
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_RES_ID, resId).apply()
        prepare(context)
    }

    fun getToneResId(): Int = currentResId

    /** 完全釋放播放器資源（例如 Activity onDestroy 時） */
    fun release() {
        try {
            player?.release()
        } catch (_: Exception) { }
        player = null
        abandonFocus()
    }

    // -------------------- 內部實作 --------------------

    private fun prepare(context: Context) {
        releasePlayerOnly()

        if (currentResId == 0) {
            Log.w(TAG, "prepare(): currentResId == 0 (no tone set)")
            return
        }

        val uri = "android.resource://${context.packageName}/$currentResId".toUri()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    // 警報用途路由，若要較溫和可改成 USAGE_ASSISTANCE_SONIFICATION
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            try {
                setDataSource(context, uri)
                isLooping = this@AlarmSoundManager.isLooping
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra; re-creating")
                    try {
                        reset()
                    } catch (_: Exception) { }
                    false // 交回上層處理
                }
                prepare() // raw 小檔同步即可；若檔案較大可改 prepareAsync()
                Log.d(TAG, "prepare(): ok (resId=$currentResId)")
            } catch (e: Exception) {
                Log.e(TAG, "prepare() failed for uri=$uri", e)
                try {
                    release()
                } catch (_: Exception) { }
            }
        }
    }

    private fun releasePlayerOnly() {
        try {
            player?.release()
        } catch (_: Exception) { }
        player = null
    }

    /** 音訊焦點：API 26+ 用新 API、以下用舊 API */
    private var focusReq: AudioFocusRequest? = null
    private var audioManager: AudioManager? = null

    private fun requestFocus(context: Context): Boolean {
        val am = audioManager ?: (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also {
            audioManager = it
        }

        return if (Build.VERSION.SDK_INT >= 26) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            focusReq = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                /* l = */ null,
                /* streamType = */ AudioManager.STREAM_MUSIC,
                /* durationHint = */ AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            focusReq?.let {
                try { am.abandonAudioFocusRequest(it) } catch (_: Exception) { }
            }
        } else {
            @Suppress("DEPRECATION")
            try { am.abandonAudioFocus(null) } catch (_: Exception) { }
        }
        focusReq = null
    }
}
