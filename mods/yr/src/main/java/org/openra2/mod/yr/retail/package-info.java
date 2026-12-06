/**
 * {@code mods/yr} 对 {@link org.openra2.mod.retail} 零售内容 SPI 的实现。
 *
 * <p>把原版 INI（{@code rules(md).ini}、{@code art(md).ini}、剧场图块表 INI）与 {@code .map}/{@code .yro}
 * 地图正文转换为发动机无关的只读规则束与地图规格，严禁暴露 {@code IniDocument} 给运行时上层模块。
 */
package org.openra2.mod.yr.retail;
