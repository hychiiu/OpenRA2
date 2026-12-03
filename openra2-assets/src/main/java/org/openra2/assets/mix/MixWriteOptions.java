package org.openra2.assets.mix;

import java.util.Objects;
import java.util.Optional;

/**
 * 写出 MIX 容器时的格式选项。
 *
 * @param extended 是否写出 RA/TS/RA2 使用的带标志扩展头；{@code false} 时写出早期无标志头
 * @param encrypted 是否加密扩展头；仅在 {@code extended} 为 {@code true} 时有效
 * @param checksum 是否在数据区末尾附加 SHA-1 校验和；仅在 {@code extended} 为 {@code true} 时有效
 * @param nameHash 条目名称哈希算法，不得为 {@code null}
 * @param blowfishKey 写出加密容器时使用的 56 字节密钥；为空时由写出器生成
 */
public record MixWriteOptions(
        boolean extended,
        boolean encrypted,
        boolean checksum,
        MixNameHash nameHash,
        Optional<byte[]> blowfishKey) {

    /**
     * 默认按 RA2 明文扩展头、CRC-32 哈希写出。
     *
     * @return 选项，永不为 {@code null}
     */
    public static MixWriteOptions ra2Plain() {
        return new MixWriteOptions(true, false, false, MixNameHash.CRC32, Optional.empty());
    }

    /**
     * 默认按 RA2 加密扩展头、CRC-32 哈希写出。
     *
     * @param blowfishKey 56 字节密钥，不得为 {@code null}
     * @return 选项，永不为 {@code null}
     * @throws NullPointerException 若 {@code blowfishKey} 为 {@code null}
     * @throws IllegalArgumentException 若密钥长度不是 56
     */
    public static MixWriteOptions ra2Encrypted(byte[] blowfishKey) {
        Objects.requireNonNull(blowfishKey, "blowfishKey");
        if (blowfishKey.length != MixHeaderCipher.BLOWFISH_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "Blowfish 密钥长度必须为 "
                            + MixHeaderCipher.BLOWFISH_KEY_LENGTH
                            + "，实际为 "
                            + blowfishKey.length);
        }
        return new MixWriteOptions(
                true, true, false, MixNameHash.CRC32, Optional.of(blowfishKey.clone()));
    }

    /**
     * 校验选项。
     *
     * @throws NullPointerException 若 {@code nameHash} 或 {@code blowfishKey} 为 {@code null}
     * @throws IllegalArgumentException 若在非扩展头上请求加密或校验和，或密钥长度不正确
     */
    public MixWriteOptions {
        Objects.requireNonNull(nameHash, "nameHash");
        Objects.requireNonNull(blowfishKey, "blowfishKey");
        if (!extended && (encrypted || checksum)) {
            throw new IllegalArgumentException("早期无标志 MIX 不支持加密或校验和");
        }
        blowfishKey =
                blowfishKey.map(
                        key -> {
                            if (key.length != MixHeaderCipher.BLOWFISH_KEY_LENGTH) {
                                throw new IllegalArgumentException(
                                        "Blowfish 密钥长度必须为 "
                                                + MixHeaderCipher.BLOWFISH_KEY_LENGTH
                                                + "，实际为 "
                                                + key.length);
                            }
                            return key.clone();
                        });
    }
}
