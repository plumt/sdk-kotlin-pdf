# 실패와 예외

`PdfWriter.write` 는 예상되는 실패를 던지지 않고 `PdfWriteResult.Failed` 로 돌려준다. 결과를 확인하지 않으면 실패가 성공처럼 보이므로 항상 `when` 으로 받는다.

```kotlin
when (val result = writer.write(images, output)) {
    is PdfWriteResult.Written -> showDone(result.pageCount)
    is PdfWriteResult.Failed -> showError(result.error)
}
```

## PdfWriteError

| 이유 | 뜻 | 출력 스트림 | 해야 할 일 |
|---|---|---|---|
| `NoImages` | 넘긴 이미지가 없다 | 쓰지 않음 | 이미지를 고르게 한다 |
| `TooManyImages` | 이미지가 `PdfWriter.MAX_IMAGES`(100)장을 넘는다 | 쓰지 않음 | 나눠서 여러 PDF 로 만든다 |
| `UnreadableImage` | `index`(0부터) 번째 이미지를 읽지 못했다 — 지워졌거나 읽기 권한이 끝났거나 이미지가 아니다 | 쓰지 않음 | 몇 번째인지 알리고 빼거나 다시 고르게 한다. 건너뛰지 않고 전체를 멈춘다 |
| `ImageTooLarge` | `index` 번째 이미지를 디코딩하거나 그리다 메모리가 모자랐다 | 쓰지 않음 | 해상도(`PdfQuality`)를 낮추거나 그 이미지를 뺀다 |
| `OutputFailed` | 출력 스트림에 쓰지 못했다(저장 공간 부족 등) | 쓰다 만 바이트가 있을 수 있음 | 파일이면 지우고 공간을 확보한 뒤 다시 한다 |

## 던지는 것

이 SDK 가 일부러 던지는 예외는 코루틴 취소뿐이다(설정 값은 값 클래스라 틀린 값을 만들 수 없다). 그 밖에 호출자 코드(`onProgress`·콜백)가 던진 예외와, 이미지 제공자가 binder 로 넘긴 예상 밖 예외(`IllegalStateException` 등)·`IOException` 이 아닌 출력 스트림의 `RuntimeException` 은 잡지 않고 그대로 전파한다.

| 타입 | 언제 |
|---|---|
| `CancellationException` | 부른 코루틴이 취소됐다. 그대로 전파한다. 쓰는 중에 취소되면 출력에 쓰다 만 바이트가 남을 수 있다 |

콜백 형태에서는 이 예외가 호출한 코루틴이 아니라 SDK 가 만든 메인 범위에서 나므로, 잡지 않으면 앱이 종료된다. 콜백(`onProgress`·`onResult`) 안에서 던지지 않는다.
