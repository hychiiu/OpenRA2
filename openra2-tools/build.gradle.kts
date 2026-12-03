plugins {
    id("openra2.java-conventions")
    application
}

description = "OpenRA2 工具：资源查看、回放、命令行检查器与最小模拟演示。"

application {
    mainClass.set("org.openra2.tools.inspect.InspectApplication")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

dependencies {
    implementation(project(":openra2-assets"))
    implementation(project(":openra2-simulation"))
    implementation(project(":openra2-renderer"))
    implementation(project(":openra2-client"))
    implementation(project(":mods:yr"))
}
