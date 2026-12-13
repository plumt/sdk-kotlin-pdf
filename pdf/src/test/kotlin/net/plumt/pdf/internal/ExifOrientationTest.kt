package net.plumt.pdf.internal

import android.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExifOrientationTest {

    private fun axes(orientation: Int) = if (ExifOrientation.swapsAxes(orientation)) "가로세로 바뀜" else "그대로"

    @Test
    fun `90도와 270도 계열만 가로세로가 바뀐다`() {
        assertEquals("가로세로 바뀜", axes(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals("가로세로 바뀜", axes(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals("가로세로 바뀜", axes(ExifInterface.ORIENTATION_TRANSPOSE))
        assertEquals("가로세로 바뀜", axes(ExifInterface.ORIENTATION_TRANSVERSE))
        assertEquals("그대로", axes(ExifInterface.ORIENTATION_NORMAL))
        assertEquals("그대로", axes(ExifInterface.ORIENTATION_ROTATE_180))
    }

    @Test
    fun `보통과 모르는 값은 돌릴 것이 없고 나머지 여섯 방향은 변환이 있다`() {
        assertNull(ExifOrientation.matrix(ExifInterface.ORIENTATION_NORMAL))
        assertNull(ExifOrientation.matrix(ExifInterface.ORIENTATION_UNDEFINED))
        assertNull(ExifOrientation.matrix(99))
        for (o in ExifInterface.ORIENTATION_FLIP_HORIZONTAL..ExifInterface.ORIENTATION_ROTATE_270) {
            assertNotNull("방향 $o", ExifOrientation.matrix(o))
        }
    }

    @Test
    fun `방향을 못 읽는 스트림은 돌릴 것이 없다`() {
        // 플랫폼 ExifInterface 는 빈·깨진 스트림에서 던지지 않고 UNDEFINED(0)나 NORMAL 을 돌려준다 — 어느 쪽이든 돌리지 않는다
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("broken")
        }
        for (stream in listOf(ByteArrayInputStream(ByteArray(0)), broken)) {
            val orientation = ExifOrientation.read(stream)
            assertNull(ExifOrientation.matrix(orientation))
            assertTrue(!ExifOrientation.swapsAxes(orientation))
        }
    }
}
