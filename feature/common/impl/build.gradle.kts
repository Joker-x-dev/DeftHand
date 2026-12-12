plugins {
    // 公共域实现：关于页、法律文档、图片查看与背景特效
    alias(libs.plugins.defthand.feature.impl)
}

android {
    namespace = "com.joker.defthand.feature.common.impl"
}

dependencies {
    // 图片查看页的缩放、平移、双击放大与多图切换手势
    implementation(libs.scale.image.viewer)
    // 网络地址、文件路径与 content URI 图片的解码与缓存
    implementation(libs.coil.compose)
    // 全屏深色页面的系统栏图标外观
    implementation(libs.androidx.core.ktx)
}
