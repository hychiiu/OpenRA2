package org.openra2.renderer.scene;

/**
 * 精灵循环动画时序规格，由主渲染循环根据单调经过秒数 {@code elapsedSeconds} 在帧率下步进真实 SHP 帧号。
 *
 * <p>当 {@code elapsedSeconds <= 0.0} 时精确返回与旧静态帧逻辑一致的 {@code loopStart + initialOffset %
 * loopLength}，确保 0 时刻静态快照不发生视觉回归。
 *
 * @param loopStart 循环区在 SHP 中的起始帧下标，必须非负
 * @param loopLength 循环段总帧数，必须为正
 * @param initialOffset 0 时刻对应的循环段内初始偏移帧，必须非负
 * @param framesPerSecond 动画播放速率（帧/秒），必须为非负有限值；0 表示冻结在初始偏移帧
 * @param pingPong 是否在循环段两端折返；{@code false} 时单向回绕
 */
public record SpriteAnimation(
        int loopStart, int loopLength, int initialOffset, float framesPerSecond, boolean pingPong) {

    /**
     * 校验动画时序参数有效。
     *
     * @throws IllegalArgumentException 若起始帧为负、循环长度非正、初始偏移为负或帧率非法
     */
    public SpriteAnimation {
        if (loopStart < 0) {
            throw new IllegalArgumentException("动画起始帧不能为负: " + loopStart);
        }
        if (loopLength <= 0) {
            throw new IllegalArgumentException("动画循环长度必须为正: " + loopLength);
        }
        if (initialOffset < 0) {
            throw new IllegalArgumentException("动画初始偏移不能为负: " + initialOffset);
        }
        if (!Float.isFinite(framesPerSecond) || framesPerSecond < 0.0f) {
            throw new IllegalArgumentException("动画帧率必须为非负有限值: " + framesPerSecond);
        }
    }

    /**
     * 构造单向循环的动画规格。
     *
     * @param loopStart 循环区起始帧，必须非负
     * @param loopLength 循环段帧数，必须为正
     * @param initialOffset 0 时刻的段内偏移，必须非负
     * @param framesPerSecond 播放帧率，必须为非负有限值
     */
    public SpriteAnimation(
            int loopStart, int loopLength, int initialOffset, float framesPerSecond) {
        this(loopStart, loopLength, initialOffset, framesPerSecond, false);
    }

    /**
     * 根据自场景启动以来经过的秒数计算当前动画帧下标。
     *
     * @param elapsedSeconds 经过时间（秒）；不大于 0 时返回初始帧
     * @return SHP 目标帧下标，恒为非负
     */
    public int frameAt(double elapsedSeconds) {
        if (loopLength <= 1 || framesPerSecond <= 0.0f || elapsedSeconds <= 0.0) {
            return loopStart + Math.floorMod(initialOffset, loopLength);
        }
        long steps = (long) Math.floor(elapsedSeconds * framesPerSecond);
        if (!pingPong) {
            int offset = Math.floorMod((long) initialOffset + steps, loopLength);
            return loopStart + offset;
        }
        int span = Math.max(1, loopLength * 2 - 2);
        int pos = Math.floorMod((long) initialOffset + steps, span);
        int offset = pos < loopLength ? pos : span - pos;
        return loopStart + offset;
    }

    /**
     * 根据经过秒数计算帧下标并安全钳位到 {@code [0, spriteFrameCount - 1]}。
     *
     * @param elapsedSeconds 经过时间（秒）
     * @param spriteFrameCount 目标精灵实际拥有的总帧数
     * @return 落在合法帧范围内的帧下标
     */
    public int frameAt(double elapsedSeconds, int spriteFrameCount) {
        if (spriteFrameCount <= 0) {
            return 0;
        }
        int candidate = frameAt(elapsedSeconds);
        if (candidate < 0) {
            return 0;
        }
        if (candidate >= spriteFrameCount) {
            return spriteFrameCount - 1;
        }
        return candidate;
    }
}
