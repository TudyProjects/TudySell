package com.tudysmp.tudysell.storage;

import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class SqliteDatabase {

    @FunctionalInterface
    public interface SqlConsumer {
        void accept(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    private final JavaPlugin plugin;
    private final Path dbPath;
    private final ExecutorService executor;
    private Connection connection;

    public SqliteDatabase(JavaPlugin plugin, Path dbPath) {
        this.plugin = plugin;
        this.dbPath = dbPath;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "tudysell-sqlite");
            t.setDaemon(true);
            return t;
        });
    }

    private synchronized Connection getConnection() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            return connection;
        }
        try {
            Path parent = dbPath.getParent();
            if (parent != null) Files.createDirectories(parent);
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode = WAL;");
                st.execute("PRAGMA synchronous = NORMAL;");
                st.execute("PRAGMA busy_timeout = 5000;");
            }
            return connection;
        } catch (Exception e) {
            throw new SQLException("SQLite bağlantısı kurulamadı: " + dbPath, e);
        }
    }

    public CompletableFuture<Void> run(SqlConsumer task) {
        return CompletableFuture.runAsync(() -> {
            try {
                task.accept(getConnection());
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "SQLite yazma hatası", e);
            }
        }, executor);
    }

    public <T> CompletableFuture<T> supply(SqlFunction<T> task) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return task.apply(getConnection());
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "SQLite sorgu hatası", e);
                throw new RuntimeException(e);
            }
        }, executor);
    }

    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        synchronized (this) {
            if (connection != null) {
                try { connection.close(); } catch (SQLException ignored) {}
            }
        }
    }
}
