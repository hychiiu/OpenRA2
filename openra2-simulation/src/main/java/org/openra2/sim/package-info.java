/**
 * 确定性游戏模拟。
 *
 * <p>本模块拥有地图、战斗、经济、寻路、系统调度、存档与锁步网络的契约，并在实现阶段提供唯一允许推进世界的代码。逻辑路径禁止使用 {@code float}、{@code
 * double}、{@link java.lang.Math}、{@code HashMap}/{@code HashSet} 遍历以及 {@code parallelStream()}。
 */
package org.openra2.sim;
