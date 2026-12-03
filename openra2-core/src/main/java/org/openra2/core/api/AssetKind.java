package org.openra2.core.api;

/**
 * CPU 侧资源的种类。
 *
 * <p>资源以逻辑标识检索，与具体文件路径解耦。原版容器格式的解析由 {@code openra2-assets} 在实现阶段完成，本枚举只声明种类。
 */
public enum AssetKind {

    /** 资源容器。 */
    MIX,

    /** 调色盘索引精灵。 */
    SHP,

    /** 调色盘。 */
    PAL,

    /** 地形图块。 */
    TMP,

    /** 体素模型。 */
    VXL,

    /** 体素动画/骨架，通常与 {@link #VXL} 配合使用。 */
    HVA,

    /** 音频样本。 */
    AUD,

    /** 字符串表。 */
    CSF,

    /** Westwood FONT 点阵字。 */
    FNT
}
