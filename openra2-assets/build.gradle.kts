plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 资源：MIX/SHP/PAL/TMP/VXL/AUD/CSF 等 CPU 侧资源契约与 AssetIndex 入口。"

dependencies {
    api(project(":openra2-core"))
}
