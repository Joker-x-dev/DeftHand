plugins {
    // 网络层：Retrofit、拦截器、通用数据源与请求结果处理
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.hilt)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.network"
    resourcePrefix = "network_"

    // 服务端地址与日志开关由网络层自身声明，避免反向依赖应用模块
    buildTypes {
        debug {
            buildConfigField("String", "BASE_URL", "\"https://handapi.jokerxdev.com/app/\"")
            // 调试包输出完整请求日志
            buildConfigField("Boolean", "HTTP_LOG", "false")
        }
        release {
            buildConfigField("String", "BASE_URL", "\"https://handapi.jokerxdev.com/app/\"")
            buildConfigField("Boolean", "HTTP_LOG", "false")
        }
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.foundation)
    implementation(projects.core.state)
    implementation(projects.core.result)
    implementation(projects.core.resource)

    // 契约层需要声明 Retrofit 服务接口
    api(libs.retrofit)
    api(libs.okhttp)
    implementation(libs.logging.interceptor)
    implementation(libs.retrofit2.kotlinx.serialization.converter)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.timber)
    // 调试包网络抓包
    debugImplementation(libs.chucker)
    releaseImplementation(libs.chucker.no.op)
}
