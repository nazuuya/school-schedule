package com.example.schedule

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** Reads Russian text from a photo with Tesseract. The model is bundled in the APK at build time. */
object Ocr {

    fun recognize(context: Context, photo: Bitmap): String {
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
            api.pageSegMode = PSM_SINGLE_BLOCK
            api.setImage(prepare(photo))
            return api.utF8Text.trim()
        } finally {
            api.recycle()
        }
    }

    // Page segmentation "single uniform block": reads the table as one block of text.
    private const val PSM_SINGLE_BLOCK = 6

    /**
     * Black-and-white and twice as large: the yellow highlight of changed cells becomes
     * white (it is bright), and the black text stays readable.
     */
    private fun prepare(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val luminance = 0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)
            pixels[i] = if (luminance > 170) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        val bw = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(bw, w * 2, h * 2, true)
    }
}
