package com.example.guardiandrive

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions

class SettingActivity : AppCompatActivity() {

    private lateinit var googleSignInClient: GoogleSignInClient
    private lateinit var logoutButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setting)

        // 設定 Google 登入選項
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .build()

        // 建立 GoogleSignInClient 實例
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // 找到登出按鈕
        logoutButton = findViewById(R.id.loggout)

        // 設定登出按鈕的點擊監聽器
        logoutButton.setOnClickListener {
            // 呼叫 signOut 方法進行登出
            googleSignInClient.signOut().addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    // 登出成功後顯示訊息
                    Toast.makeText(this, "成功登出", Toast.LENGTH_SHORT).show()
                    // 建立一個 Intent，準備從 SettingActivity 跳轉到 LoginActivity
                    val intent = Intent(this, LoginActivity::class.java)
                    // 設定 Intent 旗標以清除 Activity 堆疊
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                    // 結束目前的 SettingActivity
                    finish()
                } else {
                    // 登出失敗
                    Toast.makeText(this, "登出失敗，請重試", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}