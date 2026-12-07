package org.openra2.sim.save;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.core.save.GameSave;
import org.openra2.core.save.SaveFormat;
import org.openra2.sim.save.BinaryGameSave.SavedJob;
import org.openra2.sim.save.BinaryGameSave.SavedPlacement;
import org.openra2.sim.save.BinaryGameSave.SavedProjectile;
import org.openra2.sim.save.BinaryGameSave.SavedUnit;

/**
 * OpenRA2 第 3 版显式小端二进制存档格式。第 1 版和第 2 版存档仍可读取：第 1 版视为无待放置队列，第 1/2 版单位载矿量视为 0。
 *
 * <p>全部多字节整数均为小端。布局如下（按写出顺序）：
 *
 * <ol>
 *   <li>{@code OR2S}：4 字节 ASCII 文件头。
 *   <li>{@code formatVersion}：int32，写出时为 {@link BinaryGameSave#VERSION}，读取时接受 {@link
 *       BinaryGameSave#LEGACY_VERSION}、{@link BinaryGameSave#VERSION_2} 与当前版本。
 *   <li>{@code tick}、{@code checksum}、{@code rngState0}、{@code rngState1}：各 int64。
 *   <li>{@code ticksPerSecond}：int32；{@code rulesFingerprint}、{@code randomSeed}：各 int64。
 *   <li>{@code startingResources}：int32。
 *   <li>地图标识：{@code AssetKind} 名称（uint16 长度 + UTF-8）以及逻辑名称（同样编码）。
 *   <li>{@code width}、{@code height}：int32；障碍数量 int32，随后成对写出障碍坐标。
 *   <li>地形标识：恰好 {@code width * height} 个 int32，行优先。
 *   <li>玩家数量 int32，随后每名玩家写出阵营、起始格 X/Y 与当前资源（各 int32）。
 *   <li>每名玩家的生产队列：任务数 int32，随后每项 {@code typeId}、{@code remainingTicks}、{@code cost}。
 *   <li>第 2 版起，每名玩家的待放置队列：项数 int32，随后每项 {@code typeId}。第 1 版没有本段。
 *   <li>单位数量 int32，随后每个单位按 {@link BinaryGameSave.SavedUnit} 字段顺序写出（定点用 raw int32，朝向用 brads
 *       int32，存活与攻击移动为 0/1 的 u8；第 3 版起末尾附加 {@code oreLoad} int32）。
 *   <li>弹道数量 int32，随后每个弹道的标识、玩家、武器、坐标 raw 与目标标识。
 *   <li>{@code nextUnitId}、{@code nextProjectileId}：int32。
 *   <li>迷雾：已探索位图与可见位图各 {@code playerCount * width * height} 字节。
 *   <li>{@code OR2E}：4 字节 ASCII 文件尾，用于发现截断。
 * </ol>
 *
 * <p>本格式不写入规则表本身；加载时必须提供指纹一致的 {@link org.openra2.core.api.Rules}。无法识别的文件头、版本、截断或损坏的文件尾都会以 {@link
 * IOException} 失败。
 */
public final class BinarySaveFormat implements SaveFormat {

    /** 文件头。 */
    public static final String HEADER = "OR2S";

    /** 文件尾。 */
    public static final String FOOTER = "OR2E";

    /** 构造格式编解码器。 */
    public BinarySaveFormat() {}

    @Override
    public void write(OutputStream out, GameSave save) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(save, "save");
        if (!(save instanceof BinaryGameSave binary)) {
            throw new IOException("本格式只能写出 BinaryGameSave，收到: " + save.getClass().getName());
        }
        LittleEndianOutput buffer = new LittleEndianOutput();
        buffer.writeFourCc(HEADER);
        buffer.writeI32(binary.formatVersion());
        buffer.writeI64(binary.tick());
        buffer.writeI64(binary.checksum());
        buffer.writeI64(binary.rngState0());
        buffer.writeI64(binary.rngState1());
        buffer.writeI32(binary.ticksPerSecond());
        buffer.writeI64(binary.rulesFingerprint());
        buffer.writeI64(binary.randomSeed());
        buffer.writeI32(binary.startingResources());
        writeUtf8(buffer, binary.mapId().kind().name());
        writeUtf8(buffer, binary.mapId().name());
        buffer.writeI32(binary.width());
        buffer.writeI32(binary.height());
        writeIntArray(buffer, binary.blockedXs());
        writeIntArray(buffer, binary.blockedYs());
        writeIntArray(buffer, binary.terrainIds());
        buffer.writeI32(binary.playerCount());
        int[] factions = binary.factionIds();
        int[] startXs = binary.startingCellXs();
        int[] startYs = binary.startingCellYs();
        int[] resources = binary.resources();
        for (int i = 0; i < binary.playerCount(); i++) {
            buffer.writeI32(factions[i]);
            buffer.writeI32(startXs[i]);
            buffer.writeI32(startYs[i]);
            buffer.writeI32(resources[i]);
        }
        for (int i = 0; i < binary.playerCount(); i++) {
            SavedJob[] jobs = binary.jobs(i);
            buffer.writeI32(jobs.length);
            for (int j = 0; j < jobs.length; j++) {
                buffer.writeI32(jobs[j].typeId());
                buffer.writeI32(jobs[j].remainingTicks());
                buffer.writeI32(jobs[j].cost());
            }
            SavedPlacement[] placements = binary.placements(i);
            buffer.writeI32(placements.length);
            for (int j = 0; j < placements.length; j++) {
                buffer.writeI32(placements[j].typeId());
            }
        }
        SavedUnit[] units = binary.units();
        buffer.writeI32(units.length);
        for (int i = 0; i < units.length; i++) {
            SavedUnit unit = units[i];
            buffer.writeI32(unit.id());
            buffer.writeI32(unit.ownerId());
            buffer.writeI32(unit.typeId());
            buffer.writeI32(unit.x().raw());
            buffer.writeI32(unit.y().raw());
            buffer.writeI32(unit.heading().toBrads());
            buffer.writeI32(unit.health());
            buffer.writeI32(unit.maxHealth());
            buffer.writeU8(unit.alive() ? 1 : 0);
            buffer.writeI32(unit.occupiedX());
            buffer.writeI32(unit.occupiedY());
            buffer.writeI32(unit.reservedX());
            buffer.writeI32(unit.reservedY());
            buffer.writeI32(unit.destX());
            buffer.writeI32(unit.destY());
            buffer.writeI32(unit.attackTargetId());
            buffer.writeU8(unit.attackMove() ? 1 : 0);
            buffer.writeI32(unit.weaponCooldown());
            buffer.writeI32(unit.oreLoad());
        }
        SavedProjectile[] projectiles = binary.projectiles();
        buffer.writeI32(projectiles.length);
        for (int i = 0; i < projectiles.length; i++) {
            SavedProjectile projectile = projectiles[i];
            buffer.writeI32(projectile.id());
            buffer.writeI32(projectile.ownerId());
            buffer.writeI32(projectile.weaponTypeId());
            buffer.writeI32(projectile.x().raw());
            buffer.writeI32(projectile.y().raw());
            buffer.writeI32(projectile.targetId());
        }
        buffer.writeI32(binary.nextUnitId());
        buffer.writeI32(binary.nextProjectileId());
        buffer.writeBytes(binary.fogExplored());
        buffer.writeBytes(binary.fogVisible());
        buffer.writeFourCc(FOOTER);
        out.write(buffer.toByteArray());
        out.flush();
    }

    @Override
    public GameSave read(InputStream in) throws IOException {
        Objects.requireNonNull(in, "in");
        byte[] bytes = in.readAllBytes();
        try {
            LittleEndianInput input = new LittleEndianInput(bytes);
            String header = input.readFourCc();
            if (!HEADER.equals(header)) {
                throw new IOException("无法识别的存档文件头: " + header);
            }
            int version = input.readI32();
            if (version != BinaryGameSave.VERSION
                    && version != BinaryGameSave.VERSION_2
                    && version != BinaryGameSave.LEGACY_VERSION) {
                throw new IOException("不支持的存档版本: " + version);
            }
            long tick = input.readI64();
            long checksum = input.readI64();
            long rng0 = input.readI64();
            long rng1 = input.readI64();
            int ticksPerSecond = input.readI32();
            long rulesFingerprint = input.readI64();
            long randomSeed = input.readI64();
            int startingResources = input.readI32();
            AssetKind mapKind = parseKind(readUtf8(input));
            String mapName = readUtf8(input);
            int width = input.readI32();
            int height = input.readI32();
            int[] blockedXs = readIntArray(input);
            int[] blockedYs = readIntArray(input);
            int[] terrainIds = readIntArray(input);
            int playerCount = input.readI32();
            if (playerCount < 1) {
                throw new IOException("玩家数量必须为正: " + playerCount);
            }
            int[] factions = new int[playerCount];
            int[] startXs = new int[playerCount];
            int[] startYs = new int[playerCount];
            int[] resources = new int[playerCount];
            for (int i = 0; i < playerCount; i++) {
                factions[i] = input.readI32();
                startXs[i] = input.readI32();
                startYs[i] = input.readI32();
                resources[i] = input.readI32();
            }
            SavedJob[][] jobs = new SavedJob[playerCount][];
            for (int i = 0; i < playerCount; i++) {
                int jobCount = input.readI32();
                if (jobCount < 0) {
                    throw new IOException("生产任务数量不能为负: " + jobCount);
                }
                jobs[i] = new SavedJob[jobCount];
                for (int j = 0; j < jobCount; j++) {
                    jobs[i][j] = new SavedJob(input.readI32(), input.readI32(), input.readI32());
                }
            }
            SavedPlacement[][] placements = new SavedPlacement[playerCount][];
            if (version >= BinaryGameSave.VERSION_2) {
                for (int i = 0; i < playerCount; i++) {
                    int readyCount = input.readI32();
                    if (readyCount < 0) {
                        throw new IOException("待放置数量为负: " + readyCount);
                    }
                    placements[i] = new SavedPlacement[readyCount];
                    for (int j = 0; j < readyCount; j++) {
                        placements[i][j] = new SavedPlacement(input.readI32());
                    }
                }
            } else {
                for (int i = 0; i < playerCount; i++) {
                    placements[i] = new SavedPlacement[0];
                }
            }
            int unitCount = input.readI32();
            if (unitCount < 0) {
                throw new IOException("单位数量不能为负: " + unitCount);
            }
            SavedUnit[] units = new SavedUnit[unitCount];
            for (int i = 0; i < unitCount; i++) {
                int unitId = input.readI32();
                int ownerId = input.readI32();
                int typeId = input.readI32();
                Fixed16 x = Fixed16.fromRaw(input.readI32());
                Fixed16 y = Fixed16.fromRaw(input.readI32());
                Angle heading = Angle.fromBrads(input.readI32());
                int health = input.readI32();
                int maxHealth = input.readI32();
                boolean alive = input.readU8() != 0;
                int occupiedX = input.readI32();
                int occupiedY = input.readI32();
                int reservedX = input.readI32();
                int reservedY = input.readI32();
                int destX = input.readI32();
                int destY = input.readI32();
                int attackTargetId = input.readI32();
                boolean attackMove = input.readU8() != 0;
                int weaponCooldown = input.readI32();
                int oreLoad = version >= BinaryGameSave.VERSION ? input.readI32() : 0;
                units[i] =
                        new SavedUnit(
                                unitId,
                                ownerId,
                                typeId,
                                x,
                                y,
                                heading,
                                health,
                                maxHealth,
                                alive,
                                occupiedX,
                                occupiedY,
                                reservedX,
                                reservedY,
                                destX,
                                destY,
                                attackTargetId,
                                attackMove,
                                weaponCooldown,
                                oreLoad);
            }
            int projectileCount = input.readI32();
            if (projectileCount < 0) {
                throw new IOException("弹道数量不能为负: " + projectileCount);
            }
            SavedProjectile[] projectiles = new SavedProjectile[projectileCount];
            for (int i = 0; i < projectileCount; i++) {
                projectiles[i] =
                        new SavedProjectile(
                                input.readI32(),
                                input.readI32(),
                                input.readI32(),
                                Fixed16.fromRaw(input.readI32()),
                                Fixed16.fromRaw(input.readI32()),
                                input.readI32());
            }
            int nextUnitId = input.readI32();
            int nextProjectileId = input.readI32();
            int fogSize = playerCount * width * height;
            if (fogSize < 0) {
                throw new IOException("迷雾位图长度溢出");
            }
            byte[] explored = input.readBytes(fogSize);
            byte[] visible = input.readBytes(fogSize);
            String footer = input.readFourCc();
            if (!FOOTER.equals(footer)) {
                throw new IOException("存档文件尾损坏或文件被截断: " + footer);
            }
            if (input.hasRemaining()) {
                throw new IOException("存档在文件尾之后仍有多余字节");
            }
            return new BinaryGameSave(
                    version,
                    tick,
                    checksum,
                    rng0,
                    rng1,
                    ticksPerSecond,
                    rulesFingerprint,
                    randomSeed,
                    startingResources,
                    AssetId.of(mapKind, mapName),
                    width,
                    height,
                    blockedXs,
                    blockedYs,
                    terrainIds,
                    factions,
                    startXs,
                    startYs,
                    resources,
                    jobs,
                    placements,
                    units,
                    projectiles,
                    nextUnitId,
                    nextProjectileId,
                    explored,
                    visible);
        } catch (IOException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new IOException("无法解析存档: " + exception.getMessage(), exception);
        }
    }

    /**
     * 写出带 uint16 长度前缀的 UTF-8 字符串。
     *
     * @param out 写出器
     * @param value 字符串
     */
    private static void writeUtf8(LittleEndianOutput out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 65535) {
            throw new IllegalArgumentException("字符串过长，无法写入存档: " + bytes.length);
        }
        out.writeU16(bytes.length);
        out.writeBytes(bytes);
    }

    /**
     * 读取带 uint16 长度前缀的 UTF-8 字符串。
     *
     * @param in 读入器
     * @return 字符串
     */
    private static String readUtf8(LittleEndianInput in) {
        int length = in.readU16();
        byte[] bytes = in.readBytes(length);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /**
     * 写出「长度 + 元素」形式的 int32 数组。
     *
     * @param out 写出器
     * @param values 数组
     */
    private static void writeIntArray(LittleEndianOutput out, int[] values) {
        out.writeI32(values.length);
        for (int i = 0; i < values.length; i++) {
            out.writeI32(values[i]);
        }
    }

    /**
     * 读取「长度 + 元素」形式的 int32 数组。
     *
     * @param in 读入器
     * @return 数组
     */
    private static int[] readIntArray(LittleEndianInput in) {
        int length = in.readI32();
        if (length < 0) {
            throw new IllegalArgumentException("数组长度不能为负: " + length);
        }
        int[] values = new int[length];
        for (int i = 0; i < length; i++) {
            values[i] = in.readI32();
        }
        return values;
    }

    /**
     * 把存档中的种类名称解析为枚举。
     *
     * @param name 名称
     * @return 种类
     */
    private static AssetKind parseKind(String name) {
        try {
            return AssetKind.valueOf(name);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("未知资源种类: " + name, exception);
        }
    }
}
