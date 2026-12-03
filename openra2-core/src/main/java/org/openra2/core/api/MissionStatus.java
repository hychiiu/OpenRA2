package org.openra2.core.api;

/**
 * 战役任务在快照中的胜负状态。
 *
 * <p>{@link #code()} 是写入校验和与文档的显式整数编码，不是 {@link Enum#ordinal()}。
 */
public enum MissionStatus {

    /** 当前对局没有绑定任务。 */
    NONE(0),

    /** 任务进行中，尚未分出胜负。 */
    IN_PROGRESS(1),

    /** 所有必选目标已经达成。 */
    VICTORY(2),

    /** 至少一个目标已经失败。 */
    DEFEAT(3);

    private final int code;

    /**
     * 绑定显式编码。
     *
     * @param code 编码，必须非负
     */
    MissionStatus(int code) {
        this.code = code;
    }

    /**
     * 返回文档化的整数编码。
     *
     * @return 编码
     */
    public int code() {
        return code;
    }

    /**
     * 按显式编码解析状态。
     *
     * @param code 编码
     * @return 状态，永不为 {@code null}
     * @throws IllegalArgumentException 若编码无法识别
     */
    public static MissionStatus fromCode(int code) {
        MissionStatus[] values = values();
        for (int i = 0; i < values.length; i++) {
            if (values[i].code == code) {
                return values[i];
            }
        }
        throw new IllegalArgumentException("无法识别的任务状态编码: " + code);
    }
}
