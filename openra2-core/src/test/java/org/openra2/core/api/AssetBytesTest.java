package org.openra2.core.api;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class AssetBytesTest {

    @Test
    void constructorCopiesInputAndRange() {
        byte[] source = {1, 2, 3, 4};
        AssetBytes all = new AssetBytes(source);
        AssetBytes slice = new AssetBytes(source, 1, 2);
        source[1] = 99;
        assertEquals(2, all.get(1));
        assertEquals(2, slice.get(0));
        assertEquals(3, slice.get(1));
        assertEquals(4, all.size());
        assertEquals(2, slice.size());
    }

    @Test
    void copyToAndToByteArrayDoNotExposeInternalBuffer() {
        AssetBytes bytes = new AssetBytes(new byte[] {5, 6, 7});
        byte[] copy = bytes.toByteArray();
        copy[0] = 0;
        assertEquals(5, bytes.get(0));
        byte[] destination = new byte[4];
        bytes.copyTo(destination, 1);
        assertArrayEquals(new byte[] {0, 5, 6, 7}, destination);
        assertNotSame(bytes.toByteArray(), bytes.toByteArray());
    }

    @Test
    void sliceCopiesOnlyTheRequestedRange() {
        byte[] source = {1, 2, 3, 4};
        AssetBytes all = new AssetBytes(source);
        AssetBytes slice = all.slice(1, 2);
        assertEquals(2, slice.size());
        assertEquals(2, slice.get(0));
        assertEquals(3, slice.get(1));
        byte[] copy = slice.toByteArray();
        copy[0] = 9;
        assertEquals(2, slice.get(0));
        assertThrows(IndexOutOfBoundsException.class, () -> all.slice(3, 2));
    }

    @Test
    void adoptDoesNotCopyButCallerMustNotMutateAfterward() {
        byte[] source = {8, 9};
        AssetBytes adopted = AssetBytes.adopt(source);
        assertEquals(8, adopted.get(0));
        assertEquals(2, adopted.size());
    }

    @Test
    void rejectsNullAndInvalidRanges() {
        assertThrows(NullPointerException.class, () -> new AssetBytes(null));
        assertThrows(IndexOutOfBoundsException.class, () -> new AssetBytes(new byte[] {1}, 0, 2));
        AssetBytes bytes = new AssetBytes(new byte[] {1, 2});
        assertThrows(IndexOutOfBoundsException.class, () -> bytes.get(2));
        assertThrows(IndexOutOfBoundsException.class, () -> bytes.copyTo(new byte[1], 0));
    }
}
