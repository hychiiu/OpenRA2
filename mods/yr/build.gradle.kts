plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 默认内容包 YR：将原版风格 INI 转换为引擎 Rules 的契约。只依赖 openra2-mod。"

dependencies {
    api(project(":openra2-mod"))
}
