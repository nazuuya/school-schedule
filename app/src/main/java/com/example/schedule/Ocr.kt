package com.example.schedule

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** Reads Russian text from a photo with Tesseract. The model is bundled in the APK at build time. */
object Ocr {

    fun recognize(context: Context, bitmap: Bitmap): String {
        val base = File(context.filesDir, "tesseract")
        val model = File(base, "tessdata/rus.traineddata")
        if (!model.exists()) {
            model.parentFile?.mkdirs()
            context.assets.open("tessdata/rus.traineddata").use { input ->
                model.outputStream().use { input.copyTo(it) }
            }
        }
        val api = TessBaseAPI()
        try {
            check(api.init(base.absolutePath, "rus")) { "Tesseract не запустился" }
            api.setImage(bitmap)
            return api.utF8Text.trim()
        } finally {
            api.recycle()
        }
    }
}
