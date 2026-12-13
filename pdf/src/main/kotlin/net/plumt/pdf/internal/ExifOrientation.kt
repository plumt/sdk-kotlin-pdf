package net.plumt.pdf.internal

import android.graphics.Matrix
import android.media.ExifInterface
import java.io.IOException
import java.io.InputStream

/**
 * 카메라 JPEG 의 EXIF Orientation 처리. 세로로 찍은 사진은 가로 픽셀로 저장되고 방향 값만 붙어 있어,
 * 읽는 쪽이 돌려야 눈에 보이는 모양과 크기가 된다.
 */
internal object ExifOrientation {

    /** 90도·270도 계열이면 보이는 가로·세로가 저장 픽셀과 뒤바뀐다. */
    fun swapsAxes(orientation: Int): Boolean = when (orientation) {
        ExifInterface.ORIENTATION_TRANSPOSE,
        ExifInterface.ORIENTATION_ROTATE_90,
        ExifInterface.ORIENTATION_TRANSVERSE,
        ExifInterface.ORIENTATION_ROTATE_270,
        -> true
        else -> false
    }

    /** 방향 값을 바로잡는 변환. 돌릴 것이 없으면 null. */
    fun matrix(orientation: Int): Matrix? {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.setRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.setRotate(-90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(270f)
            else -> return null
        }
        return m
    }

    /** 스트림에서 방향 값을 읽는다. 못 읽으면 보통([ExifInterface.ORIENTATION_NORMAL]). */
    fun read(stream: InputStream): Int = try {
        ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: IOException) {
        // 방향 정보가 없거나 깨진 파일 — 돌리지 않고 저장 픽셀 그대로 쓴다
        ExifInterface.ORIENTATION_NORMAL
    }
}
