import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.joker.defthand.buildlogic"

// build-logic 自身以版本目录声明的 JVM 目标编译，与工程保持一致
val javaVersion: String = libs.versions.javaVersion.get()

java {
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(javaVersion)
    }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.room.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)
    implementation(libs.compose.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "defthand.android.application"
            implementationClass = "com.joker.defthand.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "defthand.android.library"
            implementationClass = "com.joker.defthand.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidLibraryCompose") {
            id = "defthand.android.library.compose"
            implementationClass = "com.joker.defthand.buildlogic.AndroidLibraryComposeConventionPlugin"
        }
        register("androidLibraryRoom") {
            id = "defthand.android.library.room"
            implementationClass = "com.joker.defthand.buildlogic.AndroidLibraryRoomConventionPlugin"
        }
        register("hilt") {
            id = "defthand.hilt"
            implementationClass = "com.joker.defthand.buildlogic.HiltConventionPlugin"
        }
        register("kotlinSerialization") {
            id = "defthand.kotlin.serialization"
            implementationClass = "com.joker.defthand.buildlogic.KotlinSerializationConventionPlugin"
        }
        register("featureApi") {
            id = "defthand.feature.api"
            implementationClass = "com.joker.defthand.buildlogic.FeatureApiConventionPlugin"
        }
        register("stackCore") {
            id = "defthand.stack.core"
            implementationClass = "com.joker.defthand.buildlogic.StackCoreConventionPlugin"
        }
        register("stackFeature") {
            id = "defthand.stack.feature"
            implementationClass = "com.joker.defthand.buildlogic.StackFeatureConventionPlugin"
        }
        register("featureImpl") {
            id = "defthand.feature.impl"
            implementationClass = "com.joker.defthand.buildlogic.FeatureImplConventionPlugin"
        }
    }
}
