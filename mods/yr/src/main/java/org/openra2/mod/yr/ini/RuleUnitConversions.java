package org.openra2.mod.yr.ini;

import org.openra2.core.clock.GameClock;
import org.openra2.core.math.Fixed16;

/**
 * 把 INI 规则字段换算为引擎使用的定点速率与逻辑帧数。
 *
 * <p>换算全部使用整数与 {@link Fixed16}，不引入浮点。
 */
public final class RuleUnitConversions {

    /** 传统规则中移动与武器射速所依据的基准帧率（15 帧/秒），本引擎默认 {@link GameClock#DEFAULT_TICKS_PER_SECOND} 为 30。 */
    public static final int LEGACY_TICKS_PER_SECOND = 15;

    /** 原版 RA2/YR 中每点 {@code Speed} 对应的每帧 Lepton 数（4 速步兵约 1.17 格/秒）。 */
    public static final int RA2_LEPTONS_PER_SPEED_UNIT = 5;

    /** {@code Speed} 的格/秒分母：每帧走 {@code Speed * RA2_LEPTONS_PER_SPEED_UNIT / LEPTONS_PER_CELL} 格。 */
    public static final int LEPTONS_PER_CELL = 256;

    /** 原版动画 {@code Rate} 的分母：{@code 900 / Rate} 为两次换帧之间的 15Hz 逻辑帧数。 */
    public static final int RA2_ANIM_RATE_BASIS = 900;

    /**
     * 活动动画墙钟所对齐的原版帧率：单人速度 5 / 多人速度 6 的 60 FPS。
     *
     * <p>15Hz 常速会把 {@code Rate=220} 压成 3fps，雷达扫动变成幻灯片。
     */
    public static final int ANIM_PRESENTATION_TICKS_PER_SECOND = 60;

    /** 未写 {@code BuildSpeed} 时使用的默认千分比（0.7 分钟/1000 资金）。 */
    public static final int DEFAULT_BUILD_SPEED_MILLI = 700;

    /** 禁止实例化。 */
    private RuleUnitConversions() {}

    /**
     * 把 {@code Speed} 换算为「每秒单元格」定点速度。
     *
     * @param rawSpeed 原始速度字段，必须为非负
     * @return 每秒格数，永不为 {@code null}
     * @throws IllegalArgumentException 若速度为负
     */
    public static Fixed16 cellsPerSecond(int rawSpeed) {
        if (rawSpeed < 0) {
            throw new IllegalArgumentException("速度不能为负: " + rawSpeed);
        }
        if (rawSpeed == 0) {
            return Fixed16.ZERO;
        }
        return Fixed16.fromRatio(
                rawSpeed * RA2_LEPTONS_PER_SPEED_UNIT * LEGACY_TICKS_PER_SECOND, LEPTONS_PER_CELL);
    }

    /**
     * 把艺术表 {@code Rate} 换算为每秒播放帧数。
     *
     * <p>原版以 {@code max(1, 900 / Rate)} 个逻辑帧换一帧。逻辑帧按 {@link #ANIM_PRESENTATION_TICKS_PER_SECOND} 计。
     *
     * @param rate 艺术表 {@code Rate}，必须为非负；0 表示冻结
     * @return 每秒帧数，恒为非负
     * @throws IllegalArgumentException 若 {@code rate} 为负
     */
    public static int animationFps(int rate) {
        if (rate < 0) {
            throw new IllegalArgumentException("动画 Rate 不能为负: " + rate);
        }
        if (rate == 0) {
            return 0;
        }
        int ticksBetween = Math.max(1, RA2_ANIM_RATE_BASIS / rate);
        return Math.max(1, ANIM_PRESENTATION_TICKS_PER_SECOND / ticksBetween);
    }

    /**
     * 把武器 {@code ROF} 换算为以本引擎 30Hz 计的冷却逻辑帧数。
     *
     * @param rawRof 原始射速间隔，必须为非负
     * @return 冷却逻辑帧数，恒为非负
     * @throws IllegalArgumentException 若 {@code rawRof} 为负
     */
    public static int cooldownTicks(int rawRof) {
        if (rawRof < 0) {
            throw new IllegalArgumentException("ROF 不能为负: " + rawRof);
        }
        return scaleLegacyTicks(rawRof);
    }

    /**
     * 按 {@code [General] BuildSpeed}（千分之一分钟 / 1000 资金）把造价换算为生产逻辑帧数。
     *
     * <p>原版遭遇战以 15Hz 基准速度推进建造，这里按 {@code LEGACY_TICKS_PER_SECOND} 与 30Hz 对齐节奏。
     *
     * @param cost 造价，必须为非负
     * @param buildSpeedMilli {@code BuildSpeed} 千分之一单位，必须为正
     * @return 生产逻辑帧数，至少为 1
     * @throws IllegalArgumentException 若造价为负或建造速度不是正数
     */
    public static int productionTicks(int cost, int buildSpeedMilli) {
        if (cost < 0) {
            throw new IllegalArgumentException("造价不能为负: " + cost);
        }
        if (buildSpeedMilli <= 0) {
            throw new IllegalArgumentException("BuildSpeed 必须为正: " + buildSpeedMilli);
        }
        long ticksPerSecond = GameClock.DEFAULT_TICKS_PER_SECOND;
        long ticks =
                (long) cost
                        * (long) buildSpeedMilli
                        * (long) LEGACY_TICKS_PER_SECOND
                        * ticksPerSecond
                        / 1_000_000L;
        if (ticks <= 0L) {
            return 1;
        }
        if (ticks > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) ticks;
    }

    /**
     * 把以 15 帧/秒为基准的间隔换算到本引擎默认 30Hz。
     *
     * @param legacyTicks 原间隔帧数，必须为非负
     * @return 本引擎逻辑帧数，恒为非负
     * @throws IllegalArgumentException 若 {@code legacyTicks} 为负
     */
    public static int scaleLegacyTicks(int legacyTicks) {
        if (legacyTicks < 0) {
            throw new IllegalArgumentException("原版帧数不能为负: " + legacyTicks);
        }
        return (int)
                ((long) legacyTicks
                        * (long) GameClock.DEFAULT_TICKS_PER_SECOND
                        / (long) LEGACY_TICKS_PER_SECOND);
    }

    /**
     * 把武器弹道 {@code Speed} 换算为每秒格数；0 表示即时命中。
     *
     * @param rawSpeed 原始弹道速度，必须为非负
     * @return 每秒格数，永不为 {@code null}
     * @throws IllegalArgumentException 若 {@code rawSpeed} 为负
     */
    public static Fixed16 projectileCellsPerSecond(int rawSpeed) {
        if (rawSpeed < 0) {
            throw new IllegalArgumentException("弹道速度不能为负: " + rawSpeed);
        }
        if (rawSpeed == 0) {
            return Fixed16.ZERO;
        }
        return Fixed16.fromRatio(rawSpeed * LEGACY_TICKS_PER_SECOND, LEPTONS_PER_CELL);
    }
}
