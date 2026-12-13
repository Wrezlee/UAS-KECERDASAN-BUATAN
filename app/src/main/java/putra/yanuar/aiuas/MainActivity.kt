package putra.yanuar.aiuas

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var classifier: TomatoClassifier
    private lateinit var imgPreview: ImageView
    private lateinit var tvHasil: TextView
    private lateinit var tvDetail: TextView
    private lateinit var tvSaran: TextView
    private lateinit var fotoUri: Uri

    private val executor = Executors.newSingleThreadExecutor()

    // Label -> (nama tampilan, saran umum). Cocokkan saran dengan sumber pertanian dan cantumkan di laporan.
    private val info = mapOf(
        "Tomato___Bacterial_spot" to Pair(
            "Bercak bakteri (Bacterial spot)",
            "Buang dan musnahkan daun terinfeksi, siram di area tanah (bukan daun), dan hindari bekerja di kebun saat tanaman basah."
        ),
        "Tomato___Early_blight" to Pair(
            "Hawar daun awal (Early blight)",
            "Pangkas daun bawah yang bercak, atur jarak tanam agar sirkulasi udara baik, dan lakukan rotasi tanaman."
        ),
        "Tomato___Late_blight" to Pair(
            "Hawar daun lambat (Late blight)",
            "Cepat menyebar saat lembap. Cabut dan musnahkan tanaman yang parah, dan konsultasikan pengendalian kimia ke penyuluh pertanian."
        ),
        "Tomato___Leaf_Mold" to Pair(
            "Jamur daun (Leaf mold)",
            "Kurangi kelembapan, perbaiki sirkulasi udara, dan buang daun yang terinfeksi."
        ),
        "Tomato___Septoria_leaf_spot" to Pair(
            "Bercak daun Septoria",
            "Buang daun terinfeksi, hindari percikan air ke daun, dan bersihkan sisa tanaman sakit setelah panen."
        ),
        "Tomato___healthy" to Pair(
            "Sehat",
            "Daun terlihat sehat. Lanjutkan perawatan dan pantau secara berkala."
        )
    )

    private val pilihGaleri =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri?.let { proses(it) }
        }

    private val ambilFoto =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { berhasil ->
            if (berhasil) proses(fotoUri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        classifier = TomatoClassifier(this)
        imgPreview = findViewById(R.id.imgPreview)
        tvHasil = findViewById(R.id.tvHasil)
        tvDetail = findViewById(R.id.tvDetail)
        tvSaran = findViewById(R.id.tvSaran)

        findViewById<Button>(R.id.btnGaleri).setOnClickListener {
            pilihGaleri.launch("image/*")
        }

        findViewById<Button>(R.id.btnKamera).setOnClickListener {
            val file = File(cacheDir, "foto.jpg")
            fotoUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            ambilFoto.launch(fotoUri)
        }
    }

    // Dipanggil dari thread latar saja
    private fun muatBitmap(uri: Uri): Bitmap =
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(2)
            }
        } else {
            val opt = BitmapFactory.Options().apply { inSampleSize = 2 }
            contentResolver.openInputStream(uri)!!.use {
                BitmapFactory.decodeStream(it, null, opt)!!
            }
        }

    private fun proses(uri: Uri) {
        tvHasil.text = "Memproses..."
        tvDetail.text = ""
        tvSaran.text = ""

        executor.execute {
            try {
                val bitmap = muatBitmap(uri)             // kerja berat di thread latar
                val prob = classifier.classify(bitmap)   // inferensi di thread latar
                runOnUiThread { tampilkan(bitmap, prob) }
            } catch (e: Exception) {
                runOnUiThread {
                    tvHasil.text = "Gagal memproses gambar"
                    Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Dipanggil dari thread UI saja
    private fun tampilkan(bitmap: Bitmap, prob: FloatArray) {
        imgPreview.setImageBitmap(bitmap)

        val urut = prob.indices.sortedByDescending { prob[it] }
        val top = urut[0]
        val label = classifier.labels[top]
        val conf = prob[top] * 100

        if (conf < 60f) {
            tvHasil.text = "Kurang yakin (${"%.1f".format(conf)}%)"
            tvSaran.text = "Coba foto lebih dekat, fokus pada satu daun, dengan cahaya yang cukup."
        } else {
            val (nama, saran) = info[label] ?: Pair(label, "")
            tvHasil.text = "$nama (${"%.1f".format(conf)}%)"
            tvSaran.text = saran
        }

        tvDetail.text = urut.take(3).joinToString("\n") {
            "${classifier.labels[it].removePrefix("Tomato___")}: ${"%.1f".format(prob[it] * 100)}%"
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        classifier.close()
        super.onDestroy()
    }
}