package com.example.myapplication

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.View
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.math.max

@OptIn(ExperimentalGetImage::class)
class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var overlayView: OverlayView

    // 面板
    private lateinit var txtDistance: TextView
    private lateinit var txtThreshold: TextView
    private lateinit var seekThreshold: SeekBar
    private lateinit var switchTest: Switch
    private lateinit var txtMock: TextView
    private lateinit var seekMock: SeekBar
    private lateinit var txtAlert: TextView

    private var carDetector: CarDetector? = null
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var screenW = 0
    private var screenH = 0
    private val smoother = DistanceSmoother(5)

    // 偏好
    private val prefs by lazy { getSharedPreferences("cfg", Context.MODE_PRIVATE) }
    private var thresholdM = 20
    private var testMode = false
    private var mockDistanceM = 30
    private var lastDistanceM: Double? = null

    private lateinit var vibrator: Vibrator

    // ===== 警報控制 =====
    private var alarmOn = false
    private var lastBelowTs = 0L
    private var lastAboveTs = 0L
    private val debounceOnMs = 500L
    private val debounceOffMs = 1000L
    private var appStartTs = 0L            // 暖機起始時間
    private val warmUpMs = 1500L           // 開啟後前1.5秒靜音
    private var hasAnyDetection = false    // 要先偵測過前車才允許鳴叫
    // ===================

    companion object {
        private const val REQUEST_CODE_CAMERA = 10
        private const val PREF_THRESHOLD = "threshold_m"
        private const val PREF_TESTMODE = "test_mode"
        private const val PREF_MOCK = "mock_m"
        private const val TEST_MODE_LOG_ONLY = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_panel)
        findViewById<View>(R.id.panel)?.bringToFront()

        appStartTs = System.currentTimeMillis()

        // 初始化畫面元素
        previewView   = findViewById(R.id.previewView)
        overlayView   = findViewById(R.id.overlayView)
        txtDistance   = findViewById(R.id.txtDistance)
        txtThreshold  = findViewById(R.id.txtThreshold)
        seekThreshold = findViewById(R.id.seekThreshold)
        switchTest    = findViewById(R.id.switchTest)
        txtMock       = findViewById(R.id.txtMock)
        seekMock      = findViewById(R.id.seekMock)
        txtAlert      = findViewById(R.id.txtAlert)

        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        previewView.post {
            screenW = previewView.width
            screenH = previewView.height
        }

        // 偏好
        thresholdM = prefs.getInt(PREF_THRESHOLD, 20).coerceAtLeast(1)
        testMode = prefs.getBoolean(PREF_TESTMODE, false)
        mockDistanceM = prefs.getInt(PREF_MOCK, 30).coerceAtLeast(1)
        switchTest.isChecked = testMode

        txtThreshold.text = "警報門檻：$thresholdM m"
        seekThreshold.progress = thresholdM
        txtMock.text = "模擬距離：$mockDistanceM m"
        seekMock.progress = mockDistanceM
        txtAlert.visibility = View.GONE
        txtDistance.text = "距離：-- m"

        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

        // 初始化音效
        AlarmSoundManager.init(this, R.raw.alarm_beep)
        AlarmSoundManager.setLooping(true)

        // 面板事件
        seekThreshold.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                thresholdM = v.coerceAtLeast(1)
                txtThreshold.text = "警報門檻：$thresholdM m"
                prefs.edit().putInt(PREF_THRESHOLD, thresholdM).apply()
                currentDistanceM()?.let { updateDistanceAndAlert(it) }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        switchTest.setOnCheckedChangeListener { _, isOn ->
            testMode = isOn
            prefs.edit().putBoolean(PREF_TESTMODE, testMode).apply()
            val d = currentDistanceM()
            if (d != null) updateDistanceAndAlert(d) else showNoVehicle()
        }

        seekMock.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                mockDistanceM = v.coerceAtLeast(1)
                txtMock.text = "模擬距離：$mockDistanceM m"
                prefs.edit().putInt(PREF_MOCK, mockDistanceM).apply()
                if (testMode) updateDistanceAndAlert(mockDistanceM.toDouble())
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // 載入模型
        try {
            assets.openFd("efficientdet_lite2.tflite").use { fd ->
                Log.d("MODEL", "tflite length = ${fd.length} bytes")
            }
            carDetector = CarDetector(this)
        } catch (e: Exception) {
            Log.e("MODEL", "CarDetector init FAILED", e)
            txtDistance.text = "Model load failed"
        }

        if (allPermissionsGranted()) startCamera() else {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.CAMERA), REQUEST_CODE_CAMERA
            )
        }
    }

    private fun allPermissionsGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED

    // CameraX 啟動
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build().also {
                    it.setAnalyzer(cameraExecutor, this::processImageProxy)
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                )
            } catch (e: Exception) {
                Log.e("Camera", "bind error", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** 轉換框座標 */
    private fun mapNormalizedBoxToView(norm: RectF, srcRotatedW: Int, srcRotatedH: Int, viewW: Int, viewH: Int): Rect {
        val scale = max(viewW / srcRotatedW.toFloat(), viewH / srcRotatedH.toFloat())
        val drawnW = srcRotatedW * scale
        val drawnH = srcRotatedH * scale
        val dx = (viewW - drawnW) / 2f
        val dy = (viewH - drawnH) / 2f
        val l = dx + norm.left * drawnW
        val t = dy + norm.top * drawnH
        val r = dx + norm.right * drawnW
        val b = dy + norm.bottom * drawnH
        return Rect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
    }

    data class ViewDet(val rect: Rect, val score: Float)

    private fun processImageProxy(imageProxy: ImageProxy) {
        val rotation = imageProxy.imageInfo.rotationDegrees
        val detector = carDetector

        if (detector == null) {
            runOnUiThread { showNoVehicle("Model not ready") }
            imageProxy.close()
            return
        }

        val vehicles: List<CarResult> = try {
            detector.detect(imageProxy)
        } catch (e: Exception) {
            Log.e("Detector", "detect failed", e)
            emptyList()
        }

        if (screenW == 0 || screenH == 0) {
            runOnUiThread { showNoVehicle("Estimating...") }
            imageProxy.close()
            return
        }

        val crop = imageProxy.cropRect
        val srcRotW = if (rotation % 180 == 0) crop.width() else crop.height()
        val srcRotH = if (rotation % 180 == 0) crop.height() else crop.width()

        val boxesInView: List<ViewDet> = vehicles.map { car ->
            val vr = mapNormalizedBoxToView(car.box, srcRotW, srcRotH, previewView.width, previewView.height)
            ViewDet(vr, car.score)
        }

        val roi = FrontCarHeuristics.frontRoi(screenW, screenH)
        val candidates = boxesInView.filter { FrontCarHeuristics.rectIoU(it.rect, roi) > 0.2f }.map { it.rect }
        val front = FrontCarHeuristics.pickFrontCar(candidates, screenW, screenH)

        runOnUiThread {
            if (front != null) {
                hasAnyDetection = true
                val px = front.width()
                val distance = if (testMode) mockDistanceM.toDouble()
                else DistanceEstimator.estimateDistance(px, 1.8f, 920f)

                lastDistanceM = distance
                val smooth = smoother.push(distance)
                overlayView.update(roi, front)
                overlayView.setDistance(smooth.toFloat(), 12f)
                updateDistanceAndAlert(smooth)
            } else {
                overlayView.update(roi, null)
                overlayView.setDistance(null, 12f)
                lastDistanceM = null
                showNoVehicle()
            }
        }
        imageProxy.close()
    }

    private fun currentDistanceM(): Double? =
        if (testMode) mockDistanceM.toDouble() else lastDistanceM

    private fun updateDistanceAndAlert(distanceM: Double) {
        val now = System.currentTimeMillis()
        txtDistance.text = "距離：${"%.1f".format(distanceM)} m"

        // 暖機期或還沒看過車 → 不鳴叫
        if (now - appStartTs < warmUpMs || !hasAnyDetection) {
            stopAlarmCompletely()
            txtAlert.visibility = View.GONE
            return
        }

        val tooClose = distanceM < thresholdM
        txtAlert.visibility = if (tooClose) View.VISIBLE else View.GONE
        if (tooClose && !alarmOn) triggerHaptics()

        if (tooClose) {
            if (lastBelowTs == 0L) lastBelowTs = now
            lastAboveTs = 0L
            if (!alarmOn && now - lastBelowTs >= debounceOnMs) {
                alarmOn = true
                AlarmSoundManager.play(this)
            }
        } else {
            if (lastAboveTs == 0L) lastAboveTs = now
            lastBelowTs = 0L
            if (alarmOn && now - lastAboveTs >= debounceOffMs) {
                stopAlarmCompletely()
            }
        }
    }

    private fun stopAlarmCompletely() {
        alarmOn = false
        lastBelowTs = 0L
        lastAboveTs = 0L
        AlarmSoundManager.stop()
    }

    private fun showNoVehicle(extra: String? = null) {
        txtDistance.text = if (extra == null) "距離：-- m" else "距離：-- m   ($extra)"
        txtAlert.visibility = View.GONE
        stopAlarmCompletely()
    }

    private fun triggerHaptics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(180)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_CAMERA &&
            grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) startCamera()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAlarmCompletely()
        AlarmSoundManager.release()
        cameraExecutor.shutdown()
    }
}
