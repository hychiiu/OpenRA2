package org.openra2.sim.network;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.CommandType;

/**
 * 锁步交换所用的第 1 版显式小端二进制帧。
 *
 * <p>全部多字节整数均为小端。布局如下：
 *
 * <ol>
 *   <li>{@code OR2L}：4 字节 ASCII 文件头。
 *   <li>{@code formatVersion}：int32，当前必须为 {@link #VERSION}。
 *   <li>{@code kind}：u8，{@link #KIND_COMMANDS} 或 {@link #KIND_CHECKSUM}。
 *   <li>{@code playerId}、{@code tick}：各 int32。
 *   <li>若为指令帧：指令数量 int32，随后每条指令写出 tick、playerId、种类名称（uint16 长度 + UTF-8）、主/次目标、单元格 X/Y、类型标识与数量。
 *   <li>若为校验和帧：checksum 为 int64。
 *   <li>{@code OR2E}：4 字节 ASCII 文件尾。
 * </ol>
 *
 * <p>本格式不使用 Kryo、KryoNet 或 Java 内置对象序列化。进程内传输可以直接交付对象；编解码用于测试与未来的字节流传输。
 */
public final class LockstepWireFormat {

    /** 当前版本。 */
    public static final int VERSION = 1;

    /** 文件头。 */
    public static final String HEADER = "OR2L";

    /** 文件尾。 */
    public static final String FOOTER = "OR2E";

    /** 指令批次帧。 */
    public static final int KIND_COMMANDS = 1;

    /** 校验和帧。 */
    public static final int KIND_CHECKSUM = 2;

    /** 构造编解码器。 */
    public LockstepWireFormat() {}

    /**
     * 写出一帧本机指令批次。
     *
     * @param out 输出流，不得为 {@code null}
     * @param playerId 发送方玩家，必须非负
     * @param commands 批次，不得为 {@code null}
     * @throws IOException 若写出失败
     * @throws NullPointerException 若参数为 {@code null}
     * @throws IllegalArgumentException 若玩家标识为负
     */
    public void writeCommands(OutputStream out, int playerId, CommandBatch commands)
            throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(commands, "commands");
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        LittleEndianOutput buffer = new LittleEndianOutput();
        writePreamble(buffer, KIND_COMMANDS, playerId, commands.tick());
        buffer.writeI32(commands.size());
        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.commands().get(i);
            buffer.writeI32(command.tick());
            buffer.writeI32(command.playerId());
            writeUtf8(buffer, command.type().name());
            buffer.writeI32(command.primaryTargetId());
            buffer.writeI32(command.secondaryTargetId());
            buffer.writeI32(command.cellX());
            buffer.writeI32(command.cellY());
            buffer.writeI32(command.typeId());
            buffer.writeI32(command.quantity());
        }
        buffer.writeFourCc(FOOTER);
        out.write(buffer.toByteArray());
    }

    /**
     * 写出一帧校验和。
     *
     * @param out 输出流，不得为 {@code null}
     * @param playerId 发送方玩家，必须非负
     * @param tick 逻辑帧号，必须非负
     * @param checksum 校验和
     * @throws IOException 若写出失败
     * @throws NullPointerException 若输出流为 {@code null}
     * @throws IllegalArgumentException 若玩家或帧号为负
     */
    public void writeChecksum(OutputStream out, int playerId, int tick, long checksum)
            throws IOException {
        Objects.requireNonNull(out, "out");
        if (playerId < 0 || tick < 0) {
            throw new IllegalArgumentException(
                    "玩家标识和帧号必须非负: player=" + playerId + ", tick=" + tick);
        }
        LittleEndianOutput buffer = new LittleEndianOutput();
        writePreamble(buffer, KIND_CHECKSUM, playerId, tick);
        buffer.writeI64(checksum);
        buffer.writeFourCc(FOOTER);
        out.write(buffer.toByteArray());
    }

    /**
     * 读取一帧锁步消息。
     *
     * @param in 输入流，不得为 {@code null}
     * @return 消息，永不为 {@code null}
     * @throws IOException 若格式无法识别或被截断
     * @throws NullPointerException 若输入流为 {@code null}
     */
    public LockstepWireMessage read(InputStream in) throws IOException {
        Objects.requireNonNull(in, "in");
        byte[] bytes = in.readAllBytes();
        try {
            LittleEndianInput input = new LittleEndianInput(bytes);
            String header = input.readFourCc();
            if (!HEADER.equals(header)) {
                throw new IOException("无法识别的锁步帧头: " + header);
            }
            int version = input.readI32();
            if (version != VERSION) {
                throw new IOException("不支持的锁步帧版本: " + version);
            }
            int kind = input.readU8();
            int playerId = input.readI32();
            int tick = input.readI32();
            LockstepWireMessage message;
            if (kind == KIND_COMMANDS) {
                int count = input.readI32();
                if (count < 0) {
                    throw new IOException("指令数量不能为负: " + count);
                }
                List<Command> commands = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    int commandTick = input.readI32();
                    int commandPlayer = input.readI32();
                    CommandType type = CommandType.valueOf(readUtf8(input));
                    commands.add(
                            new Command(
                                    commandTick,
                                    commandPlayer,
                                    type,
                                    input.readI32(),
                                    input.readI32(),
                                    input.readI32(),
                                    input.readI32(),
                                    input.readI32(),
                                    input.readI32()));
                }
                message =
                        LockstepWireMessage.commands(
                                playerId, tick, new CommandBatch(tick, commands));
            } else if (kind == KIND_CHECKSUM) {
                message = LockstepWireMessage.checksum(playerId, tick, input.readI64());
            } else {
                throw new IOException("无法识别的锁步帧种类: " + kind);
            }
            String footer = input.readFourCc();
            if (!FOOTER.equals(footer)) {
                throw new IOException("锁步帧尾损坏或文件被截断: " + footer);
            }
            if (input.hasRemaining()) {
                throw new IOException("锁步帧在文件尾之后仍有多余字节");
            }
            return message;
        } catch (IOException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new IOException("无法解析锁步帧: " + exception.getMessage(), exception);
        }
    }

    /**
     * 写出公共帧头。
     *
     * @param buffer 缓冲
     * @param kind 种类
     * @param playerId 玩家
     * @param tick 帧号
     */
    private static void writePreamble(LittleEndianOutput buffer, int kind, int playerId, int tick) {
        buffer.writeFourCc(HEADER);
        buffer.writeI32(VERSION);
        buffer.writeU8(kind);
        buffer.writeI32(playerId);
        buffer.writeI32(tick);
    }

    /**
     * 写出带长度前缀的 UTF-8 字符串。
     *
     * @param out 写出器
     * @param value 字符串
     */
    private static void writeUtf8(LittleEndianOutput out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 65535) {
            throw new IllegalArgumentException("字符串过长，无法写入锁步帧: " + bytes.length);
        }
        out.writeU16(bytes.length);
        out.writeBytes(bytes);
    }

    /**
     * 读取带长度前缀的 UTF-8 字符串。
     *
     * @param in 读入器
     * @return 字符串
     */
    private static String readUtf8(LittleEndianInput in) {
        int length = in.readU16();
        return new String(in.readBytes(length), StandardCharsets.UTF_8);
    }
}
