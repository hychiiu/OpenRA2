package org.openra2.sim.pathfinding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class PathTest {

    @Test
    void emptyPathHasZeroLength() {
        assertTrue(Path.empty().isEmpty());
        assertEquals(0, Path.empty().length());
    }

    @Test
    void cellsAreCopiedAndUnmodifiable() {
        CellRef start = new CellRef(1, 2);
        ArrayList<CellRef> source = new ArrayList<>();
        source.add(start);
        Path path = new Path(source);
        source.add(new CellRef(3, 4));
        assertEquals(1, path.length());
        assertEquals(List.of(start), path.cells());
        assertThrows(
                UnsupportedOperationException.class, () -> path.cells().add(new CellRef(0, 0)));
        assertThrows(NullPointerException.class, () -> new Path(null));
    }

    @Test
    void cellRefOrdersByXThenY() {
        assertTrue(new CellRef(1, 5).compareTo(new CellRef(2, 0)) < 0);
        assertTrue(new CellRef(1, 5).compareTo(new CellRef(1, 6)) < 0);
        assertEquals(0, new CellRef(4, 4).compareTo(new CellRef(4, 4)));
    }

    @Test
    void pathQueryRejectsNullCells() {
        assertThrows(NullPointerException.class, () -> new PathQuery(null, new CellRef(0, 0), 1));
    }
}
