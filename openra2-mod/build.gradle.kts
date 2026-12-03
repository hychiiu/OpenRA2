plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 MOD 契约与加载器接口。只依赖 core。"

dependencies {
    api(project(":openra2-core"))
}
