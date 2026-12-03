package org.openra2.client.audio;

import org.openra2.core.api.WorldView;

/**
 * 音频引擎契约。
 *
 * <p>实现只根据连续两份快照之间可观察的变化播放声音，不得读取模拟内部状态，也不得把 OpenAL 调用泄漏到本接口之外。
 */
public interface AudioEngine extends AutoCloseable {

    /**
     * 根据最新快照播放本帧应当发出的声音。
     *
     * @param view 最新只读快照，不得为 {@code null}
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     * @throws IllegalStateException 若引擎已经关闭
     */
    void consume(WorldView view);

    /**
     * 判断引擎是否已经关闭。
     *
     * @return 若已关闭返回 {@code true}
     */
    boolean isClosed();

    /** 释放音频设备资源。重复关闭必须是安全的。 */
    @Override
    void close();
}
