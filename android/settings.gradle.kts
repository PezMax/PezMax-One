pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PezMaxOne"
include(":app")
include(":core")

// Kanesumi-sec-a 通过组合构建接入（与 Ncrust 同一手法）：本仓 Gradle 根在 android/，
// 所以相对路径比 Ncrust 多一层。显式 dependencySubstitution 让 Kanesumi 不需要
// maven-publish 或 group/version 配置。Kanesumi 上 Maven Central 后整块删除，
// app/build.gradle.kts 里的坐标一字不改就能切（android/AGENTS.md「引用 Kanesumi」）。
// 锁定 Kanesumi 提交：组合构建读兄弟目录的源码，版本号永远是 0.1.0-SNAPSHOT，等于没有版本。
// Kanesumi b177990 改了按钮 / 列表默认值，PezMax 静默变样且无人察觉；所以构建时把兄弟仓的 HEAD
// 与 gradle.properties 的 kanesumi.commit 比对，不一致就停。改 Kanesumi 本身时加
// -Pkanesumi.allowUnpinned=true 降为警告；升级 = 改 kanesumi.commit 并单独提交（android/AGENTS.md）。
val kanesumiDir = file("../../Kanesumi-sec-a")
val kanesumiPinned = providers.gradleProperty("kanesumi.commit").get().trim()
val kanesumiAllowUnpinned = providers.gradleProperty("kanesumi.allowUnpinned").orNull == "true"
if (!kanesumiDir.resolve("settings.gradle.kts").isFile) {
    throw GradleException(
        "找不到 Kanesumi-sec-a：应与 PezMax-One 同级（${kanesumiDir.absolutePath}）。\n" +
            "git clone https://github.com/GuitaristRin/Kanesumi-sec-a.git，再 git checkout $kanesumiPinned",
    )
}
val kanesumiHead = providers.exec {
    commandLine("git", "-C", kanesumiDir.absolutePath, "rev-parse", "HEAD")
}.standardOutput.asText.get().trim()
if (!kanesumiHead.startsWith(kanesumiPinned)) {
    val message = "Kanesumi-sec-a 的 HEAD 是 ${kanesumiHead.take(7)}，PezMax 锁定的是 $kanesumiPinned。\n" +
        "在 ${kanesumiDir.absolutePath} 里 git fetch && git checkout $kanesumiPinned；" +
        "正在改 Kanesumi 本身时加 -Pkanesumi.allowUnpinned=true。"
    if (kanesumiAllowUnpinned) logger.warn("警告：$message") else throw GradleException(message)
}

includeBuild("../../Kanesumi-sec-a") {
    dependencySubstitution {
        substitute(module("io.github.takahashirinta:kanesumi-core"))
            .using(project(":kanesumi-core"))
        substitute(module("io.github.takahashirinta:kanesumi-anim"))
            .using(project(":kanesumi-anim"))
        substitute(module("io.github.takahashirinta:kanesumi-controls"))
            .using(project(":kanesumi-controls"))
        substitute(module("io.github.takahashirinta:kanesumi-structure"))
            .using(project(":kanesumi-structure"))
    }
}
