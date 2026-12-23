package com.tudysmp.tudysell.storage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SqliteStorageProvider implements StorageProvider {

    private final SqliteDatabase database;

    public SqliteStorageProvider(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public CompletableFuture<Void> init() {
        return database.run(conn -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS tudysell_history (
                            id            INTEGER PRIMARY KEY AUTOINCREMENT,
                            player_uuid   TEXT NOT NULL,
                            player_name   TEXT NOT NULL,
                            icon_material TEXT NOT NULL,
                            total_items   INTEGER NOT NULL,
                            total_earned  REAL NOT NULL,
                            summary       TEXT NOT NULL,
                            sold_at       INTEGER NOT NULL
                        )""");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tudysell_uuid ON tudysell_history(player_uuid, sold_at DESC)");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_tudysell_name ON tudysell_history(player_name COLLATE NOCASE, sold_at DESC)");
            }
        });
    }

    @Override
    public CompletableFuture<Long> insertSale(
            UUID playerId,
            String playerName,
            String iconMaterial,
            int totalItems,
            double totalEarned,
            String summary,
            long soldAt
    ) {
        return database.supply(conn -> {
            String sql = """
                    INSERT INTO tudysell_history (player_uuid, player_name, icon_material, total_items, total_earned, summary, sold_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""";
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, playerId.toString());
                ps.setString(2, playerName);
                ps.setString(3, iconMaterial);
                ps.setInt(4, totalItems);
                ps.setDouble(5, totalEarned);
                ps.setString(6, summary);
                ps.setLong(7, soldAt);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    return keys.next() ? keys.getLong(1) : -1L;
                }
            }
        });
    }

    @Override
    public CompletableFuture<List<SaleRecord>> loadHistoryByUuid(UUID playerId, int limit) {
        return database.supply(conn -> {
            List<SaleRecord> list = new ArrayList<>();
            String sql = """
                    SELECT id, player_uuid, player_name, icon_material, total_items, total_earned, summary, sold_at
                    FROM tudysell_history
                    WHERE player_uuid = ?
                    ORDER BY sold_at DESC
                    LIMIT ?""";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, playerId.toString());
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapRow(rs));
                    }
                }
            }
            return list;
        });
    }

    @Override
    public CompletableFuture<List<SaleRecord>> loadHistoryByName(String playerName, int limit) {
        return database.supply(conn -> {
            List<SaleRecord> list = new ArrayList<>();
            String sql = """
                    SELECT id, player_uuid, player_name, icon_material, total_items, total_earned, summary, sold_at
                    FROM tudysell_history
                    WHERE LOWER(player_name) = LOWER(?)
                    ORDER BY sold_at DESC
                    LIMIT ?""";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, playerName);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapRow(rs));
                    }
                }
            }
            return list;
        });
    }

    private SaleRecord mapRow(ResultSet rs) throws java.sql.SQLException {
        return new SaleRecord(
                rs.getLong("id"),
                UUID.fromString(rs.getString("player_uuid")),
                rs.getString("player_name"),
                rs.getString("icon_material"),
                rs.getInt("total_items"),
                rs.getDouble("total_earned"),
                rs.getString("summary"),
                rs.getLong("sold_at")
        );
    }

    @Override
    public void shutdown() {
        database.close();
    }
}
