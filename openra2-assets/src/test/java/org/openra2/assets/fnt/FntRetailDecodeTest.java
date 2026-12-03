package org.openra2.assets.fnt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class FntRetailDecodeTest {

    @Test
    void decodesOfficialCacheFontsWithoutStoringGlyphPixels() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版字体校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        FntFile met =
                FntFile.parse(
                        AssetId.of(AssetKind.FNT, "12metfnt.fnt"),
                        library.require("12metfnt.fnt").bytes());
        assertTrue(met.characterCount() > 'Z');
        assertTrue(met.hasGlyph('0'));
        assertTrue(met.hasGlyph('A'));
        assertTrue(looksLikeZero(met, '0'));
        assertTrue(looksLikeLetterA(met, 'A'));

        FntFile grad =
                FntFile.parse(
                        AssetId.of(AssetKind.FNT, "grad6fnt.fnt"),
                        library.require("grad6fnt.fnt").bytes());
        assertTrue(grad.hasGlyph('0'));
        assertTrue(looksLikeZero(grad, '0'));
        assertEquals("cache.mix", library.require("12metfnt.fnt").archiveName());
        assertEquals("cache.mix", library.require("grad6fnt.fnt").archiveName());
    }

    /**
     * 用结构特征判断 '0'：上下有墨，中间有空洞。不把原版像素写入仓库。
     *
     * @param font 字体
     * @param code 字符
     * @return 若像 '0' 返回 {@code true}
     */
    private static boolean looksLikeZero(FntFile font, int code) {
        FntGlyph glyph = font.glyph(code).orElseThrow();
        if (glyph.width() < 5 || glyph.height() < 6) {
            return false;
        }
        return rowHasInk(glyph, 0)
                && rowHasInk(glyph, glyph.height() - 1)
                && sideHasInk(glyph, true)
                && sideHasInk(glyph, false)
                && hasInteriorHole(glyph);
    }

    /**
     * 用结构特征判断 'A'：顶部有墨，中部横划比更上一行更密。
     *
     * @param font 字体
     * @param code 字符
     * @return 若像 'A' 返回 {@code true}
     */
    private static boolean looksLikeLetterA(FntFile font, int code) {
        FntGlyph glyph = font.glyph(code).orElseThrow();
        if (glyph.width() < 5 || glyph.height() < 6) {
            return false;
        }
        return rowHasInk(glyph, 0)
                && hasUpperFork(glyph)
                && columnHasInk(glyph, 0)
                && columnHasInk(glyph, glyph.width() - 1);
    }

    private static boolean hasInteriorHole(FntGlyph glyph) {
        for (int row = 1; row < glyph.height() - 1; row++) {
            for (int column = 1; column < glyph.width() - 1; column++) {
                if (glyph.colorIndex(column, row) == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasUpperFork(FntGlyph glyph) {
        int mid = glyph.width() / 2;
        int limit = glyph.height() / 2;
        for (int row = 1; row <= limit; row++) {
            if (glyph.colorIndex(0, row) != 0
                    && glyph.colorIndex(glyph.width() - 1, row) != 0
                    && glyph.colorIndex(mid, row) == 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean rowHasInk(FntGlyph glyph, int row) {
        return inkCount(glyph, row) > 0;
    }

    private static boolean sideHasInk(FntGlyph glyph, boolean left) {
        int third = glyph.width() / 3;
        if (third < 1) {
            third = 1;
        }
        int start = left ? 0 : glyph.width() - third;
        int end = left ? third : glyph.width();
        for (int column = start; column < end; column++) {
            if (columnHasInk(glyph, column)) {
                return true;
            }
        }
        return false;
    }

    private static boolean columnHasInk(FntGlyph glyph, int column) {
        for (int row = 0; row < glyph.height(); row++) {
            if (glyph.colorIndex(column, row) != 0) {
                return true;
            }
        }
        return false;
    }

    private static int inkCount(FntGlyph glyph, int row) {
        int count = 0;
        for (int column = 0; column < glyph.width(); column++) {
            if (glyph.colorIndex(column, row) != 0) {
                count++;
            }
        }
        return count;
    }
}
