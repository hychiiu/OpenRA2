plugins {
    id("openra2.java-conventions")
    application
}

description = "OpenRA2 桌面客户端：GLFW/Vulkan 实时窗口、摄像机与输入映射、侧边栏界面与 OpenAL 音频引擎。"

application {
    mainClass.set("org.openra2.client.app.DesktopClientMain")
}

val lwjglNatives = lwjglNativesClassifier()
val isMacOs =
    System.getProperty("os.name").lowercase().let {
        it.contains("mac") || it.contains("darwin")
    }

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    if (isMacOs) {
        jvmArgs("-XstartOnFirstThread")
    }
}

dependencies {
    implementation(project(":openra2-core"))
    implementation(project(":openra2-assets"))
    implementation(project(":openra2-mod"))
    implementation(project(":openra2-simulation"))
    implementation(project(":openra2-renderer"))
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.glfw)
    implementation(libs.lwjgl.openal)
    runtimeOnly(variantOf(libs.lwjgl) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.glfw) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.openal) { classifier(lwjglNatives) })
    runtimeOnly(project(":mods:yr"))
    runtimeOnly(libs.logback.classic)
}
