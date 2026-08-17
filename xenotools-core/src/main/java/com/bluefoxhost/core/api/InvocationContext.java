package com.bluefoxhost.core.api;

import java.util.Locale;
import java.util.Objects;

public record InvocationContext(
        String principal,
        AdapterSource source,
        Locale locale,
        NetworkAccessPolicy networkAccessPolicy
) {
    public InvocationContext {
        principal = Objects.requireNonNullElse(principal, "anonymous");
        source = Objects.requireNonNull(source, "source");
        locale = Objects.requireNonNullElse(locale, Locale.ENGLISH);
        networkAccessPolicy = Objects.requireNonNull(networkAccessPolicy, "networkAccessPolicy");
    }

    public static InvocationContext localCli() {
        return new InvocationContext("local:default", AdapterSource.CLI, Locale.ENGLISH, NetworkAccessPolicy.TRUSTED_LOCAL);
    }
}
