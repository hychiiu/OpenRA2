package org.openra2.client.app;

import java.util.Objects;

/**
 * 与具体窗口库无关的一次输入事件。
 *
 * @param kind 事件种类，不得为 {@code null}
 * @param keyCode 键盘键码；与键盘无关时为 {@link #NO_KEY}
 * @param pointerX 指针 X 坐标；与指针无关时为 {@link #NO_POINTER}
 * @param pointerY 指针 Y 坐标；与指针无关时为 {@link #NO_POINTER}
 * @param pressed 若为按下、点击或重复触发则为 {@code true}，释放时为 {@code false}
 */
public record InputEvent(
        InputEventKind kind, int keyCode, int pointerX, int pointerY, boolean pressed) {

    /** 表示本事件不包含键盘键码。 */
    public static final int NO_KEY = -1;

    /** 表示本事件不包含指针坐标。 */
    public static final int NO_POINTER = Integer.MIN_VALUE;

    /**
     * 校验事件。
     *
     * @throws NullPointerException 若 {@code kind} 为 {@code null}
     */
    public InputEvent {
        Objects.requireNonNull(kind, "kind");
    }
}
