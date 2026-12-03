package org.openra2.assets.aud;

import org.openra2.assets.AssetFormatException;

/**
 * Westwood AUD 头部中的压缩类型。
 *
 * <p>RA2 中的音效与语音几乎都使用 {@link #IMA_ADPCM}。未压缩 PCM 也按公开约定实现。类型 1 的 Westwood 8
 * 位滑动窗压缩缺少完整、可独立核验的公开算法说明，本解析器会明确拒绝，而不会给出错误的解码结果。
 */
public enum AudCodec {

    /** 未压缩 PCM：8 位为无符号，16 位为有符号小端，立体声按帧交错。 */
    PCM(0),

    /** Westwood 8 位专有压缩，本实现不解码。 */
    WESTWOOD_DELTA(1),

    /** IMA ADPCM（Westwood AUD 类型 99），每个样本 4 位。 */
    IMA_ADPCM(99);

    private final int code;

    /**
     * 用文件中的类型码构造枚举。
     *
     * @param code 类型码
     */
    AudCodec(int code) {
        this.code = code;
    }

    /**
     * 返回文件中的类型码。
     *
     * @return 类型码
     */
    public int code() {
        return code;
    }

    /**
     * 按类型码查找枚举。
     *
     * @param code 类型码
     * @return 对应类型
     * @throws AssetFormatException 若类型码无法识别
     */
    public static AudCodec fromCode(int code) {
        for (AudCodec codec : values()) {
            if (codec.code == code) {
                return codec;
            }
        }
        throw new AssetFormatException("无法识别的 AUD 压缩类型: " + code);
    }
}
