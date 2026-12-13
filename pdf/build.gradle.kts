import com.vanniktech.maven.publish.AndroidSingleVariantLibrary

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.kover)
}

android {
    namespace = "net.plumt.pdf"
    compileSdk = 36

    defaultConfig {
        // android.media.ExifInterface 의 InputStream 생성자가 API 24 부터다 — EXIF 방향을 읽으려면 하한을 24 로 둔다
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // 코루틴 디버그 스택 복구가 예외를 복사해 cause 가 달라지는 것을 막는다
            it.systemProperty("kotlinx.coroutines.stacktrace.recovery", "false")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        // 공개 인터페이스의 기본 구현을 Java 기본 메서드로만 낸다(DefaultImpls 없음) — 인터페이스에 함수를 더해도 구현체가 깨지지 않는다
        jvmDefault.set(org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode.NO_COMPATIBILITY)
    }
    // 가시성을 적지 않은 선언은 컴파일 오류 — 공개 API 는 의도한 것만 연다
    explicitApi()
}

dependencies {
    // suspend 공개 API 와 디스패처 지정
    api(libs.kotlinx.coroutines.core)
    // 콜백 형태가 결과를 메인 스레드로 넘긴다(Dispatchers.Main)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}

mavenPublishing {
    configure(AndroidSingleVariantLibrary(variant = "release", sourcesJar = true, publishJavadocJar = true))
    coordinates(artifactId = "pdf", version = property("VERSION_NAME").toString())
    publishToMavenCentral()
    signAllPublications()
    pom {
        name.set("pdf")
        description.set("이미지 여러 장을 PDF 한 파일로 만드는 안드로이드 라이브러리 — EXIF 방향·페이지 크기·여백·해상도·메모리 상한·진행률·취소")
        inceptionYear.set("2026")
    }
}

kover {
    reports {
        filters {
            excludes {
                // android.graphics.pdf.PdfDocument 의 네이티브(Skia PDF) 백엔드 — Robolectric 에 구현이 없다. 실기기에서 검증한다
                classes("net.plumt.pdf.internal.AndroidPageDocument*")
            }
        }
        verify {
            rule {
                // 라인 커버리지 90% 미만이면 check(build) 가 실패한다
                minBound(90)
            }
        }
    }
}

// DocsConsistencyTest·ApiRulesTest 가 읽는 문서·버전·공개 API 덤프를 test 입력으로 선언한다 — 바뀌면 캐시된 결과를 쓰지 않는다
tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.file("README.md"),
        rootProject.file("CHANGELOG.md"),
        rootProject.file("ERRORS.md"),
        rootProject.file("pdf/gradle.properties"),
        rootProject.file("pdf/build.gradle.kts"),
        rootProject.file("pdf/api/pdf.api"),
    ).withPropertyName("docsConsistencyInputs").withPathSensitivity(PathSensitivity.RELATIVE)
}

tasks.named("check") {
    dependsOn("koverVerify")
}
