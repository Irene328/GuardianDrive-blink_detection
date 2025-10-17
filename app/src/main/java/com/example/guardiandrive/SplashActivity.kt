package com.example.guardiandrive

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        //  測試模式：直接跳轉到 MainActivity（跳過登入）
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, 1000) // 1 秒後進入主畫面
        
        // 正式版本時，改回下面這行：
        // startActivity(Intent(this, LoginActivity::class.java))
    }
}
