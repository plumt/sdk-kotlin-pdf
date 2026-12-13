# Changelog

형식은 [Keep a Changelog](https://keepachangelog.com/ko/1.1.0/), 버전은 [SemVer](https://semver.org/lang/ko/) 이다.

### [Unreleased]

### [0.1.0] - 미발행

#### 추가
- `PdfWriter` — 이미지 여러 장을 PDF 한 파일로 `OutputStream` 에 쓴다. `PdfWriter.create(context)` 로 만든다
- EXIF 방향 8가지 처리, 페이지 크기(`PdfPageSize` A4·Letter·FitImage)·방향(`PdfOrientation`)·여백(`PdfMargin`)·해상도(`PdfQuality`)
- 페이지 한 장의 비트맵을 약 400만 화소로 제한하고 한 번에 한 페이지만 메모리에 올린다
- 페이지마다 부르는 진행률 콜백(`onProgress`), 코루틴 취소, 문서 해제
- 실패는 던지지 않고 `PdfWriteResult.Failed(PdfWriteError)` 로 돌려준다
- 시험용 `FakePdfWriter`
