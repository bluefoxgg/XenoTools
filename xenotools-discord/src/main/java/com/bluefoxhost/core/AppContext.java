package com.bluefoxhost.core;

import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.WatchService;

public class AppContext {
    private final DatabaseService databaseService;
    private final CommandRegistry commandRegistry;
    private final CounterService counterService;
    private final PresenceService presenceService;
    private final AiService aiService;
    private final WatchService watchService;

    public AppContext(
            DatabaseService databaseService,
            CommandRegistry commandRegistry,
            CounterService counterService,
            PresenceService presenceService,
            AiService aiService,
            WatchService watchService
    ) {
        this.databaseService = databaseService;
        this.commandRegistry = commandRegistry;
        this.counterService = counterService;
        this.presenceService = presenceService;
        this.aiService = aiService;
        this.watchService = watchService;
    }

    public DatabaseService databaseService() {
        return databaseService;
    }

    public CommandRegistry commandRegistry() {
        return commandRegistry;
    }

    public CounterService counterService() {
        return counterService;
    }

    public PresenceService presenceService() {
        return presenceService;
    }

    public AiService aiService() {
        return aiService;
    }

    public WatchService watchService() {
        return watchService;
    }
}
