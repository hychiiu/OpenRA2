/**
 * 锁步联机。进程内总线落实 {@link
 * org.openra2.sim.network.LockstepSession}：同一逻辑帧交换已排序指令批次并以校验和对账，不回滚、不跳帧。显式二进制帧布局见 {@link
 * org.openra2.sim.network.LockstepWireFormat} 与 {@code docs/LOCKSTEP_FORMAT.md}。
 */
package org.openra2.sim.network;
