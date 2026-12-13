package net.plumt.pdf.internal

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import net.plumt.pdf.PdfWriteCallback
import net.plumt.pdf.PdfWriteHandle
import net.plumt.pdf.PdfWriteResult

/**
 * [block] 을 [main] 의 새 범위에서 돌리고 결과를 [callback] 으로 한 번 준다. 취소됐으면 부르지 않는다.
 * 진행률도 [main] 으로 넘겨 부른다. 블로킹 작업은 [block] 안(작성기의 디스패처)에서 돈다.
 */
internal fun launchCallback(
    callback: PdfWriteCallback,
    main: CoroutineDispatcher = Dispatchers.Main,
    block: suspend (progress: (Int) -> Unit) -> PdfWriteResult,
): PdfWriteHandle {
    val scope = CoroutineScope(SupervisorJob() + main)
    val job = scope.launch {
        // 진행률은 이 작업의 자식으로 메인에 올려, 취소되면 함께 사라진다
        val result = block { done -> launch { callback.onProgress(done) } }
        // 올려 둔 진행률이 결과보다 먼저 불리도록 한 번 양보한다
        yield()
        ensureActive()
        callback.onResult(result)
    }
    return JobHandle(job)
}

internal class JobHandle(private val job: Job) : PdfWriteHandle {
    override val isActive: Boolean get() = job.isActive

    override fun cancel() {
        job.cancel()
    }

    override fun toString(): String = "PdfWriteHandle(active=${job.isActive})"
}
