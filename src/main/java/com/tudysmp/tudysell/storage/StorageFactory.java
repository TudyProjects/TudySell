package com.tudysmp.tudysell.storage;

import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Path;
import java.util.Locale;

public final class StorageFactory {

    private StorageFactory() {}

    public static StorageProvider create(JavaPlugin plugin, String defaultFile) {
        String type = plugin.getConfig().getString("storage.type", "sqlite").trim().toLowerCase(Locale.ROOT);
        String file = plugin.getConfig().getString("storage.file", defaultFile).trim();
        if (!"sqlite".equals(type)) {
            plugin.getLogger().warning("Desteklenmeyen storage.type '" + type + "', sqlite kullanılıyor.");
        }
        Path dbPath = plugin.getDataPath().resolve(file);
        return new SqliteStorageProvider(new SqliteDatabase(plugin, dbPath));
    }
}
