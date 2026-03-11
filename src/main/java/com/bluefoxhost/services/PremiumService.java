package com.bluefoxhost.services;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class PremiumService {
    private static final long EXPIRY_CHECK_MINUTES = 15;
    private static final String PREMIUM_EXPIRY_LOCK = "premium_expiry_lock";

    private final DatabaseService databaseService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    public PremiumService(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void initialize() {
        runExpiryPass();
        scheduler.scheduleAtFixedRate(
                this::runExpiryPass,
                EXPIRY_CHECK_MINUTES,
                EXPIRY_CHECK_MINUTES,
                TimeUnit.MINUTES
        );
    }

    private void runExpiryPass() {
        if (databaseService.tryAcquireDistributedLock(PREMIUM_EXPIRY_LOCK, 1)) {
            try {
                databaseService.expirePremiumTrials();
            } finally {
                databaseService.releaseDistributedLock(PREMIUM_EXPIRY_LOCK);
            }
        }
    }
}
