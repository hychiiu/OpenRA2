package org.openra2.client.app;

/**
 * 与窗口库解耦的桌面输入事件流，由 {@link GlfwGameWindow} 采集并由 {@link TacticalInputController} 在主线程按顺序消费。
 *
 * <p>本契约不依赖 GLFW 原生常量，便于无头确定性单元测试直接回放输入序列。
 */
public sealed interface WindowInputEvent
        permits WindowInputEvent.Key, WindowInputEvent.MouseButton, WindowInputEvent.MouseMove {

    /**
     * 键盘按键事件。
     *
     * @param keyCode 平台无关键码（见 {@link KeyCodes}）
     * @param pressed 按下为 {@code true}，释放为 {@code false}
     * @param modifiers 修饰键位掩码（{@link KeyCodes#MOD_SHIFT} 等的按位或）
     */
    record Key(int keyCode, boolean pressed, int modifiers) implements WindowInputEvent {}

    /**
     * 鼠标按键事件。
     *
     * @param button 鼠标键编号（见 {@link KeyCodes#MOUSE_LEFT} 等）
     * @param pressed 按下为 {@code true}，释放为 {@code false}
     * @param x 光标相对客户区左上角的逻辑 X 坐标（像素）
     * @param y 光标相对客户区左上角的逻辑 Y 坐标（像素）
     * @param modifiers 修饰键位掩码（{@link KeyCodes#MOD_SHIFT} 等的按位或）
     */
    record MouseButton(int button, boolean pressed, float x, float y, int modifiers)
            implements WindowInputEvent {

        /**
         * 校验光标坐标为有限值。
         *
         * @throws IllegalArgumentException 若坐标非有限值
         */
        public MouseButton {
            if (!Float.isFinite(x) || !Float.isFinite(y)) {
                throw new IllegalArgumentException("鼠标坐标必须是有限值: " + x + "," + y);
            }
        }
    }

    /**
     * 鼠标移动事件。
     *
     * @param x 光标当前逻辑 X 坐标（像素）
     * @param y 光标当前逻辑 Y 坐标（像素）
     */
    record MouseMove(float x, float y) implements WindowInputEvent {

        /**
         * 校验光标坐标为有限值。
         *
         * @throws IllegalArgumentException 若坐标非有限值
         */
        public MouseMove {
            if (!Float.isFinite(x) || !Float.isFinite(y)) {
                throw new IllegalArgumentException("鼠标坐标必须是有限值: " + x + "," + y);
            }
        }
    }
}
