package net.plumt.pdf

/**
 * PDF 만들기 설정. 모든 값에 기본이 있다 — A4·좁은 여백·방향 자동·보통 해상도.
 *
 * @property pageSize 페이지 크기
 * @property margin 페이지 가장자리 여백
 * @property orientation 고정 크기 페이지의 방향. [PdfPageSize.FitImage] 에서는 쓰지 않는다
 * @property quality 이미지를 페이지에 넣는 해상도
 */
public class PdfSettings(
    public val pageSize: PdfPageSize = PdfPageSize.A4,
    public val margin: PdfMargin = PdfMargin.Narrow,
    public val orientation: PdfOrientation = PdfOrientation.Auto,
    public val quality: PdfQuality = PdfQuality.Medium,
) {
    override fun equals(other: Any?): Boolean = other is PdfSettings && pageSize == other.pageSize &&
        margin == other.margin && orientation == other.orientation && quality == other.quality

    override fun hashCode(): Int = listOf(pageSize, margin, orientation, quality).hashCode()

    override fun toString(): String =
        "PdfSettings(pageSize=$pageSize, margin=$margin, orientation=$orientation, quality=$quality)"
}

/**
 * 페이지 크기. 고정 크기는 세로 기준 너비·높이(pt, 1pt = 1/72인치)를 갖는다.
 *
 * 값이 늘 수 있는 열린 집합이다 — `when` 에는 `else` 를 둔다. 모든 값은 [entries] 에 있다.
 */
public class PdfPageSize private constructor(
    /** 상수 이름. 저장·표시에 쓴다. */
    public val name: String,
    internal val widthPt: Int,
    internal val heightPt: Int,
) {
    override fun equals(other: Any?): Boolean = other is PdfPageSize && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = name

    public companion object {
        /** ISO A4 (210x297mm, 595x842pt). */
        @JvmField
        public val A4: PdfPageSize = PdfPageSize("A4", 595, 842)

        /** US Letter (8.5x11인치, 612x792pt). */
        @JvmField
        public val Letter: PdfPageSize = PdfPageSize("Letter", 612, 792)

        /** 이미지 원본 비율. 긴 변이 842pt(A4 긴 변)인 페이지를 이미지마다 만든다. */
        @JvmField
        public val FitImage: PdfPageSize = PdfPageSize("FitImage", 0, 0)

        /** 정의된 모든 값(선언 순서). */
        @JvmField
        public val entries: List<PdfPageSize> = java.util.Collections.unmodifiableList(listOf(A4, Letter, FitImage))
    }
}

/**
 * 페이지 가장자리 여백. 여백이 페이지보다 크면 여백을 무시하고 페이지 전체를 쓴다.
 *
 * 값이 늘 수 있는 열린 집합이다 — `when` 에는 `else` 를 둔다. 모든 값은 [entries] 에 있다.
 */
public class PdfMargin private constructor(
    /** 상수 이름. 저장·표시에 쓴다. */
    public val name: String,
    internal val pt: Int,
) {
    override fun equals(other: Any?): Boolean = other is PdfMargin && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = name

    public companion object {
        /** 여백 없음(0pt). */
        @JvmField
        public val None: PdfMargin = PdfMargin("None", 0)

        /** 좁은 여백(18pt). */
        @JvmField
        public val Narrow: PdfMargin = PdfMargin("Narrow", 18)

        /** 보통 여백(36pt). */
        @JvmField
        public val Normal: PdfMargin = PdfMargin("Normal", 36)

        /** 정의된 모든 값(선언 순서). */
        @JvmField
        public val entries: List<PdfMargin> = java.util.Collections.unmodifiableList(listOf(None, Narrow, Normal))
    }
}

/**
 * 고정 크기 페이지의 방향. [PdfPageSize.FitImage] 에서는 쓰지 않는다.
 *
 * 값이 늘 수 있는 열린 집합이다 — `when` 에는 `else` 를 둔다. 모든 값은 [entries] 에 있다.
 */
public class PdfOrientation private constructor(
    /** 상수 이름. 저장·표시에 쓴다. */
    public val name: String,
) {
    override fun equals(other: Any?): Boolean = other is PdfOrientation && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = name

    public companion object {
        /** 가로로 긴 이미지는 가로 페이지, 나머지는 세로 페이지. */
        @JvmField
        public val Auto: PdfOrientation = PdfOrientation("Auto")

        /** 늘 세로 페이지. */
        @JvmField
        public val Portrait: PdfOrientation = PdfOrientation("Portrait")

        /** 늘 가로 페이지. */
        @JvmField
        public val Landscape: PdfOrientation = PdfOrientation("Landscape")

        /** 정의된 모든 값(선언 순서). */
        @JvmField
        public val entries: List<PdfOrientation> = java.util.Collections.unmodifiableList(listOf(Auto, Portrait, Landscape))
    }
}

/**
 * 이미지를 페이지에 넣는 해상도. 높을수록 선명하고 파일이 크다. 원본보다 크게 늘리지는 않는다.
 *
 * 값이 늘 수 있는 열린 집합이다 — `when` 에는 `else` 를 둔다. 모든 값은 [entries] 에 있다.
 */
public class PdfQuality private constructor(
    /** 상수 이름. 저장·표시에 쓴다. */
    public val name: String,
    internal val dpi: Int,
) {
    override fun equals(other: Any?): Boolean = other is PdfQuality && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = name

    public companion object {
        /** 100dpi. */
        @JvmField
        public val Low: PdfQuality = PdfQuality("Low", 100)

        /** 150dpi. */
        @JvmField
        public val Medium: PdfQuality = PdfQuality("Medium", 150)

        /** 200dpi. */
        @JvmField
        public val High: PdfQuality = PdfQuality("High", 200)

        /** 정의된 모든 값(선언 순서). */
        @JvmField
        public val entries: List<PdfQuality> = java.util.Collections.unmodifiableList(listOf(Low, Medium, High))
    }
}
