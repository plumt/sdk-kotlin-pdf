package net.plumt.pdf.sample

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import net.plumt.pdf.PdfSettings
import net.plumt.pdf.PdfWriteResult
import net.plumt.pdf.PdfWriter
import java.io.File

/** 만든 이미지 두 장을 PDF 로 쓰고 결과를 보여 준다. R8 release 에서 SDK 진입점이 살아남는지 본다. */
class MainActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val status = TextView(this).apply { text = "대기" }
        val button = Button(this).apply { text = "PDF 만들기" }
        setContentView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(button); addView(status) })
        val writer = PdfWriter.create(this)
        button.setOnClickListener {
            scope.launch {
                val images = listOf(image("a.png", Color.RED), image("b.png", Color.BLUE))
                val file = File(cacheDir, "sample.pdf")
                val result = file.outputStream().use { writer.write(images, it, PdfSettings()) { done -> runOnUiThread { status.text = "$done 장" } } }
                status.text = when (result) {
                    is PdfWriteResult.Written -> "완료 ${result.pageCount}장 ${file.length()}B"
                    is PdfWriteResult.Failed -> "실패 ${result.error}"
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun image(name: String, color: Int): Uri {
        val file = File(cacheDir, name)
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file)
    }
}
