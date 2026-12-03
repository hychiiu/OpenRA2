package org.openra2.core.save;

/**
 * 一局对战在某一逻辑帧上的存档内容契约。
 *
 * <p>实现必须能够完整恢复时钟、随机数状态、世界状态和校验和。本接口不描述序列化编码；字节布局由 {@link SaveFormat} 定义。
 */
public interface GameSave {

    /**
     * 返回存档格式版本。
     *
     * @return 格式版本，必须为正
     */
    int formatVersion();

    /**
     * 返回存档对应的逻辑帧号。
     *
     * @return 逻辑帧号，恒为非负
     */
    long tick();

    /**
     * 返回该帧的确定性校验和。
     *
     * @return 校验和
     */
    long checksum();

    /**
     * 返回当时确定性随机数生成器的第一段状态。
     *
     * @return 第一段状态
     */
    long rngState0();

    /**
     * 返回当时确定性随机数生成器的第二段状态。
     *
     * @return 第二段状态
     */
    long rngState1();
}
