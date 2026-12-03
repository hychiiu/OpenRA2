package org.openra2.assets.pack;

import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;

/**
 * 把原版地图 INI 中按编号排列的 Base64 片段拼成一段二进制。
 *
 * <p>调用方先抽出编号键和对应文本；本类型按编号排序后拼接，并在需要时补齐 Base64 填充。它不理解压缩格式，也不把原版数据写入仓库。
 */
public final class NumberedBase64 {

    /** 禁止实例化。 */
    private NumberedBase64() {}

    /**
     * 把编号键按数值顺序拼接并做 Base64 解码。
     *
     * @param numbers 键编号，不得为 {@code null}，长度必须与 {@code payloads} 一致
     * @param payloads 对应的 Base64 文本，不得为 {@code null}
     * @param sectionName 节名，用于错误信息，不得为 {@code null} 或空白
     * @return 解码后的字节，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若两个数组长度不一致、没有有效片段或节名为空白
     * @throws AssetFormatException 若 Base64 无法解码
     */
    public static byte[] decode(int[] numbers, String[] payloads, String sectionName) {
        Objects.requireNonNull(numbers, "numbers");
        Objects.requireNonNull(payloads, "payloads");
        Objects.requireNonNull(sectionName, "sectionName");
        if (sectionName.isBlank()) {
            throw new IllegalArgumentException("节名不能为空白");
        }
        if (numbers.length != payloads.length) {
            throw new IllegalArgumentException(
                    sectionName + " 编号与载荷数量不一致: " + numbers.length + " / " + payloads.length);
        }
        int count = numbers.length;
        if (count == 0) {
            throw new IllegalArgumentException(sectionName + " 节没有编号的 Base64 键");
        }
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) {
            Objects.requireNonNull(payloads[i], "payloads");
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Integer.compare(numbers[a], numbers[b]));
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < count; i++) {
            joined.append(payloads[order[i]].strip());
        }
        String raw = joined.toString();
        int pad = (4 - (raw.length() % 4)) % 4;
        if (pad != 0) {
            raw = raw + "=".repeat(pad);
        }
        try {
            return Base64.getDecoder().decode(raw);
        } catch (IllegalArgumentException ex) {
            throw new AssetFormatException(sectionName + " 的 Base64 无法解码", ex);
        }
    }
}
