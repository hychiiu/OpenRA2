package org.openra2.client.app;

/**
 * 桌面应用程序生命周期契约。
 *
 * <p>实现负责创建窗口、装配模拟与渲染、以及驱动主循环。在窗口、输入和呈现都能完整写对之前，不会提供空的启动类。
 */
public interface GameApplication extends AutoCloseable {

    /**
     * 启动应用程序并进入主循环，直到 {@link #requestStop()} 或窗口关闭。
     *
     * @throws IllegalStateException 若已经启动，或已经关闭
     */
    void run();

    /** 请求在当前帧结束后离开主循环。 */
    void requestStop();

    /**
     * 判断应用程序是否已经关闭。
     *
     * @return 若已关闭返回 {@code true}
     */
    boolean isClosed();

    /** 释放窗口与客户端资源。重复关闭必须是安全的。 */
    @Override
    void close();
}
