plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// 纯 Kotlin / JVM：不依赖 Android，不依赖 Kanesumi。业务判定与状态机都在这里，
// 单测直接读 ../../spec/fixtures（相对 android/core，即仓根 spec/），不复制夹具。
kotlin {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
    api(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}

tasks.test {
    // 夹具路径按模块目录解析（Gradle 默认工作目录即模块目录）。
    val specDir = rootProject.file("../spec")
    systemProperty("pezmax.specDir", specDir.absolutePath)
    // systemProperty 只把路径字符串算进输入，夹具内容改了 Gradle 仍判 UP-TO-DATE、不重跑，
    // 与「先改 spec 再改实现」的流程正相反；把夹具目录显式登记为输入。
    inputs.dir(specDir.resolve("fixtures"))
        .withPropertyName("specFixtures")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
