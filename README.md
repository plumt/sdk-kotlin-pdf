# sdk-kotlin-pdf

이미지 여러 장을 PDF 한 파일로 만드는 안드로이드 라이브러리. 이미지 한 장이 페이지 한 장이고, 결과는 `OutputStream` 에 쓴다.

- EXIF 방향대로 세운다(8방향)
- 페이지 크기(A4·Letter·원본 비율)·방향(자동·세로·가로)·여백·해상도를 고른다
- 페이지 한 장의 비트맵은 약 400만 화소(ARGB_8888 로 약 16MB)를 넘지 않게 줄이고, 한 번에 한 페이지만 메모리에 올린다
- 페이지마다 진행률을 알리고, 코루틴 취소를 존중하고, 문서를 반드시 해제한다
- 실패는 던지지 않고 결과 타입으로 돌려준다
- 시험용 `FakePdfWriter` 를 함께 준다

1.0.0 전까지는 마이너 버전에서도 공개 API 가 바뀔 수 있다. 바뀐 내용은 [CHANGELOG](CHANGELOG.md) 의 "깨짐"에 적는다.

## 설치

| 아티팩트 | 하는 일 | 버전 |
|---|---|---|
| `net.plumt.pdf:pdf` | 이미지 → PDF 쓰기 | 0.1.0 |

```kotlin
dependencies {
    implementation("net.plumt.pdf:pdf:0.1.0")
}
```

minSdk 24. 런타임 의존은 `kotlinx-coroutines-core` 하나다.

## 사용

```kotlin
val writer = PdfWriter.create(context)

val result = file.outputStream().use { output ->
    writer.write(
        images = listOf(uri1, uri2),                       // content:// 또는 file:// 이미지 Uri
        output = output,                                   // 닫지 않는다
        settings = PdfSettings(PdfPageSize.A4, PdfMargin.Narrow, PdfOrientation.Auto, PdfQuality.Medium),
        onProgress = { done -> updateProgress(done) },     // 끝낸 페이지 수(1부터)
    )
}
when (result) {
    is PdfWriteResult.Written -> share(file, result.pageCount)
    is PdfWriteResult.Failed -> {
        file.delete()                                      // 실패·취소로 쓰다 만 파일은 호출자가 지운다
        showError(result.error)
    }
}
```

`write` 는 `suspend` 함수이고 기본으로 `Dispatchers.IO` 에서 돈다. 디스패처는 `PdfWriter.create(context, dispatcher)` 로 바꾼다.
PDF 는 문서를 다 만든 뒤 출력에 한꺼번에 쓴다. 그래서 이미지를 읽지 못해 실패하거나 쓰기 전에 취소되면 출력에 아무것도 쓰지 않는다.

### 설정 값

`PdfSettings` 의 기본은 A4·`Narrow`·`Auto`·`Medium` 이다. 값은 값 클래스이고 `entries` 로 모두 볼 수 있다. 값이 늘 수 있으므로 `when` 에는 `else` 를 둔다.

| 설정 | 값 |
|---|---|
| `PdfPageSize` | `A4`(595x842pt), `Letter`(612x792pt), `FitImage`(이미지 비율, 긴 변 842pt) |
| `PdfMargin` | `None`(0pt), `Narrow`(18pt), `Normal`(36pt) |
| `PdfOrientation` | `Auto`(가로로 긴 이미지만 가로 페이지), `Portrait`, `Landscape` — `FitImage` 에서는 쓰지 않는다 |
| `PdfQuality` | `Low`(100dpi), `Medium`(150dpi), `High`(200dpi) — 원본보다 키우지 않는다 |

여백이 페이지보다 크면 여백을 무시하고 페이지 전체를 쓴다.

### 결과

| 타입 | 뜻 |
|---|---|
| `PdfWriteResult.Written` | 다 썼다. `pageCount` |
| `PdfWriteResult.Failed` | 실패. `error` 는 `PdfWriteError` — 이유와 처리는 [ERRORS](ERRORS.md) |

### 앱 단위 테스트

`FakePdfWriter` 는 이미지를 읽지 않고 정해진 바이트를 출력에 쓰며, 이미지마다 진행률을 부른다. `failure` 에 `PdfWriteError` 를 넣으면 그 실패를 돌려준다.

## API 레벨별 동작

| API | 동작 |
|---|---|
| 24 이상 | 전부 같다. EXIF 방향은 `android.media.ExifInterface` 의 스트림 생성자로 읽는다(API 24 부터) |
| 23 이하 | 지원하지 않는다(minSdk 24) |

## 알려진 한계

- 이미지 → PDF 쓰기 하나만 한다. PDF 읽기·미리보기·합치기·암호는 하지 않는다
- 이미지는 래스터로 넣는다. 글자를 검색·복사할 수 있는 텍스트 층은 만들지 않는다
- 페이지 수는 자르지 않는다. 한 번에 넣을 장수 상한은 호출자가 정한다
- 메모리가 모자라면 `ImageTooLarge` 로 알리고 멈춘다. 건너뛰지 않는다
- PDF 바이트는 플랫폼 `android.graphics.pdf.PdfDocument` 가 만든다. 단위 테스트(Robolectric)는 이 문서를 가짜로 바꿔 돌리므로 실제 PDF 바이트는 실기기에서 확인한다

## 라이선스

Apache License 2.0
