package org.openra2.mod.yr.ini;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Objects;

/**
 * 原版风格 INI 文本的行解析器。
 *
 * <p>支持 {@code [Section]}、{@code Key=Value}、行首或值后的 {@code ;} 注释，以及空行。键与节的空白会被去掉。本实现是清洁室重写，只依据公开的
 * INI 约定，不复制任何第三方源码。
 */
public final class IniParser {

    /** 禁止实例化。 */
    private IniParser() {}

    /**
     * 从字符流解析一份文档。调用方负责关闭读取器。
     *
     * @param reader 字符流，不得为 {@code null}
     * @return 文档，永不为 {@code null}
     * @throws NullPointerException 若 {@code reader} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws IllegalArgumentException 若出现没有所属节的键
     */
    public static IniDocument parse(Reader reader) throws IOException {
        Objects.requireNonNull(reader, "reader");
        BufferedReader buffered =
                reader instanceof BufferedReader
                        ? (BufferedReader) reader
                        : new BufferedReader(reader);
        IniDocument document = new IniDocument();
        IniSection current = null;
        String line;
        while ((line = buffered.readLine()) != null) {
            String trimmed = stripComment(line).strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.charAt(0) == '[') {
                int close = trimmed.indexOf(']');
                if (close <= 1) {
                    throw new IllegalArgumentException("无法解析节标题: " + trimmed);
                }
                String name = trimmed.substring(1, close).strip();
                if (name.isEmpty()) {
                    throw new IllegalArgumentException("节名不能为空白");
                }
                current = document.section(name).orElse(new IniSection(name));
                document.put(current);
                current = document.section(name).orElseThrow();
                continue;
            }
            int equals = trimmed.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            if (current == null) {
                throw new IllegalArgumentException("键出现在任何节之前: " + trimmed);
            }
            String key = trimmed.substring(0, equals).strip();
            String value = trimmed.substring(equals + 1).strip();
            if (key.isEmpty()) {
                throw new IllegalArgumentException("键名不能为空白");
            }
            current.put(key, value);
        }
        return document;
    }

    /**
     * 去掉未被引号包裹的分号及其后的注释。
     *
     * @param line 原始行
     * @return 去掉注释后的行
     */
    static String stripComment(String line) {
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
                continue;
            }
            if (ch == ';' && !inQuotes) {
                return line.substring(0, i);
            }
        }
        return line;
    }
}
