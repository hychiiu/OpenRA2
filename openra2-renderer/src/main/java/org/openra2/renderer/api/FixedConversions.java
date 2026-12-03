package org.openra2.renderer.api;

import java.util.Objects;
import org.openra2.core.math.Fixed16;

/**
 * 在渲染层把定点转换为浮点的唯一入口。
 *
 * <p>模拟与核心逻辑不得调用本类型。转换采用 {@code raw / 65536.0f}，仅用于视觉插值和屏幕投影。
 */
public final class FixedConversions {

    /** 禁止实例化。 */
    private FixedConversions() {}

    /**
     * 将定点数转换为 {@code float}。
     *
     * @param value 定点数，不得为 {@code null}
     * @return 对应的浮点近似值
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     */
    public static float toFloat(Fixed16 value) {
        Objects.requireNonNull(value, "value");
        return value.raw() / (float) Fixed16.UNIT;
    }
}
