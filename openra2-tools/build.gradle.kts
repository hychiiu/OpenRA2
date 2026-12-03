plugins {
    id("openra2.java-conventions")
    application
}

description = "OpenRA2 工具：资源查看、回放与命令行检查器。"

application {
    mainClass.set("org.openra2.tools.inspect.InspectApplication")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

dependencies {
    implementation(project(":openra2-assets"))
    implementation(project(":openra2-renderer"))
}
