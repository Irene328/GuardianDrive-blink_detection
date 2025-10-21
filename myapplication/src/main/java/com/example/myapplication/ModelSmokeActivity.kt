package com.example.myapplication  // ← 換成你的 package

import android.app.Activity
import android.os.Bundle
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ModelSmokeActivity : Activity() {

    private fun assetExists(name: String): Boolean {
        return try {
            assets.open(name).close(); true
        } catch (_: Exception) {
            false
        }
    }

    // 用 InputStream 讀到 Direct ByteBuffer（避免 openFd + noCompress 的限制）
    private fun loadModelBuffer(name: String): ByteBuffer {
        val input: InputStream = assets.open(name)
        val bytes = input.readBytes()
        input.close()
        val buffer = ByteBuffer.allocateDirect(bytes.size)
        buffer.order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.rewind()
        return buffer
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1) 確認模型檔在 assets
        val exists = assetExists("efficientdet_lite2.tflite")
        Log.i("MODELCHK", "asset exists? $exists")
        if (!exists) {
            Log.e("MODELCHK", "找不到 assets/efficientdet_lite2.tflite，請確認路徑與檔名（大小寫要一樣）")
            return
        }

        // 2) 載入 + 建 Interpreter（CPU，模擬器友善）
        try {
            val t0 = System.nanoTime()
            val modelBuffer = loadModelBuffer("efficientdet_lite2.tflite")
            val options = Interpreter.Options().apply {
                // setNumThreads(4) // 可選
                // 不要開 GPU/NNAPI delegate（模擬器常出包）
            }
            val interpreter = Interpreter(modelBuffer, options)
            val t1 = System.nanoTime()
            Log.i("MODELCHK", "Interpreter 建立成功，載入時間 ms = ${(t1 - t0) / 1e6}")

            val inCount = interpreter.inputTensorCount
            val outCount = interpreter.outputTensorCount
            Log.i("MODELCHK", "inputs=$inCount, outputs=$outCount")

            for (i in 0 until inCount) {
                val t = interpreter.getInputTensor(i)
                Log.i("MODELCHK", "in[$i] shape=${t.shape().contentToString()} type=${t.dataType()}")
            }
            for (i in 0 until outCount) {
                val t = interpreter.getOutputTensor(i)
                Log.i("MODELCHK", "out[$i] shape=${t.shape().contentToString()} type=${t.dataType()}")
            }
        } catch (e: UnsatisfiedLinkError) {
            // 這是最常見的「模擬器缺 ABI」錯誤
            Log.e("MODELCHK", "載入 native 函式庫失敗（多半是 ABI 不符，請用 x86_64 模擬器，且不要鎖 abiFilters）", e)
        } catch (e: Exception) {
            Log.e("MODELCHK", "建立 Interpreter 失敗（可能是模型格式/算子不支援）", e)
        }
    }
}
