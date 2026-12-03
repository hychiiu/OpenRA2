package org.openra2.mod.yr.ini;

import org.openra2.core.clock.GameClock;
import org.openra2.core.math.Fixed16;

/**
 * 把原版规则字段换算成本引擎使用的定点与逻辑帧。
 *
 * <p>换算全部使用整数与 {@link Fixed16}，不引入浮点。这些比例是对公开字段含义的整数近似，并在本类中写明，后续若对齐到更精确的原版时钟可以集中修改。
 */
public final class YrRuleConversions {

    /** 原版移动与武器射速所依据的帧率。原版以约 15 帧/秒推进，本引擎默认 {@link GameClock#DEFAULT_TICKS_PER_SECOND} 为 30。 */
    public static final int LEGACY_TICKS_PER_SECOND = 15;

    /** 原版 {@code Speed} 的格/秒分母：每逻辑帧走 {@code Speed / LEPTONS_PER_CELL} 格，再乘以原版帧率得到每秒格数。 */
    public static final int LEPTONS_PER_CELL = 256;

    /** 未写 {@code BuildSpeed} 时，按官方常见的 0.7 分钟/1000 资金，即千分之 700。 */
    public static final int DEFAULT_BUILD_SPEED_MILLI = 700;

    /** 禁止实例化。 */
    private YrRuleConversions() {}

    /**
     * 把原版 {@code Speed} 换成「每秒单元格」的定点速度。
     *
     * <p>公式为 {@code Speed * 15 / 256} 格每秒。建筑或未写速度时传入 0。
     *
     * @param rawSpeed 原版速度字段，必须为非负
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
        return Fixed16.fromRatio(rawSpeed * LEGACY_TICKS_PER_SECOND, LEPTONS_PER_CELL);
    }

    /**
     * 把原版武器 {@code ROF} 换成以本引擎 30Hz 计的冷却逻辑帧。
     *
     * @param rawRof 原版射速间隔，必须为非负
     * @return 冷却逻辑帧，恒为非负
     * @throws IllegalArgumentException 若 {@code rawRof} 为负
     */
    public static int cooldownTicks(int rawRof) {
        if (rawRof < 0) {
            throw new IllegalArgumentException("ROF 不能为负: " + rawRof);
        }
        return scaleLegacyTicks(rawRof);
    }

    /**
     * 按 {@code [General] BuildSpeed}（千分之一分钟 / 1000 资金）把造价换成生产逻辑帧。
     *
     * <p>原版注释：{@code BuildSpeed} 是生产 1000 资金单位所需的分钟数。本引擎把该时间乘以 {@link
     * GameClock#DEFAULT_TICKS_PER_SECOND}。结果至少为 1 帧。
     *
     * @param cost 造价，必须为非负
     * @param buildSpeedMilli {@code BuildSpeed} 的千分之一单位，必须为正
     * @return 生产逻辑帧，恒为正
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
        // minutes = cost * buildSpeedMilli / (1000 * 1000)
        // ticks = minutes * 60 * ticksPerSecond
        long ticks = (long) cost * (long) buildSpeedMilli * 60L * ticksPerSecond / 1_000_000L;
        if (ticks <= 0L) {
            return 1;
        }
        if (ticks > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) ticks;
    }

    /**
     * 把原版以 15 帧为基准的间隔换到本引擎默认 30Hz。
     *
     * @param legacyTicks 原版帧数，必须为非负
     * @return 本引擎逻辑帧，恒为非负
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
     * 把原版武器弹道 {@code Speed} 换成每秒格数。未写或为 0 时视为即时命中。
     *
     * @param rawSpeed 原版弹道速度，必须为非负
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
