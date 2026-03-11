package com.bluefoxhost.services.discord;

public class ShardSnapshot {
    private final int shardId;
    private final int shardTotal;
    private final String status;
    private final int guildCount;
    private final long gatewayPing;
    private final long startedAtMs;
    private final long lastReadyAtMs;

    public ShardSnapshot(
            int shardId,
            int shardTotal,
            String status,
            int guildCount,
            long gatewayPing,
            long startedAtMs,
            long lastReadyAtMs
    ) {
        this.shardId = shardId;
        this.shardTotal = shardTotal;
        this.status = status;
        this.guildCount = guildCount;
        this.gatewayPing = gatewayPing;
        this.startedAtMs = startedAtMs;
        this.lastReadyAtMs = lastReadyAtMs;
    }

    public int getShardId() {
        return shardId;
    }

    public int getShardTotal() {
        return shardTotal;
    }

    public String getStatus() {
        return status;
    }

    public int getGuildCount() {
        return guildCount;
    }

    public long getGatewayPing() {
        return gatewayPing;
    }

    public long getStartedAtMs() {
        return startedAtMs;
    }

    public long getLastReadyAtMs() {
        return lastReadyAtMs;
    }
}
