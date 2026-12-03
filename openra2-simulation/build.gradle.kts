plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 模拟：地图、战斗、经济、寻路、固定逻辑帧调度、存档与锁步契约。"

dependencies {
    api(project(":openra2-core"))
    api(project(":openra2-assets"))
}
