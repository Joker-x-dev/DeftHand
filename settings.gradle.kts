@file:Suppress("UnstableApiUsage")

pluginManagement {
    // 约定插件工程：8 个 defthand 插件由这里提供
    includeBuild("build-logic")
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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // 经代理访问 Maven Central 会 403，Kotlin 组件改走阿里云镜像；
        // 仅限该组，其余依赖保持原仓库，避免镜像缺 jar 影响已缓存依赖。
        maven {
            url = uri("https://maven.aliyun.com/repository/public")
            content { includeGroup("org.jetbrains.kotlin") }
        }
        google()
        mavenCentral()
        // Miuix 依赖的 Maven Central 镜像，保障当前网络环境下可解析组件。
        maven { url = uri("https://repo1.maven.org/maven2") }
        // JitPack 远程仓库：https://jitpack.io
        maven { url = uri("https://jitpack.io") }
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "DeftHand"
include(":app")
include(":core:permission")
include(":core:resource")
include(":core:accessibility")
include(":core:automation")
include(":core:base")
include(":core:data")
include(":core:datastore")
include(":core:designsystem")
include(":core:foundation")
include(":core:model")
include(":core:navigation")
include(":core:network")
include(":core:result")
include(":core:sdk")
include(":core:service")
include(":core:state")
include(":core:tts")
include(":core:ui")
// 隐藏 API 编译期 stub 模块：仅参与编译，不进入运行时产物
include(":feature:common:api")
include(":feature:common:impl")
include(":feature:launch:api")
include(":feature:launch:impl")
include(":feature:rule:api")
include(":feature:rule:impl")
include(":feature:auth:api")
include(":feature:auth:impl")
include(":feature:user:api")
include(":feature:user:impl")
include(":feature:system:api")
include(":feature:system:impl")
include(":feature:demo:api")
include(":feature:demo:impl")
include(":feature:record:api")
include(":feature:record:impl")
include(":feature:market:api")
include(":feature:market:impl")
include(":feature:ai:api")
include(":feature:ai:impl")
include(":feature:voicecontrol:api")
include(":feature:voicecontrol:impl")
include(":feature:main:api")
include(":feature:main:impl")
include(":hidden-api")
