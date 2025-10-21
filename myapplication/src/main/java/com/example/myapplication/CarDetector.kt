package com.example.myapplication

import android.content.Context
import android.graphics.*
import android.util.Log
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.vision.detector.Detection
import org.tensorflow.lite.task.vision.detector.ObjectDetector
import org.tensorflow.lite.task.vision.detector.ObjectDetector.ObjectDetectorOptions
import java.io.ByteArrayOutputStream
import java.util.Locale

data class CarResult(
    val box: RectF,   // 0..1 正規化（以「crop 後且旋正」的影像為基準）
    val score: Float,
    val label: String
)

class CarDetector(
    context: Context,
    modelAssetPath: String = "efficientdet_lite2.tflite",
    scoreThreshold: Float = 0.30f,
    maxResults: Int = 10
) {
    private val detector: ObjectDetector

    // 想只保留車類就設 FILTER_ONLY_VEHICLES = true
    private val FILTER_ONLY_VEHICLES = false
    private val VEHICLES = setOf("car", "truck", "bus", "motorcycle", "vehicle", "automobile")

    init {
        val options = ObjectDetectorOptions.builder()
            .setScoreThreshold(scoreThreshold)
            .setMaxResults(maxResults)
            .build()
        detector = ObjectDetector.createFromFileAndOptions(context, modelAssetPath, options)
    }

    /** 直接吃 ImageProxy：處理 cropRect + rotation + 正規化，並印出偵錯 log */
    fun detect(imageProxy: ImageProxy): List<CarResult> {
        val img = imageProxy.image ?: return emptyList()

        // 1) YUV_420_888 -> Bitmap（整張）
        val full = yuv420ToBitmap(img)

        // 2) 依 CameraX 的 cropRect 裁切（PreviewView 只顯示這塊）
        val cr = imageProxy.cropRect
        val x = cr.left.coerceAtLeast(0)
        val y = cr.top.coerceAtLeast(0)
        val w = (cr.width()).coerceAtMost(full.width - x)
        val h = (cr.height()).coerceAtMost(full.height - y)
        val cropped = if (x == 0 && y == 0 && w == full.width && h == full.height) {
            full
        } else {
            Bitmap.createBitmap(full, x, y, w, h)
        }

        // 3) 旋正（與 PreviewView 同方向）
        val rot = imageProxy.imageInfo.rotationDegrees
        val upright = if (rot != 0) {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, m, true)
        } else cropped

        // 4) 推論
        val tensor = TensorImage.fromBitmap(upright)
        val results: List<Detection> = detector.detect(tensor)

        val W = upright.width.toFloat()
        val H = upright.height.toFloat()
        val out = ArrayList<CarResult>()

        // —— 逐筆偵錯：原始標籤 / 分數 / 像素框 ——
        for (d in results) {
            val best = d.categories.maxByOrNull { it.score } ?: continue

            // 兼容舊/新版欄位：優先 label；若無再反射拿 categoryName
            val rawName = runCatching { best.label }
                .getOrElse {
                    runCatching {
                        best.javaClass.getMethod("getCategoryName").invoke(best) as String
                    }.getOrElse { "" }
                }
            val nameLower = rawName.lowercase(Locale.ROOT)

            Log.d(
                "LABELS",
                "raw=$rawName, score=${"%.2f".format(best.score)}, bbox=${d.boundingBox}"
            )

            if (FILTER_ONLY_VEHICLES && nameLower !in VEHICLES) continue

            val r = d.boundingBox // 以 upright 像素為基準的 RectF
            val norm = RectF(
                (r.left / W).coerceIn(0f, 1f),
                (r.top / H).coerceIn(0f, 1f),
                (r.right / W).coerceIn(0f, 1f),
                (r.bottom / H).coerceIn(0f, 1f)
            )
            out.add(CarResult(norm, best.score, nameLower))
        }

        // —— 總結偵錯：本幀總偵測數 / 最終保留數（tag=LABELS）——
        Log.d(
            "LABELS",
            "detections=${results.size}, kept=${out.size}" +
                    (if (out.isNotEmpty())
                        ", keptList=" + out.joinToString { "${it.label}:${"%.2f".format(it.score)}" }
                    else "")
        )

        return out
    }

    // —— 通用 YUV → Bitmap（NV21 → JPEG）——
    private fun yuv420ToBitmap(image: android.media.Image): Bitmap {
        val y = image.planes[0].buffer
        val u = image.planes[1].buffer
        val v = image.planes[2].buffer
        val ySize = y.remaining()
        val uSize = u.remaining()
        val vSize = v.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        y.get(nv21, 0, ySize)
        v.get(nv21, ySize, vSize)               // V
        u.get(nv21, ySize + vSize, uSize)       // U

        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 95, out)
        val bytes = out.toByteArray()
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }
}
