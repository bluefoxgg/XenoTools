package com.bluefoxhost.services.discord;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SingleJdaClient implements DiscordClient {
    private final JDA jda;
    private final long startedAtMs = System.currentTimeMillis();
    private volatile long lastReadyAtMs = System.currentTimeMillis();

    public SingleJdaClient(JDA jda) {
        this.jda = jda;
    }

    public void setLastReadyAtMs(long value) {
        this.lastReadyAtMs = value;
    }

    @Override
    public Guild getGuildById(String guildId) {
        return jda.getGuildById(guildId);
    }

    @Override
    public Object getGuildChannelById(String channelId) {
        return jda.getGuildChannelById(channelId);
    }

    @Override
    public User getUserById(String userId) {
        return jda.getUserById(userId);
    }

    @Override
    public List<Guild> getGuilds() {
        return new ArrayList<>(jda.getGuilds());
    }

    @Override
    public void setActivity(Activity activity) {
        jda.getPresence().setActivity(activity);
    }

    @Override
    public void upsertCommands(Collection<CommandData> commands) {
        for (CommandData command : commands) {
            jda.upsertCommand(command).queue();
        }
    }

    @Override
    public int shardTotal() {
        return 1;
    }

    @Override
    public List<Integer> localShardIds() {
        return Collections.singletonList(0);
    }

    @Override
    public boolean ownsGuild(String guildId) {
        return true;
    }

    @Override
    public Map<Integer, ShardSnapshot> shardSnapshots() {
        Map<Integer, ShardSnapshot> snapshots = new HashMap<>();
        snapshots.put(0, new ShardSnapshot(
                0,
                1,
                jda.getStatus().name(),
                jda.getGuilds().size(),
                jda.getGatewayPing(),
                startedAtMs,
                lastReadyAtMs
        ));
        return snapshots;
    }

    @Override
    public boolean reconnectShard(int shardId) {
        return false;
    }
}
