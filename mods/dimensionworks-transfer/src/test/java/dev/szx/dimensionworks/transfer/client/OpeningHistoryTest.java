package dev.szx.dimensionworks.transfer.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class OpeningHistoryTest {
    @Test void onlyFinishedScenesAreRememberedAndOnlyForThatWorld(@TempDir Path dir) throws IOException {
        var file = dir.resolve("dimensionworks/opening.json");
        var world = new OpeningHistory(file, OpeningHistory.worldKey(dir));
        var remote = new OpeningHistory(file, OpeningHistory.serverKey("LOCALHOST", 25565));
        assertFalse(world.watched());
        assertFalse(Files.exists(file));
        world.complete();
        assertTrue(world.watched());
        assertFalse(remote.watched());
        remote.complete();
        assertTrue(new OpeningHistory(file, OpeningHistory.serverKey("localhost", 25565)).watched());
        assertFalse(new OpeningHistory(file, OpeningHistory.serverKey("localhost", 25566)).watched());
        assertTrue(world.watched());
        Files.writeString(file, "{\"测试\": 0}");
        assertFalse(new OpeningHistory(file, "测试").watched());
    }
}
