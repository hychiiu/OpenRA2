package org.openra2.renderer.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 一帧已经完成排序的不可变绘制计划。
 *
 * <p>地形图块先于精灵提交；同类内部按 {@code z}、再按排序用的深度 Y（不计高度抬升）、再按屏幕 X 升序排列，以保证稳定的画家算法顺序。本类型只保存绘制数据，不接触 GPU。
 *
 * @param terrain 已排序的地形绘制项，不得为 {@code null}
 * @param sprites 已排序的精灵绘制项，不得为 {@code null}
 */
public record DrawPlan(List<TerrainDraw> terrain, List<SpriteDraw> sprites) {

    private static final Comparator<TerrainDraw> TERRAIN_ORDER =
            Comparator.comparingInt(TerrainDraw::z)
                    .thenComparing(TerrainDraw::sortY)
                    .thenComparing(TerrainDraw::screenX);

    private static final Comparator<SpriteDraw> SPRITE_ORDER =
            Comparator.comparingInt(SpriteDraw::z)
                    .thenComparing(SpriteDraw::sortY)
                    .thenComparing(SpriteDraw::screenX);

    /**
     * 固化并校验绘制计划。传入列表会被复制并按既定比较器排序，调用方随后的修改不会影响本实例。
     *
     * @throws NullPointerException 若任一列表或其元素为 {@code null}
     */
    public DrawPlan {
        Objects.requireNonNull(terrain, "terrain");
        Objects.requireNonNull(sprites, "sprites");
        List<TerrainDraw> copiedTerrain = copyOfMutable(terrain, "terrain");
        copiedTerrain.sort(TERRAIN_ORDER);
        List<SpriteDraw> copiedSprites = copyOfMutable(sprites, "sprites");
        copiedSprites.sort(SPRITE_ORDER);
        terrain = Collections.unmodifiableList(copiedTerrain);
        sprites = Collections.unmodifiableList(copiedSprites);
    }

    /**
     * 创建一个空的可变构建器。
     *
     * @return 构建器，永不为 {@code null}
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 返回地形绘制项数量。
     *
     * @return 数量，恒为非负
     */
    public int terrainCount() {
        return terrain.size();
    }

    /**
     * 返回精灵绘制项数量。
     *
     * @return 数量，恒为非负
     */
    public int spriteCount() {
        return sprites.size();
    }

    /** 绘制计划构建器。提交时按固定比较器排序。 */
    public static final class Builder {

        private final List<TerrainDraw> terrain = new ArrayList<>();
        private final List<SpriteDraw> sprites = new ArrayList<>();

        /** 构造空构建器。 */
        public Builder() {}

        /**
         * 追加一条地形绘制项。
         *
         * @param draw 地形绘制项，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code draw} 为 {@code null}
         */
        public Builder addTerrain(TerrainDraw draw) {
            terrain.add(Objects.requireNonNull(draw, "draw"));
            return this;
        }

        /**
         * 追加一条精灵绘制项。
         *
         * @param draw 精灵绘制项，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code draw} 为 {@code null}
         */
        public Builder addSprite(SpriteDraw draw) {
            sprites.add(Objects.requireNonNull(draw, "draw"));
            return this;
        }

        /**
         * 按既定顺序排序并生成不可变绘制计划。
         *
         * @return 绘制计划，永不为 {@code null}
         */
        public DrawPlan build() {
            return new DrawPlan(terrain, sprites);
        }
    }

    /**
     * 复制列表并拒绝空元素。
     *
     * @param source 源列表
     * @param name 字段名，用于异常信息
     * @return 不可变副本
     * @param <E> 元素类型
     */
    private static <E> List<E> copyOfMutable(List<E> source, String name) {
        List<E> copy = new ArrayList<>(source.size());
        for (E element : source) {
            copy.add(Objects.requireNonNull(element, name + " element"));
        }
        return copy;
    }
}
