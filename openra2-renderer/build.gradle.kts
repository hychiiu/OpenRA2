plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 渲染：绘制计划、精灵批、软件离屏渲染，以及仅允许出现在 vulkan 包中的 Vulkan/LWJGL 实现。"

val lwjglNatives = lwjglNativesClassifier()

dependencies {
    api(project(":openra2-core"))
    api(project(":openra2-assets"))
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.vulkan)
    implementation(libs.lwjgl.shaderc)
    implementation(libs.lwjgl.vma)
    implementation(libs.lwjgl.glfw)
    runtimeOnly(variantOf(libs.lwjgl) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.shaderc) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.vma) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.glfw) { classifier(lwjglNatives) })
    if (lwjglNatives.startsWith("natives-macos")) {
        runtimeOnly(variantOf(libs.lwjgl.vulkan) { classifier(lwjglNatives) })
    }
}
