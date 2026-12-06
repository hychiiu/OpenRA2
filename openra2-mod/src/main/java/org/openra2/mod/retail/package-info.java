/**
 * 与具体内容包解耦的原版零售内容服务提供者接口（SPI）与只读数据契约。
 *
 * <p>本包由 {@code openra2-mod} 定义，只依赖 {@code openra2-core}；{@code mods/yr} 通过 {@link
 * java.util.ServiceLoader} 实现原版 INI 与剧场图块表解析，使 {@code openra2-client} 可以在不直接依赖 {@code mods/yr} 与
 * {@code openra2-tools} 的前提下在运行时原生加载官方地图与规则。
 */
package org.openra2.mod.retail;
