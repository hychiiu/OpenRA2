package org.openra2.assets.io;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.math.Fixed16;

/**
 * 在资源文件中的 IEEE 754 单精度值与 {@link Fixed16} 之间做转换。
 *
 * <p>TS/RA2 的 VXL、HVA 在部件变换中使用小端浮点。逻辑层和本模块对外契约只暴露定点，因此解析后立即转换，写出时再还原为浮点。
 */
public final class Fixed16Floats {

    /** 禁止实例化。 */
    private Fixed16Floats() {}

    /**
     * 把有限的单精度值转换为 16.16 定点，按最接近的定点（半分远离零）舍入。
     *
     * @param value 有限浮点值
     * @return 对应的定点，永不为 {@code null}
     * @throws AssetFormatException 若值为非有限，或超出 {@link Fixed16} 的可表示范围
     */
    public static Fixed16 toFixed16(float value) {
        if (!Float.isFinite(value)) {
            throw new AssetFormatException("无法将非有限浮点转换为 Fixed16: " + value);
        }
        double scaled = (double) value * (double) Fixed16.UNIT;
        long rounded = Math.round(scaled);
        if (rounded > Integer.MAX_VALUE || rounded < Integer.MIN_VALUE) {
            throw new AssetFormatException("浮点值超出 Fixed16 范围: " + value);
        }
        return Fixed16.fromRaw((int) rounded);
    }

    /**
     * 把 16.16 定点还原为单精度浮点，供写出到文件使用。
     *
     * @param value 定点值，不得为 {@code null}
     * @return 单精度值
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     */
    public static float toFloat(Fixed16 value) {
        Objects.requireNonNull(value, "value");
        return value.raw() / (float) Fixed16.UNIT;
    }
}
