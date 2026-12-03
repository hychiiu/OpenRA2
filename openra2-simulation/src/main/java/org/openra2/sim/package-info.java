/**
 * 确定性游戏模拟。
 *
 * <p>本模块拥有地图、战斗、经济、寻路、系统调度、存档与锁步网络的契约，并提供可运行的 {@link
 * org.openra2.sim.DeterministicSimulation}：加载合成地图、按确定性 A*
 * 寻路移动、执行攻击与弹道、维护预扣费用的生产队列，并在每帧结束发布只读快照。触发器与放置建筑仍只保留明确契约。逻辑路径禁止使用 {@code float}、{@code
 * double}、{@link java.lang.Math}、{@code HashMap}/{@code HashSet} 遍历以及 {@code parallelStream()}。
 */
package org.openra2.sim;
