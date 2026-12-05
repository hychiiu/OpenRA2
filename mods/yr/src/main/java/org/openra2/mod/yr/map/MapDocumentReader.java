package org.openra2.mod.yr.map;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.openra2.core.api.AssetBytes;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.ini.IniSection;

/**
 * 把地图 INI 正文解析为 {@link MapDocument}。
 *
 * <p>支持松散 {@code .map}/{@code .mpr} 或从 {@code .mmx}/{@code .yro}/MIX
 * 中提取的地图主体。本读取器只解析头信息和节结构，不解码二进制地形包。
 */
public final class MapDocumentReader {

    /** 地图 INI 文本使用的单字节编码。 */
    public static final Charset MAP_CHARSET = StandardCharsets.ISO_8859_1;

    /** 禁止实例化。 */
    private MapDocumentReader() {}

    /**
     * 从资源字节解析地图头信息。
     *
     * @param logicalName 逻辑名，不得为 {@code null} 或空白
     * @param sourceLabel 来源说明，不得为 {@code null} 或空白
     * @param bytes 地图正文，不得为 {@code null}
     * @return 地图文档，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若缺少 {@code [Map]} 或 {@code [IsoMapPack5]}，或名称为空白
     */
    public static MapDocument parse(String logicalName, String sourceLabel, AssetBytes bytes) {
        Objects.requireNonNull(logicalName, "logicalName");
        Objects.requireNonNull(sourceLabel, "sourceLabel");
        Objects.requireNonNull(bytes, "bytes");
        if (logicalName.isBlank() || sourceLabel.isBlank()) {
            throw new IllegalArgumentException("地图逻辑名或来源说明不能为空白");
        }
        String text = new String(bytes.toByteArray(), MAP_CHARSET);
        IniDocument document;
        try {
            document = IniParser.parse(new StringReader(text));
        } catch (IOException ex) {
            throw new IllegalArgumentException("读取地图 INI 失败: " + sourceLabel, ex);
        }
        return parse(logicalName, sourceLabel, document);
    }

    /**
     * 从已解析的 INI 文档构造地图头信息。
     *
     * @param logicalName 逻辑名，不得为 {@code null} 或空白
     * @param sourceLabel 来源说明，不得为 {@code null} 或空白
     * @param document INI 文档，不得为 {@code null}
     * @return 地图文档，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若缺少必要节或字段
     */
    public static MapDocument parse(String logicalName, String sourceLabel, IniDocument document) {
        Objects.requireNonNull(logicalName, "logicalName");
        Objects.requireNonNull(sourceLabel, "sourceLabel");
        Objects.requireNonNull(document, "document");
        IniSection map =
                document.section("Map")
                        .orElseThrow(
                                () -> new IllegalArgumentException(sourceLabel + " 缺少 [Map] 节"));
        String theater =
                map.get("Theater")
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                sourceLabel + " 的 [Map] 缺少 Theater"))
                        .strip();
        MapSize size =
                MapSize.parse(
                        map.get("Size")
                                .orElseThrow(
                                        () ->
                                                new IllegalArgumentException(
                                                        sourceLabel + " 的 [Map] 缺少 Size")));
        MapSize localSize = map.get("LocalSize").map(MapSize::parse).orElse(size);
        if (document.section("IsoMapPack5").isEmpty()) {
            throw new IllegalArgumentException(sourceLabel + " 缺少 [IsoMapPack5] 节");
        }
        return new MapDocument(logicalName, sourceLabel, theater, size, localSize, document);
    }
}
