package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 一块由地形单元格和精灵放置组成的等距场景描述。
 *
 * @param cells 地形放置，不得为 {@code null}
 * @param sprites 精灵放置，不得为 {@code null}
 */
public record IsoScene(List<CellPlacement> cells, List<SpritePlacement> sprites) {

    /**
     * 复制并校验场景。
     *
     * @throws NullPointerException 若任一列表或其元素为 {@code null}
     */
    public IsoScene {
        Objects.requireNonNull(cells, "cells");
        Objects.requireNonNull(sprites, "sprites");
        cells = copy(cells, "cells");
        sprites = copy(sprites, "sprites");
    }

    /**
     * 创建一个空的构建器。
     *
     * @return 构建器，永不为 {@code null}
     */
    public static Builder builder() {
        return new Builder();
    }

    /** 等距场景构建器。 */
    public static final class Builder {

        private final List<CellPlacement> cells = new ArrayList<>();
        private final List<SpritePlacement> sprites = new ArrayList<>();

        /** 构造空构建器。 */
        public Builder() {}

        /**
         * 追加一个地形单元格。
         *
         * @param cell 放置，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code cell} 为 {@code null}
         */
        public Builder addCell(CellPlacement cell) {
            cells.add(Objects.requireNonNull(cell, "cell"));
            return this;
        }

        /**
         * 追加一个精灵。
         *
         * @param sprite 放置，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code sprite} 为 {@code null}
         */
        public Builder addSprite(SpritePlacement sprite) {
            sprites.add(Objects.requireNonNull(sprite, "sprite"));
            return this;
        }

        /**
         * 生成不可变场景。
         *
         * @return 场景，永不为 {@code null}
         */
        public IsoScene build() {
            return new IsoScene(cells, sprites);
        }
    }

    /**
     * 复制列表并拒绝空元素。
     *
     * @param source 源列表
     * @param name 字段名
     * @param <E> 元素类型
     * @return 不可变副本
     */
    private static <E> List<E> copy(List<E> source, String name) {
        List<E> copy = new ArrayList<>(source.size());
        for (E element : source) {
            copy.add(Objects.requireNonNull(element, name + " element"));
        }
        return Collections.unmodifiableList(copy);
    }
}
