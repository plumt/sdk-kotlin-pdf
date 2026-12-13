package net.plumt.pdf

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfWriterFactoryTest {

    @Test
    fun `팩토리가 만든 작성기는 이미지가 없으면 출력에 쓰지 않고 실패 값을 준다`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val writer = PdfWriter.create(context, StandardTestDispatcher(testScheduler))
        val out = ByteArrayOutputStream()
        assertEquals(PdfWriteResult.Failed(PdfWriteError.NoImages), writer.write(emptyList(), out))
        assertEquals(0, out.size())
    }

    @Test
    fun `기본 디스패처로도 만들어진다`() {
        PdfWriter.create(ApplicationProvider.getApplicationContext<Context>())
    }
}
