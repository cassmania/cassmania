// 앱의 지표 계산 코드(안드로이드 없이 도는 순수 Kotlin)를 그대로 가져와
// TA-Lib 기준값과 비교하고 계산 속도를 재는 작은 JVM 프로그램.
plugins {
    kotlin("jvm") version "2.4.21"
    application
}
repositories { mavenCentral() }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
// -PappSrc=<경로> 로 비교할 앱 소스(예: 고치기 전 판)를 바꿀 수 있다. -Pflavor=old 면 예전 적중률 출력 코드를 쓴다.
val appSrc = (findProperty("appSrc") as String?) ?: "../../app/src/main/java"
val flavor = (findProperty("flavor") as String?) ?: "new"
sourceSets {
    main {
        kotlin {
            srcDir(appSrc)
            srcDir("src/main/kotlin")
            srcDir("src/$flavor/kotlin")
            include(
                "com/example/util/TechnicalIndicators.kt",
                "com/example/util/IndicatorBacktest.kt",
                "com/example/data/model/MarketModels.kt",
                "com/example/data/model/CandleTime.kt",
                "IndicatorCheck.kt",
                "Bt.kt",
                "Extra.kt",
                "Sim.kt",
                "Tune.kt",
                "TuneStub.kt"
            )
        }
    }
}
application {
    mainClass.set("IndicatorCheckKt")
    applicationDefaultJvmArgs = listOf("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8")
}
