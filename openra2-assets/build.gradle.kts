plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 资源：MIX/SHP/PAL/TMP/CSF 解析与写出，以及 VXL/AUD 的 CPU 侧契约。"

dependencies {
    api(project(":openra2-core"))
}
