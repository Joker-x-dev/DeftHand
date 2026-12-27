# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# xxp权限混淆规则 地址: https://github.com/getActivity/XXPermissions/blob/master/library/proguard-permissions.pro
-keepclassmembers interface com.hjq.permissions.start.IStartActivityDelegate {
    <methods>;
}
-keepclassmembers interface com.hjq.permissions.fragment.IFragmentMethodNative {
    <methods>;
}
-keepclassmembers class androidx.fragment.app.Fragment {
    androidx.fragment.app.FragmentActivity getActivity();
}
# ==================== priv-kit 特权运行时 ====================
# priv-kit 的特权服务运行在独立进程并大量使用反射，整体保留避免混淆破坏运行时行为
-keep class priv.kit.** { *; }
-dontwarn priv.kit.**

# 上述实现引用的 Android 隐藏/框架类只存在于系统运行时，编译期不存在对应 class，
# 运行时由系统提供；这里只抑制 R8 的缺失告警。
-dontwarn android.app.ActivityThread
-dontwarn android.app.ContentProviderHolder
-dontwarn android.app.ContextImpl
-dontwarn android.app.LoadedApk
-dontwarn android.content.IContentProvider
-dontwarn android.content.res.CompatibilityInfo
-dontwarn android.os.SELinux
-dontwarn android.os.ServiceManager
-dontwarn android.permission.IPermissionManager
-dontwarn android.permission.IPermissionManager$Stub

# ==================== 依赖库混淆与缺失类 ====================
# OkHttp 5.x 在 R8 精简时会引用编译期不存在的 okhttp3.internal.Version，运行时可缺省
-dontwarn okhttp3.internal.Version

# ==================== ML Kit 文字识别 ====================
# ML Kit 通过 ComponentDiscoveryService 反射注册 ComponentRegistrar 实现，AAR 自带的
# consumer 规则只保留注解相关项，不保留这些类；开启 R8 后其无参构造会被裁剪，
# 运行时 TextRecognition.getClient 初始化失败，OCR 静默返回空元素表。
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common** { *; }
-dontwarn com.google.mlkit.**

# LiteRT-LM 原生层按名字查找 Java 成员：SamplerConfig/ThinkingConfig/RepetitionPenaltyConfig 的
# getXxx() 取值方法、LiteRtLmJni$JniMessageCallback 的 onMessage/onDone/onError 回调。
# 这些成员在 Java 侧没有调用方，R8 会将其裁剪或重命名，导致 GetMethodID 返回 null，
# 原生层在 nativeCreateConversation/nativeSendMessageAsync 中直接 abort（SIGABRT）。
# AAR 未内置 consumer 规则，需由应用侧整体保留该包。
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
# ==================== WebRTC ====================
# WebRTC 原生层在 JNI_OnLoad 中按类名加载 Java 类，R8 裁剪或混淆后会导致 JNI 加载失败。
-keep class org.webrtc.** { *; }
-keep class org.jni_zero.** { *; }
# JniZeroJni 为 JniZero 生成类且未随 WebRTC 打包，仅需消除缺失类告警。
-dontwarn org.jni_zero.JniZeroJni

# ==================== Mochi 主题 ====================
# NavigationMotionTheme 提供宿主配色，未调用 Mochi 0.7.0 默认调色器。
# COUI 使用 MaterialKolor 6.1.0，仅忽略旧调色器引用的两个 4.x 类型。
-dontwarn com.materialkolor.scheme.DynamicScheme
-dontwarn com.materialkolor.scheme.DynamicScheme$Platform
