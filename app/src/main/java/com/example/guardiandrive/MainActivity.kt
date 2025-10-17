package com.example.guardiandrive

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
import android.widget.ImageButton // 引入 ImageButton
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var btnscan: Button
    private lateinit var btnSetting: ImageButton
    private lateinit var btnTraffic: ImageButton // 宣告 traffic 按鈕
    private lateinit var btnWeather: ImageButton // 宣告 weather 按鈕
    private lateinit var btnDistance: ImageButton // 宣告 distance 按鈕

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                startCamera()
            } else {
                Toast.makeText(this, "需要相機權限才能開啟鏡頭", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 找到名為 btnscan 的按鈕
        btnscan = findViewById(R.id.btnscan)
        // 找到名為 setting 的 ImageButton
        btnSetting = findViewById(R.id.setting)
        // 找到 traffic 按鈕 (imageButton18)
        btnTraffic = findViewById(R.id.traffic)
        // 找到 weather 按鈕 (imageButton20)
        btnWeather = findViewById(R.id.weather)
        // 找到 distance 按鈕 (imageButton21)
        btnDistance = findViewById(R.id.distance)

        // 設定 btnscan 的點擊監聽器 - 啟動疲勞檢測
        btnscan.setOnClickListener {
            // 啟動 YOLOv8 疲勞檢測功能
            val intent = Intent(this, FatigueDetectionActivity::class.java)
            startActivity(intent)
        }

        // 設定 btnSetting 的點擊監聽器
        btnSetting.setOnClickListener {
            val intent = Intent(this, SettingActivity::class.java)
            startActivity(intent)
        }

        // 設定 traffic 按鈕的點擊監聽器
        btnTraffic.setOnClickListener {
            val intent = Intent(this, TrafficActivity::class.java)
            startActivity(intent)
        }

        // 設定 weather 按鈕的點擊監聽器
        btnWeather.setOnClickListener {
            val intent = Intent(this, WeatherActivity::class.java)
            startActivity(intent)
        }

        // 設定 distance 按鈕的點擊監聽器
        btnDistance.setOnClickListener {
            val intent = Intent(this, DistanceActivity::class.java)
            startActivity(intent)
        }
    }

    private fun startCamera() {
        val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (cameraIntent.resolveActivity(packageManager) != null) {
            startActivity(cameraIntent)
        } else {
            Toast.makeText(this, "設備上沒有可用的相機應用程式", Toast.LENGTH_SHORT).show()
        }
    }
}