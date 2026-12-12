plugins {
    // Android 库约定插件：统一 SDK 与 JVM 版本
    alias(libs.plugins.defthand.android.library)
}

android {
    // stub 类位于 android.* 与 com.android.internal.* 包下，namespace 只做模块标识
    namespace = "com.joker.defthand.hiddenapi"
}

dependencies {
    // 注解仅编译期可见
    compileOnly(libs.androidx.annotation)
    compileOnly(libs.remap.annotation)
    // remap 注解处理器生成隐藏 API 映射索引
    annotationProcessor(libs.remap.processor)
}
