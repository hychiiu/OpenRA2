package org.openra2.sim.pathfinding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.EntityView;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;

final class GridMovementStrategyTest {

    @Test
    void approachesTheFirstWaypointAndDropsItOnArrival() {
        GridMovementStrategy strategy = new GridMovementStrategy(Fixed16.fromRatio(1, 2));
        Path path = new Path(List.of(new CellRef(2, 1), new CellRef(3, 1)));
        MovementStrategy.MovementStep first =
                strategy.step(new StubEntity(Fixed16.ONE, Fixed16.ONE), path);
        assertEquals(Fixed16.fromRatio(3, 2), first.x());
        assertEquals(Fixed16.ONE, first.y());
        assertEquals(2, first.remaining().length());
        MovementStrategy.MovementStep second =
                strategy.step(new StubEntity(first.x(), first.y()), first.remaining());
        assertEquals(Fixed16.fromInt(2), second.x());
        assertEquals(1, second.remaining().length());
        assertEquals(new CellRef(3, 1), second.remaining().cells().get(0));
    }

    @Test
    void emptyPathLeavesTheEntityInPlace() {
        GridMovementStrategy strategy = new GridMovementStrategy(Fixed16.ONE);
        MovementStrategy.MovementStep step =
                strategy.step(new StubEntity(Fixed16.ONE, Fixed16.fromInt(2)), Path.empty());
        assertEquals(Fixed16.ONE, step.x());
        assertEquals(Fixed16.fromInt(2), step.y());
        assertTrue(step.remaining().isEmpty());
    }

    private record StubEntity(Fixed16 x, Fixed16 y) implements EntityView {

        @Override
        public int id() {
            return 1;
        }

        @Override
        public int ownerId() {
            return 0;
        }

        @Override
        public int typeId() {
            return 1;
        }

        @Override
        public Angle heading() {
            return Angle.ZERO;
        }

        @Override
        public int health() {
            return 10;
        }

        @Override
        public int maxHealth() {
            return 10;
        }

        @Override
        public boolean isAlive() {
            return true;
        }

        @Override
        public int occupiedCellX() {
            return x.toInt();
        }

        @Override
        public int occupiedCellY() {
            return y.toInt();
        }

        @Override
        public int footprintWidth() {
            return 1;
        }

        @Override
        public int footprintHeight() {
            return 1;
        }
    }
}
