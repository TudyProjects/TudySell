package com.tudysmp.tudysell.storage;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface StorageProvider {

    record SaleRecord(
            long id,
            UUID playerId,
            String playerName,
            String iconMaterial,
            int totalItems,
            double totalEarned,
            String summary,
            long soldAt
    ) {}

    CompletableFuture<Void> init();

    CompletableFuture<Long> insertSale(
            UUID playerId,
            String playerName,
            String iconMaterial,
            int totalItems,
            double totalEarned,
            String summary,
            long soldAt
    );

    CompletableFuture<List<SaleRecord>> loadHistoryByUuid(UUID playerId, int limit);

    CompletableFuture<List<SaleRecord>> loadHistoryByName(String playerName, int limit);

    void shutdown();
}
