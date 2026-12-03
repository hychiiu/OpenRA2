package org.openra2.tools.replay;

/**
 * 回放记录中某一逻辑帧结束时应当出现的校验和。
 *
 * @param tick 逻辑帧号，必须非负
 * @param checksum 期望校验和
 */
public record ReplayChecksum(long tick, long checksum) {

    /**
     * 校验标记。
     *
     * @throws IllegalArgumentException 若帧号为负
     */
    public ReplayChecksum {
        if (tick < 0) {
            throw new IllegalArgumentException("校验和帧号必须非负: " + tick);
        }
    }
}
