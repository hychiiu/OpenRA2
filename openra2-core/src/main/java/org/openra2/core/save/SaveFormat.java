package org.openra2.core.save;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 显式二进制存档格式契约。
 *
 * <p>实现必须自行定义字节布局并在文档中写清，不得把 Kryo 或 Java 内置对象序列化当作唯一格式。
 */
public interface SaveFormat {

    /**
     * 将存档写入输出流。
     *
     * @param out 输出流，不得为 {@code null}
     * @param save 存档内容，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IOException 若写入失败
     */
    void write(OutputStream out, GameSave save) throws IOException;

    /**
     * 从输入流读取一份存档。
     *
     * @param in 输入流，不得为 {@code null}
     * @return 存档内容，永不为 {@code null}
     * @throws NullPointerException 若 {@code in} 为 {@code null}
     * @throws IOException 若读取失败或格式无法识别
     */
    GameSave read(InputStream in) throws IOException;
}
