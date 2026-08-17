package com.bluefoxhost.core;

public final class AppContextHolder {
    private static AppContext context;

    private AppContextHolder() {
    }

    public static void initialize(AppContext appContext) {
        context = appContext;
    }

    public static AppContext get() {
        if (context == null) {
            throw new IllegalStateException("AppContext has not been initialized");
        }
        return context;
    }
}
