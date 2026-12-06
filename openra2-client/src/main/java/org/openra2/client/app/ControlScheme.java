package org.openra2.client.app;

import java.util.Locale;
import java.util.Objects;

/** 即时战略鼠标操作方案，同时支持现代右键指令与原版 RA2 经典左键指令。 */
public enum ControlScheme {

    /** 现代操作方案：左键点选/框选，右键上下文移动/攻击，右键长按拖拽滚屏。 */
    MODERN,

    /** 经典 RA2 操作方案：未选中时左键点选；已选中我方单位时左键移动/攻击/切换友方，右键取消选中。 */
    CLASSIC;

    /**
     * 解析命令行操作方案名称（不区分大小写，支持 {@code modern} 与 {@code classic}）。
     *
     * @param raw 原始名称文本，不得为 {@code null}
     * @return 解析后的操作方案，永不为 {@code null}
     * @throws NullPointerException 若 {@code raw} 为 {@code null}
     * @throws IllegalArgumentException 若名称不受支持
     */
    public static ControlScheme parse(String raw) {
        Objects.requireNonNull(raw, "raw");
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "modern" -> MODERN;
            case "classic" -> CLASSIC;
            default -> throw new IllegalArgumentException("未知的操作方案（仅支持 modern 或 classic）: " + raw);
        };
    }
}
