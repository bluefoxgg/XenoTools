package com.bluefoxhost.services;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class PremiumService {
    private static final long EXPIRY_CHECK_MINUTES = 15;

    private final DatabaseService databaseService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    public PremiumService(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void initialize() {
        databaseService.expirePremiumTrials();
        scheduler.scheduleAtFixedRate(
                databaseService::expirePremiumTrials,
                EXPIRY_CHECK_MINUTES,
                EXPIRY_CHECK_MINUTES,
                TimeUnit.MINUTES
        );
    }
}
