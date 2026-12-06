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

    /** 攻击移动模式。 */
    public static final int A = 'A';

    /** 部署 / 展开。 */
    public static final int D = 'D';

    /** 原地警戒。 */
    public static final int G = 'G';

    /** 镜头回到主基地。 */
    public static final int H = 'H';

    /** 出售建筑。 */
    public static final int X = 'X';

    /** 编队数字键 0。 */
    public static final int DIGIT_0 = '0';

    /** 编队数字键 1。 */
    public static final int DIGIT_1 = '1';

    /** 编队数字键 2。 */
    public static final int DIGIT_2 = '2';

    /** 编队数字键 3。 */
    public static final int DIGIT_3 = '3';

    /** 编队数字键 4。 */
    public static final int DIGIT_4 = '4';

    /** 编队数字键 5。 */
    public static final int DIGIT_5 = '5';

    /** 编队数字键 6。 */
    public static final int DIGIT_6 = '6';

    /** 编队数字键 7。 */
    public static final int DIGIT_7 = '7';

    /** 编队数字键 8。 */
    public static final int DIGIT_8 = '8';

    /** 编队数字键 9。 */
    public static final int DIGIT_9 = '9';

    /** 取消指令或清空选择。 */
    public static final int ESCAPE = 27;

    /** 制表键。 */
    public static final int TAB = 9;

    /** Shift 修饰键掩码。 */
    public static final int MOD_SHIFT = 1;

    /** Ctrl 修饰键掩码。 */
    public static final int MOD_CTRL = 2;

    /** Alt 修饰键掩码。 */
    public static final int MOD_ALT = 4;

    /** 鼠标左键。 */
    public static final int MOUSE_LEFT = 0;

    /** 鼠标右键。 */
    public static final int MOUSE_RIGHT = 1;

    /** 鼠标中键。 */
    public static final int MOUSE_MIDDLE = 2;

    private KeyCodes() {}
}
