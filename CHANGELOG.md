# Changelog

형식은 [Keep a Changelog](https://keepachangelog.com/ko/1.1.0/), 버전은 [SemVer](https://semver.org/lang/ko/) 이다.

### [Unreleased]

### [0.1.0] - 미발행

#### 추가
- `PdfWriter` — 이미지 여러 장을 PDF 한 파일로 `OutputStream` 에 쓴다. `PdfWriter.create(context)` 로 만든다
- EXIF 방향 8가지 처리, 페이지 크기(`PdfPageSize` A4·Letter·FitImage)·방향(`PdfOrientation`)·여백(`PdfMargin`)·해상도(`PdfQuality`)
- 페이지 한 장의 비트맵을 약 400만 화소로 제한하고 그린 뒤 바로 반납한다(문서가 끝난 페이지 기록을 들고 있을 수 있어 장수는 100장까지)
- 페이지마다 부르는 진행률 콜백(`onProgress`), 코루틴 취소, 문서 해제
- 실패는 던지지 않고 `PdfWriteResult.Failed(PdfWriteError)` 로 돌려준다
- 콜백 형태 `write(..., PdfWriteCallback)` 와 취소 핸들 `PdfWriteHandle`(Java 용, `create` 는 `@JvmStatic`)
- 한 번에 100장 상한(`PdfWriter.MAX_IMAGES`), 넘으면 `PdfWriteError.TooManyImages`
- 시험용 `FakePdfWriter`(장수 상한·취소 반영)
