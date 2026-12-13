package vn.wildcard;

import com.google.gson.Gson;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/** Cấu hình (config/wildcard.properties) và dữ liệu người chơi (trong thư mục thế giới). */
final class Storage {
    static final class Saved {
        String owned = "";
        String offer = "";
        int next;
        int choose;
        int rerolls;
        int stage;
        Map<String, Long> hero = new HashMap<>();
    }

    static final Properties CONFIG = new Properties();

    static void loadConfig() {
        Path file = FMLPaths.CONFIGDIR.get().resolve("wildcard.properties");
        try {
            if (!Files.exists(file)) Files.writeString(file, String.join("\n",
                    "interval-seconds=300", "choose-seconds=30", "rerolls=3",
                    "protect-while-choosing=true", "hidden-chance=0.15", "reset-on-death=false",
                    "weight.COMMON=50", "weight.UNCOMMON=28", "weight.RARE=14",
                    "weight.EPIC=6", "weight.LEGENDARY=2", ""));
            try (var in = Files.newBufferedReader(file)) { CONFIG.load(in); }
        } catch (IOException e) {
            throw new IllegalStateException("Không đọc được " + file, e);
        }
    }

    static double number(String key, double fallback) {
        try { return Double.parseDouble(CONFIG.getProperty(key, "").trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    static boolean flag(String key, boolean fallback) {
        return Boolean.parseBoolean(CONFIG.getProperty(key, String.valueOf(fallback)).trim());
    }

    private static Path dataFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("wildcard-team.json");
    }

    static Saved read(MinecraftServer server) {
        Path file = dataFile(server);
        if (!Files.exists(file)) return null;
        try { return new Gson().fromJson(Files.readString(file), Saved.class); }
        catch (IOException e) { throw new IllegalStateException("Không đọc được " + file, e); }
    }

    static void write(MinecraftServer server, Saved data) {
        try { Files.writeString(dataFile(server), new Gson().toJson(data)); }
        catch (IOException e) { e.printStackTrace(); }
    }
}
