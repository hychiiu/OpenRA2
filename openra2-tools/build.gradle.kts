plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 工具：资源查看与回放契约。"

dependencies {
    implementation(project(":openra2-assets"))
    implementation(project(":openra2-renderer"))
}
