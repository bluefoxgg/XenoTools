package com.bluefoxhost.core;

import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.AiService;

public class AppContext {
    private final DatabaseService databaseService;
    private final CommandRegistry commandRegistry;
    private final CounterService counterService;
    private final PresenceService presenceService;
    private final AiService aiService;

    public AppContext(
            DatabaseService databaseService,
            CommandRegistry commandRegistry,
            CounterService counterService,
            PresenceService presenceService,
            AiService aiService
    ) {
        this.databaseService = databaseService;
        this.commandRegistry = commandRegistry;
        this.counterService = counterService;
        this.presenceService = presenceService;
        this.aiService = aiService;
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
}
