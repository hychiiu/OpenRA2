package org.openra2.renderer.api;

import java.util.Objects;

/**
 * 渲染过程中无法继续执行时抛出的未检查异常。
 *
 * <p>用于描述资源缺失、设备失败或提交参数不合法等情况，而不是去伪装一次成功的绘制。
 */
public class RenderException extends RuntimeException {

    /**
     * 用说明文字构造异常。
     *
     * @param message 说明，不得为 {@code null} 或空白
     * @throws NullPointerException 若 {@code message} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code message} 为空白
     */
    public RenderException(String message) {
        super(requireMessage(message));
    }

    /**
     * 用说明文字和原因构造异常。
     *
     * @param message 说明，不得为 {@code null} 或空白
     * @param cause 原因，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code message} 为空白
     */
    public RenderException(String message, Throwable cause) {
        super(requireMessage(message), Objects.requireNonNull(cause, "cause"));
    }

    /**
     * 校验说明文字。
     *
     * @param message 说明
     * @return 原值
     */
    private static String requireMessage(String message) {
        Objects.requireNonNull(message, "message");
        if (message.isBlank()) {
            throw new IllegalArgumentException("异常说明不能为空白");
        }
        return message;
    }
}
