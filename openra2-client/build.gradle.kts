plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 桌面客户端：无窗口软件入口、输入到指令的映射、侧边栏界面与音频引擎。"

val lwjglNatives = lwjglNativesClassifier()

dependencies {
    implementation(project(":openra2-core"))
    implementation(project(":openra2-mod"))
    implementation(project(":openra2-simulation"))
    implementation(project(":openra2-renderer"))
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.openal)
    runtimeOnly(variantOf(libs.lwjgl) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.openal) { classifier(lwjglNatives) })
    runtimeOnly(libs.logback.classic)
}
