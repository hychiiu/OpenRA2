package org.openra2.assets;

/**
 * 资源字节无法按公开格式解析时抛出的异常。
 *
 * <p>用于空包以外的损坏头部、截断数据、非法计数值以及无法识别的变体。调用方应把它视为格式错误，而不是静默忽略。
 */
public final class AssetFormatException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * 用说明构造异常。
     *
     * @param message 错误说明，不得为 {@code null}
     */
    public AssetFormatException(String message) {
        super(message);
    }

    /**
     * 用说明和原因构造异常。
     *
     * @param message 错误说明，不得为 {@code null}
     * @param cause 原因，可以为 {@code null}
     */
    public AssetFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
