package org.openra2.tools.inspect;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.renderer.api.Camera;

/**
 * 按原版 {@code BuildingClass::Start_Damage_Fires} 计算损坏建筑上的火焰类型、开关和屏幕偏移。
 *
 * <p>火焰动画来自 {@code [AudioVisual] DamageFireTypes}（缺省 {@code FIRE01,FIRE02,FIRE03}）。整座建筑共用一个起始下标，再沿
 * {@code DamageFireOffset*} 轮转。官方渲染器在未固定随机时用共享种子掷这个下标；比较图需要对齐像素时取起始下标 0，等同 ccmaps-net {@code
 * --pin-random} 的第一选项，也是随机序列恰好掷出 0 时的结果。
 */
public final class OfficialDamageFires {

    /** 规则未写 {@code DamageFireTypes} 时的缺省名单。 */
    public static final List<String> DEFAULT_FIRE_TYPES = List.of("FIRE01", "FIRE02", "FIRE03");

    /** 官方战术坐标逆矩阵 X 分量，位型与 ccmaps-net {@code TacticalInvX}（{@code 0x408888CE}，约 4.2667）相同。 */
    public static final float TACTICAL_INV_X = Float.intBitsToFloat(0x408888CE);

    /** 官方战术坐标逆矩阵 Y 分量，位型 {@code 0x410888CE}，约 8.5334。 */
    public static final float TACTICAL_INV_Y = Float.intBitsToFloat(0x410888CE);

    /** 禁止实例化。 */
    private OfficialDamageFires() {}

    /** 一个火焰锚点：艺术节声明的像素对，以及换算到单元格顶点之后的屏幕偏移。 */
    public static final class Offset {
        private final int artX;
        private final int artY;

        /**
         * 保存一处艺术节声明的火焰偏移。屏幕位置必须带上建筑所在等距格再算，因为官方整数除法不能先把单元格项消掉。
         *
         * @param artX 艺术节 X
         * @param artY 艺术节 Y
         */
        public Offset(int artX, int artY) {
            this.artX = artX;
            this.artY = artY;
        }

        /**
         * 返回艺术节声明的水平偏移。
         *
         * @return 水平像素偏移
         */
        public int artX() {
            return artX;
        }

        /**
         * 返回艺术节声明的垂直偏移。
         *
         * @return 垂直像素偏移
         */
        public int artY() {
            return artY;
        }
    }

    /**
     * 判断这座建筑是否应该冒火。废墟不算；可驻守建筑以 {@code ConditionRed} 为门槛，其余以 {@code ConditionYellow} 为门槛。
     *
     * @param health 当前生命，0–256
     * @param rubble 是否已画成废墟
     * @param occupied 规则 {@code CanBeOccupied}
     * @param yellow {@code ConditionYellow} 生命阈值
     * @param red {@code ConditionRed} 生命阈值
     * @return 若应画火焰返回 {@code true}
     */
    public static boolean isOnFire(
            int health, boolean rubble, boolean occupied, int yellow, int red) {
        if (rubble) {
            return false;
        }
        int threshold = occupied ? red : yellow;
        return health <= threshold;
    }

    /**
     * 读取 {@code DamageFireTypes}。
     *
     * @param rules 规则，可为 {@code null}
     * @return 动画逻辑名，永不为空
     */
    public static List<String> fireTypeNames(IniDocument rules) {
        if (rules != null) {
            Optional<IniSection> section = rules.section("AudioVisual");
            if (section.isPresent()) {
                String raw = section.get().get("DamageFireTypes").orElse("").strip();
                if (!raw.isEmpty()) {
                    String[] parts = splitCommaOrDot(raw);
                    List<String> names = new ArrayList<>();
                    for (int i = 0; i < parts.length; i++) {
                        String name = parts[i].strip();
                        if (!name.isEmpty()) {
                            names.add(name);
                        }
                    }
                    if (!names.isEmpty()) {
                        return List.copyOf(names);
                    }
                }
            }
        }
        return DEFAULT_FIRE_TYPES;
    }

    /**
     * 第 {@code index} 处火焰使用的动画名，从起始下标轮转。
     *
     * @param fireTypes 类型名单，不得为 {@code null} 或空
     * @param startIndex 整座建筑共用的起始下标
     * @param offsetIndex 第几个 {@code DamageFireOffset}
     * @return 逻辑名，永不为 {@code null}
     * @throws IllegalArgumentException 若名单为空
     */
    public static String fireTypeAt(List<String> fireTypes, int startIndex, int offsetIndex) {
        Objects.requireNonNull(fireTypes, "fireTypes");
        if (fireTypes.isEmpty()) {
            throw new IllegalArgumentException("火焰类型名单不能为空");
        }
        int size = fireTypes.size();
        int index = Math.floorMod(startIndex + offsetIndex, size);
        return fireTypes.get(index);
    }

    /**
     * 在火焰动画循环区间里取一帧，供静态比较图使用。
     *
     * <p>官方 {@code LoopFrameDecider} 在 {@code [min(LoopStart,LoopEnd), max(LoopStart,LoopEnd))}
     * 上均匀随机；{@code --pin-random} 取区间第一帧。FIRE01/FIRE02 的艺术节通常不写 {@code LoopEnd}，若按 ccmaps 把缺省当成
     * 1，区间会收成 {@code [0,1)}，永远停在只有几像素的火星，对照未钉死（或按 {@code SimulateAnimStage} 把缺省 {@code LoopEnd}
     * 收成主体帧数）的官方图就会看起来像没着火。比较图需要确定且可见的火焰，因此：未写或非正的 {@code LoopEnd} 按 {@code SimulateAnimStage} 退回
     * {@code End}，再退回主体帧数；然后取区间中点，等同随机恰好掷到中点。写了 {@code Shadow=yes} 时只在前半段（主体）里取帧。结果钳在主体帧范围内。
     *
     * @param fireArt 火焰艺术节，可为 {@code null}
     * @param frameCount SHP 帧数
     * @return 帧号，永不为负
     */
    public static int loopFrame(IniSection fireArt, int frameCount) {
        int loopStart = 0;
        int loopEnd = 0;
        int end = 0;
        boolean shadow = false;
        if (fireArt != null) {
            loopStart = fireArt.getInt("LoopStart", 0);
            loopEnd = fireArt.getInt("LoopEnd", 0);
            end = fireArt.getInt("End", 0);
            String flag = fireArt.get("Shadow").orElse("").strip();
            shadow =
                    "yes".equalsIgnoreCase(flag)
                            || "true".equalsIgnoreCase(flag)
                            || "1".equals(flag);
        }
        int bodyFrames = frameCount;
        if (shadow && frameCount >= 2 && (frameCount & 1) == 0) {
            bodyFrames = frameCount / 2;
        }
        if (bodyFrames <= 0) {
            return 0;
        }
        if (end <= 0) {
            end = bodyFrames;
        }
        if (loopEnd <= 0) {
            loopEnd = end;
        }
        int lo = Math.min(loopStart, loopEnd);
        int span = Math.abs(loopEnd - loopStart);
        int frame = span <= 0 ? lo : lo + span / 2;
        if (frame < 0) {
            return 0;
        }
        if (frame >= bodyFrames) {
            return bodyFrames - 1;
        }
        return frame;
    }

    /**
     * 读取艺术节里连续的 {@code DamageFireOffset0}、{@code DamageFireOffset1}…，直到缺项为止。
     *
     * @param art 建筑艺术节，可为 {@code null}
     * @return 偏移列表，永不为 {@code null}
     */
    public static List<Offset> offsets(IniSection art) {
        if (art == null) {
            return List.of();
        }
        List<Offset> offsets = new ArrayList<>();
        for (int index = 0; ; index++) {
            String raw = art.get("DamageFireOffset" + index).orElse("").strip();
            if (raw.isEmpty()) {
                break;
            }
            int[] pair = parsePair(raw);
            if (pair == null) {
                break;
            }
            offsets.add(new Offset(pair[0], pair[1]));
        }
        return List.copyOf(offsets);
    }

    /**
     * 把艺术节像素对换成相对单元格顶点的屏幕偏移，对齐 {@code BuildingDrawable.DamageFireOffset}。
     *
     * <p>官方先把像素对经战术逆矩阵变成 lepton（double 乘加后收成 float，再 {@code _ftol} 截断），加到建筑所在等距格 {@code (cellX,
     * cellY)} 的中心 lepton 上，再按整数除法做 {@code CoordsToClient}，最后减去该格顶点的屏幕坐标。整数除法不能先把单元格项消掉，否则会偏 1
     * 像素；{@code cellX}/{@code cellY} 必须是地图里的等距坐标（ccmaps-net 的 {@code Tile.Rx}/{@code
     * Tile.Ry}），不是绘制用的 world 坐标。
     *
     * @param cellX 建筑所在等距格 X
     * @param cellY 建筑所在等距格 Y
     * @param dfoX 艺术节 X
     * @param dfoY 艺术节 Y
     * @return {@code {screenX, screenY}}，相对单元格顶点，尚未加上 {@code TileWidth/2}
     */
    public static int[] screenOffset(int cellX, int cellY, int dfoX, int dfoY) {
        int halfW = Camera.CLASSIC_TILE_WIDTH / 2;
        int halfH = Camera.CLASSIC_TILE_HEIGHT / 2;
        int dx = (int) (float) ((double) TACTICAL_INV_X * dfoX + (double) TACTICAL_INV_Y * dfoY);
        int dy = (int) (float) (-(double) TACTICAL_INV_X * dfoX + (double) TACTICAL_INV_Y * dfoY);
        int fx = cellX * 256 + dx;
        int fy = cellY * 256 + dy;
        int px = halfW * (fx - fy) / 256;
        int py = halfH * (fx + fy) / 256;
        return new int[] {px - halfW * (cellX - cellY), py - halfH * (cellX + cellY)};
    }

    /**
     * 火焰精灵在本渲染器里应加到单元格顶点上的屏幕偏移。
     *
     * <p>官方 {@code Props.Offset} 在 {@code DamageFireOffset} 之外再加 {@code (TileWidth/2,
     * YDrawOffset)}，因为 {@code ShpRenderer} 从单元格顶点把 SHP 画布中心对过去。我们的 {@code IsoSceneBuilder}
     * 也是把画布中心对到单元格顶点，因此这里要加上同一半格宽度；{@code YDrawOffset} 由调用方在读完火焰艺术节之后再加到 Y 上。
     *
     * @param cellX 建筑所在等距格 X
     * @param cellY 建筑所在等距格 Y
     * @param dfoX 艺术节 X
     * @param dfoY 艺术节 Y
     * @return {@code {screenX, screenY}}，可直接写入 {@link org.openra2.renderer.scene.SpritePlacement}
     */
    public static int[] placementOffset(int cellX, int cellY, int dfoX, int dfoY) {
        int[] offset = screenOffset(cellX, cellY, dfoX, dfoY);
        return new int[] {offset[0] + Camera.CLASSIC_TILE_WIDTH / 2, offset[1]};
    }

    /**
     * 计算火焰的 {@code ZAdjust}，供注释与测试对照；本渲染器没有亚层 z，只用来核对手工公式。
     *
     * @param dfoY 艺术节 Y
     * @param foundationWidth 占地宽
     * @param foundationHeight 占地高
     * @return 官方 ZAdjust（通常为负，让火焰画在主体前面）
     */
    public static int zAdjust(int dfoY, int foundationWidth, int foundationHeight) {
        int halfH = Camera.CLASSIC_TILE_HEIGHT / 2;
        return Math.min(0, (((dfoY - (foundationWidth + foundationHeight) * halfH) * 3) >> 1) - 10);
    }

    /**
     * 解析 {@code Foundation=WxH}。
     *
     * @param raw 文本，可为 {@code null}
     * @return {@code {width, height}}，缺省 1×1
     */
    public static int[] parseFoundation(String raw) {
        if (raw == null || raw.isBlank()) {
            return new int[] {1, 1};
        }
        String normalized = raw.strip().toLowerCase(Locale.ROOT).replace(',', 'x');
        String[] parts = normalized.split("x", -1);
        if (parts.length < 2) {
            return new int[] {1, 1};
        }
        try {
            int width = Integer.parseInt(parts[0].strip());
            int height = Integer.parseInt(parts[1].strip());
            if (width <= 0 || height <= 0) {
                return new int[] {1, 1};
            }
            return new int[] {width, height};
        } catch (NumberFormatException ex) {
            return new int[] {1, 1};
        }
    }

    private static String[] splitCommaOrDot(String raw) {
        java.util.ArrayList<String> parts = new java.util.ArrayList<>();
        int start = 0;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == ',' || ch == '.') {
                parts.add(raw.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(raw.substring(start));
        return parts.toArray(new String[0]);
    }

    private static int[] parsePair(String raw) {
        String[] parts = splitCommaOrDot(raw);
        List<String> numbers = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].strip();
            if (!part.isEmpty()) {
                numbers.add(part);
            }
        }
        if (numbers.size() < 2) {
            return null;
        }
        try {
            return new int[] {Integer.parseInt(numbers.get(0)), Integer.parseInt(numbers.get(1))};
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
