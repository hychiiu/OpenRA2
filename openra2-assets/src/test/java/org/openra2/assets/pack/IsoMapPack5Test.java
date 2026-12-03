package org.openra2.assets.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

final class IsoMapPack5Test {

    @Test
    void decodesOneSyntheticCellFromNumberedBase64() {
        byte[] record = new byte[11];
        record[0] = 89;
        record[2] = 1;
        record[4] = 13;
        record[8] = 2;
        record[9] = 3;
        byte[] lzo = encodeLiterals(record);
        byte[] packed = new byte[4 + lzo.length];
        packed[0] = (byte) lzo.length;
        packed[2] = 11;
        System.arraycopy(lzo, 0, packed, 4, lzo.length);
        String b64 = Base64.getEncoder().encodeToString(packed);
        int mid = Math.max(1, b64.length() / 2);
        List<IsoMapCell> cells =
                IsoMapPack5.decode(
                        new int[] {2, 1}, new String[] {b64.substring(mid), b64.substring(0, mid)});
        assertEquals(1, cells.size());
        IsoMapCell cell = cells.get(0);
        assertEquals(89, cell.isoX());
        assertEquals(1, cell.isoY());
        assertEquals(13, cell.tileNumber());
        assertEquals(2, cell.subTile());
        assertEquals(3, cell.height());
    }

    /**
     * 用字面量流包装不超过 238 字节的数据。
     *
     * @param data 原始字节
     * @return LZO1X 压缩字节
     */
    private static byte[] encodeLiterals(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(17 + data.length);
        out.write(data, 0, data.length);
        out.write(0x11);
        out.write(0);
        out.write(0);
        return out.toByteArray();
    }
}
