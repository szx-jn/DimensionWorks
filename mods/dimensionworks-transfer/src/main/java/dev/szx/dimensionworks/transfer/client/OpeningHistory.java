package dev.szx.dimensionworks.transfer.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** 只在影片播完后写入。世界和服务器分开命名，绝不随网络包发送。 */
record OpeningHistory(Path file, String key) {
    static String serverKey(String host, int port) {
        return "服务器:" + host.toLowerCase(Locale.ROOT) + ":" + port;
    }

    static String worldKey(Path root) throws IOException {
        var world = root.toAbsolutePath().normalize();
        return "存档:" + world.getFileName() + ":" + Files.readAttributes(world, java.nio.file.attribute.BasicFileAttributes.class)
            .creationTime().toMillis();
    }

    private JsonObject read() throws IOException {
        if (Files.notExists(file)) return new JsonObject();
        try (var in = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    boolean watched() throws IOException {
        var value = read().get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() && value.getAsDouble() == 1;
    }

    void complete() throws IOException {
        var data = read();
        data.addProperty(key, 1);
        Files.createDirectories(file.getParent());
        var temp = Files.createTempFile(file.getParent(), "opening-", ".tmp");
        try {
            Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(data) + "\n");
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
