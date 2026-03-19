package com.bluefoxhost.services.discord;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.sharding.ShardManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ShardedClient implements DiscordClient {
    private final ShardManager shardManager;
    private final int shardTotal;
    private final List<Integer> localShardIds;
    private final Map<Integer, Long> startedAtByShard = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastReadyAtByShard = new ConcurrentHashMap<>();

    public ShardedClient(ShardManager shardManager, List<Integer> localShardIds, int shardTotal) {
        this.shardManager = shardManager;
        this.localShardIds = new ArrayList<>(localShardIds);
        this.shardTotal = Math.max(1, shardTotal);
        long now = System.currentTimeMillis();
        for (int shardId : this.localShardIds) {
            startedAtByShard.put(shardId, now);
            lastReadyAtByShard.put(shardId, 0L);
        }
    }

    public void markReady(int shardId) {
        lastReadyAtByShard.put(shardId, System.currentTimeMillis());
    }

    @Override
    public Guild getGuildById(String guildId) {
        return shardManager.getGuildById(guildId);
    }

    @Override
    public Object getGuildChannelById(String channelId) {
        return shardManager.getGuildChannelById(channelId);
    }

    @Override
    public User getUserById(String userId) {
        return shardManager.getUserById(userId);
    }

    @Override
    public List<Guild> getGuilds() {
        return new ArrayList<>(shardManager.getGuilds());
    }

    @Override
    public void setActivity(Activity activity) {
        for (JDA jda : shardManager.getShards()) {
            jda.getPresence().setActivity(activity);
        }
    }

    @Override
    public void upsertCommands(Collection<CommandData> commands) {
        JDA shardZero = shardManager.getShardById(0);
        if (shardZero == null) {
            List<JDA> shards = shardManager.getShards();
            if (shards.isEmpty()) {
                return;
            }
            shardZero = shards.get(0);
        }
        for (CommandData command : commands) {
            shardZero.upsertCommand(command).queue();
        }
    }

    @Override
    public int shardTotal() {
        return shardTotal;
    }

    @Override
    public List<Integer> localShardIds() {
        return Collections.unmodifiableList(localShardIds);
    }

    @Override
    public boolean ownsGuild(String guildId) {
        if (guildId == null || localShardIds.isEmpty()) {
            return false;
        }
        int shardId = shardIdForGuild(guildId, shardTotal);
        return localShardIds.contains(shardId);
    }

    @Override
    public Map<Integer, ShardSnapshot> shardSnapshots() {
        Map<Integer, ShardSnapshot> snapshots = new HashMap<>();
        for (JDA jda : shardManager.getShards()) {
            int shardId = jda.getShardInfo() == null ? 0 : jda.getShardInfo().getShardId();
            int total = jda.getShardInfo() == null ? shardTotal : jda.getShardInfo().getShardTotal();
            long startedAt = valueOrDefault(startedAtByShard.get(shardId), System.currentTimeMillis());
            long lastReady = valueOrDefault(lastReadyAtByShard.get(shardId), 0L);
            snapshots.put(shardId, new ShardSnapshot(
                    shardId,
                    total,
                    jda.getStatus().name(),
                    jda.getGuilds().size(),
                    jda.getGatewayPing(),
                    startedAt,
                    lastReady
            ));
        }
        return snapshots;
    }

    @Override
    public boolean reconnectShard(int shardId) {
        try {
            java.lang.reflect.Method restart = shardManager.getClass().getMethod("restart", int.class);
            restart.invoke(shardManager, shardId);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static int shardIdForGuild(String guildId, int shardTotal) {
        try {
            long snowflake = Long.parseUnsignedLong(guildId);
            return (int) ((snowflake >> 22) % Math.max(1, shardTotal));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static long valueOrDefault(Long value, long defaultValue) {
        return value == null ? defaultValue : value.longValue();
    }
}
