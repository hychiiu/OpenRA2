package org.openra2.assets.csf;

/**
 * CSF 文件头中记录的语言编号。
 *
 * <p>编号与公开格式说明一致。未知编号仍可解析，只是没有对应的枚举常量。
 */
public enum CsfLanguage {

    /** 美国英语。 */
    US_ENGLISH(0),

    /** 英国英语。 */
    UK_ENGLISH(1),

    /** 德语。 */
    GERMAN(2),

    /** 法语。 */
    FRENCH(3),

    /** 西班牙语。 */
    SPANISH(4),

    /** 意大利语。 */
    ITALIAN(5),

    /** 日语。 */
    JAPANESE(6),

    /** Jabberwockie。 */
    JABBERWOCKIE(7),

    /** 韩语。 */
    KOREAN(8),

    /** 中文。 */
    CHINESE(9);

    private final int code;

    /**
     * 绑定语言编号。
     *
     * @param code 文件中的整数编号
     */
    CsfLanguage(int code) {
        this.code = code;
    }

    /**
     * 返回文件中的语言编号。
     *
     * @return 编号，位于 {@code [0, 9]}
     */
    public int code() {
        return code;
    }

    /**
     * 按编号查找已知语言。
     *
     * @param code 编号
     * @return 对应的枚举；未知编号时为空
     */
    public static java.util.Optional<CsfLanguage> find(int code) {
        for (CsfLanguage language : values()) {
            if (language.code == code) {
                return java.util.Optional.of(language);
            }
        }
        return java.util.Optional.empty();
    }
}
