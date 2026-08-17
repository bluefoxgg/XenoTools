package com.bluefoxhost.models;

public class LookupCacheEntry {
    private final String cacheType;
    private final String cacheKey;
    private final String value;
    private final long cachedAt;
    private final long expiresAt;

    public LookupCacheEntry(String cacheType, String cacheKey, String value, long cachedAt, long expiresAt) {
        this.cacheType = cacheType;
        this.cacheKey = cacheKey;
        this.value = value;
        this.cachedAt = cachedAt;
        this.expiresAt = expiresAt;
    }

    public String getCacheType() {
        return cacheType;
    }

    public String getCacheKey() {
        return cacheKey;
    }

    public String getValue() {
        return value;
    }

    public long getCachedAt() {
        return cachedAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }
}
