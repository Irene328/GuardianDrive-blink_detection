package com.example.guardiandrive

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class LoginActivity : AppCompatActivity() {

    private lateinit var firebaseAuth: FirebaseAuth
    private lateinit var googleSignInClient: GoogleSignInClient
    private val RC_SIGN_IN = 100
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        firebaseAuth = FirebaseAuth.getInstance()

        // 找到 UI 元件
        val edtEmail = findViewById<EditText>(R.id.edtEmail)
        val edtPassword = findViewById<EditText>(R.id.edtPassword1)
        val btnLogin = findViewById<Button>(R.id.btnTestConnection)
        val btnRegister = findViewById<Button>(R.id.btnRegister)
        val btnGoogleLogin = findViewById<ImageButton>(R.id.btnGoogleLogin)

        // 設定 Google 登入選項
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()

        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // 設定按鈕監聽器
        btnGoogleLogin.setOnClickListener {
            signIn()
        }

        // 登入按鈕：驗證帳號密碼
        btnLogin.setOnClickListener {
            val email = edtEmail.text.toString().trim()
            val password = edtPassword.text.toString()
            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "請輸入電子郵件和密碼", Toast.LENGTH_SHORT).show()
            } else {
                loginUser(email, password)
            }
        }

        // 註冊按鈕：新增使用者
        btnRegister.setOnClickListener {
            val email = edtEmail.text.toString().trim()
            val name = email.substringBefore("@")
            if (email.isEmpty()) {
                Toast.makeText(this, "請輸入電子郵件", Toast.LENGTH_SHORT).show()
            } else {
                registerUser(name, email)
            }
        }
    }

    // 負責登入的函式：發送 POST 請求到後端
    private fun loginUser(email: String, password: String) {
        val url = "http://10.0.2.2:8080/api/login.php"
        val formBody = FormBody.Builder()
            .add("email", email)
            .add("password", password)
            .build()

        val request = Request.Builder()
            .url(url)
            .post(formBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@LoginActivity, "❌ 無法連線伺服器", Toast.LENGTH_SHORT).show()
                }
                Log.e("Login", "連線錯誤: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                val jsonData = response.body?.string()
                runOnUiThread {
                    if (response.isSuccessful && jsonData != null) {
                        try {
                            val jsonResponse = JSONObject(jsonData)
                            val status = jsonResponse.getString("status")

                            if (status == "success") {
                                Toast.makeText(this@LoginActivity, "✅ 登入成功", Toast.LENGTH_SHORT).show()
                                startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                                finish()
                            } else {
                                val message = jsonResponse.getString("message")
                                Toast.makeText(this@LoginActivity, "❌ 登入失敗：$message", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(this@LoginActivity, "伺服器回應格式異常", Toast.LENGTH_SHORT).show()
                            Log.e("Login", "JSON 解析錯誤: ${e.message}")
                        }
                    } else {
                        Toast.makeText(this@LoginActivity, "伺服器回應異常", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    // 註冊使用者函式：發送 POST 請求
    private fun registerUser(name: String, email: String) {
        val url = "http://10.0.2.2:8080/api/add_user.php"
        val json = "name=$name&email=$email"
        val body = json.toRequestBody("application/x-www-form-urlencoded".toMediaTypeOrNull())

        val request = Request.Builder()
            .url(url)
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@LoginActivity, "❌ 無法連線伺服器", Toast.LENGTH_SHORT).show()
                }
                Log.e("Register", "連線錯誤: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                runOnUiThread {
                    if (response.isSuccessful) {
                        Toast.makeText(this@LoginActivity, "✅ 註冊成功", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@LoginActivity, "⚠️ 註冊失敗，狀態碼 ${response.code}", Toast.LENGTH_SHORT).show()
                    }
                }
                Log.d("Register", "回應碼: ${response.code}")
            }
        })
    }

    // Google 登入邏輯
    private fun signIn() {
        val signInIntent = googleSignInClient.signInIntent
        startActivityForResult(signInIntent, RC_SIGN_IN)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == RC_SIGN_IN) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                firebaseAuthWithGoogle(account)
            } catch (e: ApiException) {
                Toast.makeText(this, "Google 登入失敗：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun firebaseAuthWithGoogle(account: GoogleSignInAccount) {
        val credential = GoogleAuthProvider.getCredential(account.idToken, null)
        firebaseAuth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                } else {
                    Toast.makeText(this, "Firebase 登入失敗", Toast.LENGTH_SHORT).show()
                }
            }
    }
}