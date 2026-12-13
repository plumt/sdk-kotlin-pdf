package net.plumt.pdf

/** 콜백 형태 [PdfWriter.write] 의 결과·진행률 받기. 모두 메인 스레드에서 불린다. */
public interface PdfWriteCallback {
    /** 페이지를 하나 끝낼 때마다 끝낸 페이지 수(1부터)를 받는다. 기본은 아무것도 하지 않는다. */
    public fun onProgress(done: Int) {}

    /** 결과를 한 번 받는다. 취소됐으면 불리지 않는다. */
    public fun onResult(result: PdfWriteResult)
}

/** 콜백 형태 호출의 취소 핸들. 취소하면 이후 콜백을 부르지 않는다. */
public interface PdfWriteHandle {
    /** 아직 결과를 주지 않았고 취소되지도 않았으면 true. */
    public val isActive: Boolean

    /** 진행 중인 만들기를 취소한다. 이미 끝났으면 아무것도 하지 않는다. */
    public fun cancel()
}
