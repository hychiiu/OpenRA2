package org.openra2.mod.yr.ini;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * 按插入顺序保存多份命名 INI 文本的来源。
 *
 * <p>文本由调用方在运行时提供，例如从零售 MIX 读出的字节。本类型不访问文件系统，也不会把原文写入仓库。
 */
public final class CompositeIniSource implements IniSource {

    private final LinkedHashMap<String, String> documents;

    /**
     * 用已有的名称到正文映射构造来源。
     *
     * @param documents 文档表，不得为 {@code null}，且至少包含一份；键与值都不得为 {@code null}
     * @throws NullPointerException 若表或其键值为 {@code null}
     * @throws IllegalArgumentException 若表为空或名称空白
     */
    public CompositeIniSource(java.util.Map<String, String> documents) {
        Objects.requireNonNull(documents, "documents");
        if (documents.isEmpty()) {
            throw new IllegalArgumentException("至少需要一份 INI 文档");
        }
        LinkedHashMap<String, String> copy = new LinkedHashMap<>();
        for (java.util.Map.Entry<String, String> entry : documents.entrySet()) {
            String name = Objects.requireNonNull(entry.getKey(), "name");
            String body = Objects.requireNonNull(entry.getValue(), "body");
            if (name.isBlank()) {
                throw new IllegalArgumentException("文档名不能为空白");
            }
            copy.put(name, body);
        }
        this.documents = copy;
    }

    /**
     * 用单份文本构造来源，文档名固定为 {@code rules}。
     *
     * @param text 文本，不得为 {@code null}
     * @return 来源，永不为 {@code null}
     * @throws NullPointerException 若 {@code text} 为 {@code null}
     */
    public static CompositeIniSource single(String text) {
        Objects.requireNonNull(text, "text");
        LinkedHashMap<String, String> documents = new LinkedHashMap<>();
        documents.put("rules", text);
        return new CompositeIniSource(documents);
    }

    /**
     * 从 ISO-8859-1 字节构造文本。
     *
     * @param bytes 字节，不得为 {@code null}
     * @return 文本，永不为 {@code null}
     * @throws NullPointerException 若 {@code bytes} 为 {@code null}
     */
    public static String latin1Text(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    /**
     * 向构建表追加一份文档并返回新的来源。
     *
     * @param name 文档名，不得为 {@code null}
     * @param text 文本，不得为 {@code null}
     * @return 新来源，永不为 {@code null}
     */
    public CompositeIniSource with(String name, String text) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(text, "text");
        LinkedHashMap<String, String> copy = new LinkedHashMap<>(documents);
        copy.put(name, text);
        return new CompositeIniSource(copy);
    }

    @Override
    public List<String> documentNames() {
        return List.copyOf(new ArrayList<>(documents.keySet()));
    }

    @Override
    public Reader open() throws IOException {
        return openDocument(documentNames().get(0));
    }

    @Override
    public Reader openDocument(String name) throws IOException {
        Objects.requireNonNull(name, "name");
        String body = documents.get(name);
        if (body == null) {
            throw new IOException("找不到名为 " + name + " 的 INI 文档");
        }
        return new StringReader(body);
    }
}
