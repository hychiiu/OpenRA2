package org.openra2.client.audio;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.openra2.core.api.WorldView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 使用 OpenAL 把快照差异变成设备上的短促合成音。
 *
 * <p>本类型是仓库中唯一允许调用 OpenAL 的实现。设备不可用或本地库无法加载时，{@link #tryCreate()} 返回空，调用方应改用 {@link
 * RecordingAudioEngine}。
 */
public final class OpenAlAudioEngine implements AudioEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpenAlAudioEngine.class);

    private final long device;
    private final long context;
    private final int[] buffers;
    private final int[] sources;
    private WorldView previous;
    private boolean closed;

    /**
     * 尝试打开默认 OpenAL 设备。失败时不抛出异常，以便没有声卡的环境继续用记录引擎验收。
     *
     * @return 引擎；无法打开设备时为空
     */
    public static Optional<OpenAlAudioEngine> tryCreate() {
        try {
            long device = org.lwjgl.openal.ALC10.alcOpenDevice((ByteBuffer) null);
            if (device == 0L) {
                LOGGER.info("无法打开 OpenAL 设备，将跳过真实发声");
                return Optional.empty();
            }
            ALCCapabilities capabilities = ALC.createCapabilities(device);
            long context = org.lwjgl.openal.ALC10.alcCreateContext(device, (IntBuffer) null);
            if (context == 0L) {
                org.lwjgl.openal.ALC10.alcCloseDevice(device);
                LOGGER.info("无法创建 OpenAL 上下文，将跳过真实发声");
                return Optional.empty();
            }
            if (!org.lwjgl.openal.ALC10.alcMakeContextCurrent(context)) {
                org.lwjgl.openal.ALC10.alcDestroyContext(context);
                org.lwjgl.openal.ALC10.alcCloseDevice(device);
                LOGGER.info("无法激活 OpenAL 上下文，将跳过真实发声");
                return Optional.empty();
            }
            AL.createCapabilities(capabilities);
            return Optional.of(new OpenAlAudioEngine(device, context));
        } catch (UnsatisfiedLinkError | RuntimeException exception) {
            LOGGER.info("加载 OpenAL 失败，将跳过真实发声: {}", exception.toString());
            return Optional.empty();
        }
    }

    /**
     * 在已经激活的上下文中分配缓冲与音源。
     *
     * @param device 设备句柄
     * @param context 上下文句柄
     */
    private OpenAlAudioEngine(long device, long context) {
        this.device = device;
        this.context = context;
        AudioCueKind[] kinds = AudioCueKind.values();
        this.buffers = new int[kinds.length];
        this.sources = new int[kinds.length];
        org.lwjgl.openal.AL10.alGenBuffers(buffers);
        org.lwjgl.openal.AL10.alGenSources(sources);
        for (int i = 0; i < kinds.length; i++) {
            short[] pcm = SyntheticTones.pcm(kinds[i]);
            ShortBuffer data = org.lwjgl.system.MemoryUtil.memAllocShort(pcm.length);
            data.put(pcm).flip();
            try {
                org.lwjgl.openal.AL10.alBufferData(
                        buffers[i],
                        org.lwjgl.openal.AL10.AL_FORMAT_MONO16,
                        data,
                        SyntheticTones.SAMPLE_RATE);
            } finally {
                org.lwjgl.system.MemoryUtil.memFree(data);
            }
            org.lwjgl.openal.AL10.alSourcei(
                    sources[i], org.lwjgl.openal.AL10.AL_BUFFER, buffers[i]);
        }
    }

    @Override
    public void consume(WorldView view) {
        Objects.requireNonNull(view, "view");
        ensureOpen();
        List<AudioCue> cues = AudioCues.diff(previous, view);
        previous = view;
        for (int i = 0; i < cues.size(); i++) {
            int source = sources[indexOf(cues.get(i).kind())];
            org.lwjgl.openal.AL10.alSourceStop(source);
            org.lwjgl.openal.AL10.alSourcePlay(source);
        }
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        org.lwjgl.openal.AL10.alDeleteSources(sources);
        org.lwjgl.openal.AL10.alDeleteBuffers(buffers);
        org.lwjgl.openal.ALC10.alcMakeContextCurrent(0L);
        org.lwjgl.openal.ALC10.alcDestroyContext(context);
        org.lwjgl.openal.ALC10.alcCloseDevice(device);
    }

    /**
     * 关闭后拒绝再消费快照。
     *
     * @throws IllegalStateException 若已经关闭
     */
    /**
     * 返回提示种类在缓冲数组中的下标，不使用 {@code Enum.ordinal()}。
     *
     * @param kind 种类
     * @return 下标
     */
    private static int indexOf(AudioCueKind kind) {
        AudioCueKind[] kinds = AudioCueKind.values();
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] == kind) {
                return i;
            }
        }
        throw new IllegalArgumentException("未知声音提示: " + kind);
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("音频引擎已经关闭");
        }
    }
}
