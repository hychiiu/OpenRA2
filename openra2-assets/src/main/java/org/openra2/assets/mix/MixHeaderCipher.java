package org.openra2.assets.mix;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import org.openra2.assets.AssetFormatException;

/**
 * MIX 扩展头所用的密钥派生与 Blowfish/ECB 加解密。
 *
 * <p>公开格式约定：标志之后的 80 字节密钥源被拆成两个小端大整数，用公开指数 {@code 0x10001} 和公开模数做模幂，再把每个结果的低 39 字节拼接并截取前 56 字节，作为
 * Blowfish 密钥。写出加密容器时使用同一套历史上随格式公开的模数与私有指数。
 */
public final class MixHeaderCipher {

    /** 密钥源长度。 */
    public static final int KEY_SOURCE_LENGTH = 80;

    /** Blowfish 密钥长度。 */
    public static final int BLOWFISH_KEY_LENGTH = 56;

    /** Blowfish 分组长度。 */
    public static final int BLOCK_SIZE = 8;

    /** 公开指数。 */
    private static final BigInteger PUBLIC_EXPONENT = BigInteger.valueOf(0x10001);

    /**
     * 历史上随 {@code keys.ini} 公开的模数，来源于 Base64/DER 编码 {@code
     * AihRvNoIbTn85FZRYNZRcT+i6KpU+maCsEqr3Q5q+LDB5tH7Tz2qQ38V}。
     */
    private static final BigInteger MODULUS =
            decodeDerInteger("AihRvNoIbTn85FZRYNZRcT+i6KpU+maCsEqr3Q5q+LDB5tH7Tz2qQ38V");

    /** 历史上随 {@code keys.ini} 公开的私有指数，仅用于写出加密 MIX。 */
    private static final BigInteger PRIVATE_EXPONENT =
            decodeDerInteger("AigKVje8mROcR8QixnxUEF5b29Curkq01DNDWCdOG99XBqH79OaCiTCB");

    /** 每个 RSA 块解密后取多少字节作为密钥材料。 */
    private static final int OUTPUT_BYTES_PER_BLOCK = (MODULUS.bitLength() - 1) / 8;

    /** 每个 RSA 块消耗的输入字节数。 */
    private static final int INPUT_BYTES_PER_BLOCK = OUTPUT_BYTES_PER_BLOCK + 1;

    private MixHeaderCipher() {}

    /**
     * 从 80 字节密钥源派生 56 字节 Blowfish 密钥。
     *
     * @param keySource 密钥源，长度必须为 {@link #KEY_SOURCE_LENGTH}
     * @return 56 字节密钥，永不为 {@code null}
     * @throws NullPointerException 若 {@code keySource} 为 {@code null}
     * @throws AssetFormatException 若长度不正确或派生结果不足
     */
    public static byte[] deriveKey(byte[] keySource) {
        Objects.requireNonNull(keySource, "keySource");
        if (keySource.length != KEY_SOURCE_LENGTH) {
            throw new AssetFormatException(
                    "MIX 密钥源长度必须为 " + KEY_SOURCE_LENGTH + "，实际为 " + keySource.length);
        }
        byte[] material = new byte[BLOWFISH_KEY_LENGTH + OUTPUT_BYTES_PER_BLOCK];
        int written = 0;
        int offset = 0;
        while (offset + INPUT_BYTES_PER_BLOCK <= keySource.length
                && written < BLOWFISH_KEY_LENGTH) {
            BigInteger block = fromLittleEndian(keySource, offset, INPUT_BYTES_PER_BLOCK);
            BigInteger decoded = block.modPow(PUBLIC_EXPONENT, MODULUS);
            toLittleEndian(decoded, material, written, OUTPUT_BYTES_PER_BLOCK);
            written += OUTPUT_BYTES_PER_BLOCK;
            offset += INPUT_BYTES_PER_BLOCK;
        }
        if (written < BLOWFISH_KEY_LENGTH) {
            throw new AssetFormatException(
                    "MIX 密钥派生只得到 " + written + " 字节，不足 " + BLOWFISH_KEY_LENGTH);
        }
        return Arrays.copyOf(material, BLOWFISH_KEY_LENGTH);
    }

    /**
     * 把 56 字节 Blowfish 密钥封装为 80 字节密钥源，供写出加密 MIX 使用。
     *
     * @param blowfishKey 56 字节密钥，不得为 {@code null}
     * @return 80 字节密钥源，永不为 {@code null}
     * @throws NullPointerException 若 {@code blowfishKey} 为 {@code null}
     * @throws IllegalArgumentException 若密钥长度不是 56
     */
    public static byte[] wrapKey(byte[] blowfishKey) {
        Objects.requireNonNull(blowfishKey, "blowfishKey");
        if (blowfishKey.length != BLOWFISH_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "Blowfish 密钥长度必须为 " + BLOWFISH_KEY_LENGTH + "，实际为 " + blowfishKey.length);
        }
        byte[] source = new byte[KEY_SOURCE_LENGTH];
        int remaining = blowfishKey.length;
        int keyOffset = 0;
        int sourceOffset = 0;
        while (remaining > 0) {
            int chunk = Math.min(OUTPUT_BYTES_PER_BLOCK, remaining);
            byte[] blockBytes = new byte[OUTPUT_BYTES_PER_BLOCK];
            System.arraycopy(blowfishKey, keyOffset, blockBytes, 0, chunk);
            BigInteger plain = fromLittleEndian(blockBytes, 0, OUTPUT_BYTES_PER_BLOCK);
            if (plain.compareTo(MODULUS) >= 0) {
                throw new IllegalArgumentException("Blowfish 密钥块不小于 RSA 模数，无法封装");
            }
            BigInteger cipher = plain.modPow(PRIVATE_EXPONENT, MODULUS);
            toLittleEndian(cipher, source, sourceOffset, INPUT_BYTES_PER_BLOCK);
            keyOffset += chunk;
            remaining -= chunk;
            sourceOffset += INPUT_BYTES_PER_BLOCK;
        }
        return source;
    }

    /**
     * 用给定密钥解密 Blowfish/ECB 分组。输入长度必须是 8 的倍数。
     *
     * @param blowfishKey 56 字节密钥，不得为 {@code null}
     * @param cipherText 密文，不得为 {@code null}
     * @return 明文，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若长度不是分组的整数倍，或解密失败
     */
    public static byte[] decrypt(byte[] blowfishKey, byte[] cipherText) {
        return transform(Cipher.DECRYPT_MODE, blowfishKey, cipherText, "解密");
    }

    /**
     * 用给定密钥加密 Blowfish/ECB 分组。输入长度必须是 8 的倍数。
     *
     * @param blowfishKey 56 字节密钥，不得为 {@code null}
     * @param plainText 明文，不得为 {@code null}
     * @return 密文，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若长度不是分组的整数倍
     */
    public static byte[] encrypt(byte[] blowfishKey, byte[] plainText) {
        try {
            return transform(Cipher.ENCRYPT_MODE, blowfishKey, plainText, "加密");
        } catch (AssetFormatException exception) {
            throw new IllegalArgumentException(exception.getMessage(), exception);
        }
    }

    /**
     * 把长度向上取整到 Blowfish 分组对齐。
     *
     * @param length 原始长度，必须为非负
     * @return 对齐后的长度
     * @throws IllegalArgumentException 若长度为负
     */
    public static int align(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("长度不能为负: " + length);
        }
        int remainder = length & (BLOCK_SIZE - 1);
        if (remainder == 0) {
            return length;
        }
        return length + (BLOCK_SIZE - remainder);
    }

    /**
     * 执行 Blowfish/ECB 变换。
     *
     * @param mode 加密或解密
     * @param blowfishKey 密钥
     * @param input 输入
     * @param action 动名词，用于错误信息
     * @return 输出
     */
    private static byte[] transform(int mode, byte[] blowfishKey, byte[] input, String action) {
        Objects.requireNonNull(blowfishKey, "blowfishKey");
        Objects.requireNonNull(input, "input");
        if (blowfishKey.length != BLOWFISH_KEY_LENGTH) {
            throw new AssetFormatException(
                    "Blowfish 密钥长度必须为 " + BLOWFISH_KEY_LENGTH + "，实际为 " + blowfishKey.length);
        }
        if ((input.length & (BLOCK_SIZE - 1)) != 0) {
            throw new AssetFormatException(
                    "Blowfish " + action + " 的数据长度必须是 " + BLOCK_SIZE + " 的倍数，实际为 " + input.length);
        }
        try {
            Cipher cipher = Cipher.getInstance("Blowfish/ECB/NoPadding");
            cipher.init(mode, new SecretKeySpec(blowfishKey, "Blowfish"));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException exception) {
            throw new AssetFormatException("MIX 头部 Blowfish " + action + " 失败", exception);
        }
    }

    /**
     * 解码 Base64 DER INTEGER，得到无符号大整数。
     *
     * @param base64 Base64 文本
     * @return 整数
     */
    private static BigInteger decodeDerInteger(String base64) {
        byte[] der = Base64.getDecoder().decode(base64);
        if (der.length < 2 || der[0] != 0x02) {
            throw new IllegalStateException("Westwood 密钥不是 DER INTEGER");
        }
        int offset = 1;
        int length = der[offset] & 0xFF;
        offset++;
        if ((length & 0x80) != 0) {
            int lengthOfLength = length & 0x7F;
            length = 0;
            for (int i = 0; i < lengthOfLength; i++) {
                length = (length << 8) | (der[offset] & 0xFF);
                offset++;
            }
        }
        if (offset + length > der.length) {
            throw new IllegalStateException("Westwood 密钥 DER 长度越界");
        }
        byte[] value = Arrays.copyOfRange(der, offset, offset + length);
        return new BigInteger(1, value);
    }

    /**
     * 把小端字节解释为无符号大整数。
     *
     * @param source 源数组
     * @param offset 起始下标
     * @param length 长度
     * @return 整数
     */
    private static BigInteger fromLittleEndian(byte[] source, int offset, int length) {
        byte[] bigEndian = new byte[length];
        for (int i = 0; i < length; i++) {
            bigEndian[i] = source[offset + length - 1 - i];
        }
        return new BigInteger(1, bigEndian);
    }

    /**
     * 把大整数写成固定长度的小端字节，不足补 0，超出则视为格式错误。
     *
     * @param value 整数
     * @param destination 目标
     * @param offset 起始下标
     * @param length 长度
     */
    private static void toLittleEndian(
            BigInteger value, byte[] destination, int offset, int length) {
        byte[] raw = value.toByteArray();
        int start = 0;
        if (raw.length > 0 && raw[0] == 0) {
            start = 1;
        }
        int meaningful = raw.length - start;
        if (meaningful > length) {
            throw new AssetFormatException(
                    "RSA 结果长度为 " + meaningful + " 字节，无法写入 " + length + " 字节的小端缓冲");
        }
        Arrays.fill(destination, offset, offset + length, (byte) 0);
        for (int i = 0; i < meaningful; i++) {
            destination[offset + i] = raw[raw.length - 1 - i];
        }
    }
}
