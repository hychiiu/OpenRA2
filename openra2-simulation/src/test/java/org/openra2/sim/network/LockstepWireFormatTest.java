package org.openra2.sim.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.scenario.ScenarioCommands;

final class LockstepWireFormatTest {

    @Test
    void commandAndChecksumFramesRoundTrip() throws IOException {
        LockstepWireFormat format = new LockstepWireFormat();
        CommandBatch batch = CommandBatch.of(3, List.of(ScenarioCommands.move(3, 0, 1, 4, 5)));
        ByteArrayOutputStream commandsOut = new ByteArrayOutputStream();
        format.writeCommands(commandsOut, 0, batch);
        LockstepWireMessage commands =
                format.read(new ByteArrayInputStream(commandsOut.toByteArray()));
        assertTrue(commands.isCommands());
        assertEquals(0, commands.playerId());
        assertEquals(3, commands.tick());
        assertEquals(1, commands.commands().size());
        assertEquals(4, commands.commands().commands().get(0).cellX());

        ByteArrayOutputStream checksumOut = new ByteArrayOutputStream();
        format.writeChecksum(checksumOut, 1, 7, 0xABCDL);
        LockstepWireMessage checksum =
                format.read(new ByteArrayInputStream(checksumOut.toByteArray()));
        assertEquals(LockstepWireFormat.KIND_CHECKSUM, checksum.kind());
        assertEquals(1, checksum.playerId());
        assertEquals(7, checksum.tick());
        assertEquals(0xABCDL, checksum.checksum());
    }

    @Test
    void unrecognizedHeaderFails() {
        LockstepWireFormat format = new LockstepWireFormat();
        byte[] bytes = "XXXX".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        IOException exception =
                assertThrows(IOException.class, () -> format.read(new ByteArrayInputStream(bytes)));
        assertTrue(exception.getMessage().contains("无法识别的锁步帧头"));
    }
}
