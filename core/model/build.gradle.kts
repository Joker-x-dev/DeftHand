plugins {
    // 纯数据模型：序列化协议、公共实体与请求体
    alias(libs.plugins.defthand.android.library)
    alias(libs.plugins.defthand.kotlin.serialization)
}

android {
    namespace = "com.joker.defthand.core.model"
    // 模型内的枚举文案带 model_ 前缀
    resourcePrefix = "model_"
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    // 模型使用 @Keep 与 @StringRes 注解
    implementation(libs.androidx.annotation)
    // 枚举文案来自公共资源模块
    implementation(projects.core.resource)
}
