package com.bluefoxhost.util;

public final class AppInfo {
    public static final String NAME = "XenoTools";
    public static final String VERSION = "1.2";

    private AppInfo() {
    }

    public static String footerText() {
        return NAME + " v" + VERSION;
    }

    public static String versionTag() {
        return "v" + VERSION;
    }
}
