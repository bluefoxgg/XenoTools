package com.bluefoxhost.services.discord;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface DiscordClient {
    Guild getGuildById(String guildId);

    Object getGuildChannelById(String channelId);

    User getUserById(String userId);

    List<Guild> getGuilds();

    void setActivity(Activity activity);

    void upsertCommands(Collection<CommandData> commands);

    int shardTotal();

    List<Integer> localShardIds();

    boolean ownsGuild(String guildId);

    Map<Integer, ShardSnapshot> shardSnapshots();

    boolean reconnectShard(int shardId);
}
