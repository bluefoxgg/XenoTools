package com.bluefoxhost.models;

public class ScreenshotTarget {
    private final String userId;
    private final String name;
    private final String url;
    private final String viewport;
    private final String waitMode;
    private final int delaySeconds;
    private final boolean fullPage;
    private final long createdAt;
    private final long updatedAt;

    public ScreenshotTarget(
            String userId,
            String name,
            String url,
            String viewport,
            String waitMode,
            int delaySeconds,
            boolean fullPage,
            long createdAt,
            long updatedAt
    ) {
        this.userId = userId;
        this.name = name;
        this.url = url;
        this.viewport = viewport;
        this.waitMode = waitMode;
        this.delaySeconds = delaySeconds;
        this.fullPage = fullPage;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getUrl() {
        return url;
    }

    public String getViewport() {
        return viewport;
    }

    public String getWaitMode() {
        return waitMode;
    }

    public int getDelaySeconds() {
        return delaySeconds;
    }

    public boolean isFullPage() {
        return fullPage;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
