package net.plumt.pdf.internal

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.plumt.pdf.PdfWriteCallback
import net.plumt.pdf.PdfWriteError
import net.plumt.pdf.PdfWriteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallbacksTest {

    private class Recorder : PdfWriteCallback {
        val events = mutableListOf<String>()
        override fun onProgress(done: Int) { events += "p$done" }
        override fun onResult(result: PdfWriteResult) { events += "r:$result" }
    }

    @Test
    fun `진행률과 결과가 메인 디스패처에서 순서대로 온다`() = runTest {
        val main = StandardTestDispatcher(testScheduler)
        val rec = Recorder()
        val handle = launchCallback(rec, main) { progress -> progress(1); progress(2); PdfWriteResult.Written(2) }
        assertTrue(handle.isActive)
        advanceUntilIdle()
        assertEquals(listOf("p1", "p2", "r:Written(pageCount=2)"), rec.events)
        assertFalse(handle.isActive)
        assertEquals("PdfWriteHandle(active=false)", handle.toString())
    }

    @Test
    fun `취소하면 결과를 부르지 않는다`() = runTest {
        val main = StandardTestDispatcher(testScheduler)
        val rec = Recorder()
        val gate = CompletableDeferred<Unit>()
        val handle = launchCallback(rec, main) { progress ->
            progress(1)
            gate.await()
            PdfWriteResult.Failed(PdfWriteError.NoImages)
        }
        advanceUntilIdle()
        handle.cancel()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("p1"), rec.events)
        assertFalse(handle.isActive)
        handle.cancel()
    }

    @Test
    fun `시작 전에 취소하면 아무것도 부르지 않는다`() = runTest {
        val main = StandardTestDispatcher(testScheduler)
        val rec = Recorder()
        val handle = launchCallback(rec, main) { progress -> progress(1); PdfWriteResult.Written(1) }
        handle.cancel()
        advanceUntilIdle()
        assertTrue(rec.events.isEmpty())
    }

    @Test
    fun `onProgress 기본 구현은 아무것도 하지 않는다`() {
        val cb = object : PdfWriteCallback {
            override fun onResult(result: PdfWriteResult) = Unit
        }
        cb.onProgress(1)
    }
}
