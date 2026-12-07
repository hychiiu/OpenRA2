package org.openra2.client.audio;

import org.openra2.core.api.WorldView;

/**
 * 音频引擎契约。
 *
 * <p>实现只根据连续两份快照之间可观察的变化及本地交互事件播放声音，不得读取模拟内部状态，也不得把 OpenAL 调用泄漏到本接口之外。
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
     * 主动触发一条与局部交互相关的单次声音或语音提示（例如选中语音、界面按键与建筑放置音）。
     *
     * @param cue 待播放的声音提示，不得为 {@code null}
     * @throws NullPointerException 若 {@code cue} 为 {@code null}
     * @throws IllegalStateException 若引擎已经关闭
     */
    default void trigger(AudioCue cue) {}

    /**
     * 按当前墙钟纳秒时间戳推进排队中的延迟语音（如串行 EVA 对白队列）。
     *
     * @param nowNanos 当前单调纳秒时间戳
     * @throws IllegalStateException 若引擎已经关闭
     */
    default void poll(long nowNanos) {}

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
