/**
 * 确定性游戏模拟。
 *
 * <p>本模块拥有地图、战斗、经济、寻路、系统调度、存档与锁步网络的契约，并提供最小可运行的 {@link
 * org.openra2.sim.DeterministicSimulation}：加载合成地图、在起始格占格、按 {@code MOVE}/{@code STOP}
 * 移动单位，并在每帧结束发布只读快照。逻辑路径禁止使用 {@code float}、{@code double}、{@link java.lang.Math}、{@code
 * HashMap}/{@code HashSet} 遍历以及 {@code parallelStream()}。
 */
package org.openra2.sim;
