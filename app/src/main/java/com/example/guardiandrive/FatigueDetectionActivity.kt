package com.example.guardiandrive

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.guardiandrive.databinding.ActivityFatigueDetectionBinding
import com.tencent.yolov8ncnn.Yolov8DetectorAPI
import com.tencent.yolov8ncnn.Yolov8DetectorAPI.*

/**
 * 疲勞檢測 Activity
 * 使用 YOLOv8 即時偵測駕駛員的疲勞狀態
 */
class FatigueDetectionActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var binding: ActivityFatigueDetectionBinding
    private lateinit var detector: Yolov8DetectorAPI
    
    private val handler = Handler(Looper.getMainLooper())
    private var isMonitoring = false

    // 相機權限請求
    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                initializeDetector()
            } else {
                Toast.makeText(this, "需要相機權限才能使用疲勞檢測", Toast.LENGTH_LONG).show()
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFatigueDetectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 設定 ActionBar
        supportActionBar?.apply {
            title = "疲勞檢測"
            setDisplayHomeAsUpEnabled(true)
        }

        // 設定 SurfaceView
        binding.cameraView.holder.setFormat(PixelFormat.RGBA_8888)
        binding.cameraView.holder.addCallback(this)

        // 返回按鈕
        binding.btnBack.setOnClickListener {
            finish()
        }

        // 初始化偵測器
        detector = Yolov8DetectorAPI()
        
        // 設定信心度調整 SeekBar
        setupThresholdControls()

        // 檢查相機權限
        checkCameraPermission()
    }

    private fun checkCameraPermission() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                initializeDetector()
            }
            else -> {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    private fun initializeDetector() {
        // 使用 CPU 模式
        // 如果設備支援，可改為 DeviceType.GPU
        val success = detector.initialize(this, ModelType.YOLOV8N, DeviceType.CPU)

        if (success) {
            // 設定初始檢測閾值（與 SeekBar 初始值一致）
            val initialProb = binding.probSeekbar.progress / 100f
            val initialIou = binding.iouSeekbar.progress / 100f
            detector.setThresholds(initialProb, initialIou)
            
            binding.statusText.text = "疲勞檢測系統已就緒"
            binding.statusText.setTextColor(getColor(android.R.color.holo_green_light))
            
            Toast.makeText(this, "疲勞檢測系統已初始化", Toast.LENGTH_SHORT).show()
        } else {
            binding.statusText.text = "初始化失敗"
            binding.statusText.setTextColor(getColor(android.R.color.holo_red_light))
            
            Toast.makeText(this, "初始化失敗，請重試", Toast.LENGTH_LONG).show()
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // 設定輸出視窗並開啟相機
        if (detector.isInitialized) {
            detector.setOutputWindow(holder.surface)
            
            // Surface 就緒後才開啟相機，避免崩潰
            Handler(Looper.getMainLooper()).postDelayed({
                openCameraIfReady()
            }, 500) // 延遲 500ms
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Surface 銷毀
    }

    override fun onResume() {
        super.onResume()
        // 相機會在 surfaceChanged 中開啟
    }
    
    private fun openCameraIfReady() {
        if (!detector.isInitialized) {
            Toast.makeText(this, "偵測器未初始化", Toast.LENGTH_SHORT).show()
            return
        }
        
        // 開啟前置相機
        val cameraOpened = detector.openFrontCamera()
        
        if (cameraOpened) {
            binding.statusText.text = "正在監控中..."
            binding.statusText.setTextColor(getColor(android.R.color.holo_blue_light))
            
            // 開始監控疲勞狀態
            startMonitoring()
        } else {
            Toast.makeText(this, "無法開啟相機", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPause() {
        super.onPause()

        // 停止監控
        stopMonitoring()

        // 關閉相機
        if (detector.isInitialized) {
            detector.closeCamera()
        }
    }

    private fun startMonitoring() {
        isMonitoring = true
        checkFatigueStatus()
    }

    private fun stopMonitoring() {
        isMonitoring = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun checkFatigueStatus() {
        if (!isMonitoring) return

        // 獲取當前疲勞狀態
        val status = detector.fatigueStatus

        // 更新 UI
        when (status) {
            FatigueStatus.FATIGUE_WARNING -> {
                // 疲勞警告
                binding.warningText.text = "疲勞警告！\n請盡快休息"
                binding.warningText.setBackgroundColor(0xFFFF9800.toInt()) // 橙色
                binding.warningText.visibility = View.VISIBLE
                
                binding.statusText.text = "檢測到疲勞跡象"
                binding.statusText.setTextColor(getColor(android.R.color.holo_orange_light))
                
                // 可以添加震動或聲音警告
                // vibrator.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            
            FatigueStatus.YAWN_WARNING -> {
                // 打哈欠警告
                binding.warningText.text = "打哈欠警告！\n建議休息"
                binding.warningText.setBackgroundColor(0xFFFF5722.toInt()) // 深橙色
                binding.warningText.visibility = View.VISIBLE
                
                binding.statusText.text = "檢測到打哈欠"
                binding.statusText.setTextColor(getColor(android.R.color.holo_red_light))
            }
            
            FatigueStatus.NORMAL -> {
                // 正常狀態
                binding.warningText.visibility = View.GONE
                
                binding.statusText.text = "狀態良好"
                binding.statusText.setTextColor(getColor(android.R.color.holo_green_light))
            }
        }

        // 每 250ms 檢查一次（避免過於頻繁）
        handler.postDelayed({ checkFatigueStatus() }, 250)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
    
    //設定信心度和 IoU 調整控件
    private fun setupThresholdControls() {
        // 信心度 SeekBar
        binding.probSeekbar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val prob = progress / 100f
                binding.probTextView.text = String.format("%.2f", prob)
                
                // 即時更新檢測閾值
                if (detector.isInitialized) {
                    val iou = binding.iouSeekbar.progress / 100f
                    detector.setThresholds(prob, iou)
                }
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        // IoU SeekBar
        binding.iouSeekbar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val iou = progress / 100f
                binding.iouTextView.text = String.format("%.2f", iou)
                
                // 即時更新檢測閾值
                if (detector.isInitialized) {
                    val prob = binding.probSeekbar.progress / 100f
                    detector.setThresholds(prob, iou)
                }
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
    }
}

