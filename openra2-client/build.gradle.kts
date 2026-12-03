plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 桌面客户端：窗口与主循环、输入到指令的映射、界面与音频契约。"

dependencies {
    implementation(project(":openra2-core"))
    implementation(project(":openra2-mod"))
    implementation(project(":openra2-simulation"))
    implementation(project(":openra2-renderer"))
    runtimeOnly(libs.logback.classic)
}

// GLFW、OpenAL 等 LWJGL 构件版本见 gradle/libs.versions.toml。实现 app/audio 时再以 implementation 引入，并附加 natives。
