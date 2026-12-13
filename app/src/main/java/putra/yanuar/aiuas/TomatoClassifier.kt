package putra.yanuar.aiuas

import android.content.Context
import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.Interpreter

class TomatoClassifier(context: Context) {

    private val size = 224
    private val interpreter: Interpreter
    val labels: List<String> = context.assets.open("labels.txt")
        .bufferedReader().readLines().filter { it.isNotBlank() }

    init {
        val bytes = context.assets.open("tomato_disease.tflite").readBytes()
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        model.put(bytes)
        model.rewind()
        interpreter = Interpreter(model)
    }

    /** Mengembalikan probabilitas tiap kelas, urutannya sama dengan labels.txt */
    fun classify(bitmap: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
        val input = ByteBuffer.allocateDirect(4 * size * size * 3).order(ByteOrder.nativeOrder())
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)
        for (p in pixels) {
            // Nilai piksel asli 0-255, TANPA normalisasi (preprocessing sudah ada di dalam model)
            input.putFloat(((p shr 16) and 0xFF).toFloat())  // R
            input.putFloat(((p shr 8) and 0xFF).toFloat())   // G
            input.putFloat((p and 0xFF).toFloat())           // B
        }
        input.rewind()

        val output = Array(1) { FloatArray(labels.size) }
        interpreter.run(input, output)
        return output[0]
    }

    fun close() = interpreter.close()
}