package org.openra2.client.app;

/**
 * 与窗口库无关的键盘键码，采用对应的 US-ASCII 码点。
 *
 * <p>客户端不得把 GLFW 键码泄漏到输入契约中。
 */
public final class KeyCodes {

    /** 停止。 */
    public static final int S = 'S';

    /** 生产。 */
    public static final int P = 'P';

    private KeyCodes() {}
}
