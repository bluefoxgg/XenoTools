package com.bluefoxhost.core;

import com.bluefoxhost.core.api.NetworkAccessPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;

class TargetPolicyTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1", "0.0.0.0", "10.0.0.1", "172.16.0.1", "192.168.1.1",
            "169.254.1.1", "100.64.0.1", "224.0.0.1", "::1", "fc00::1", "2001:db8::1"
    })
    void publicPolicyBlocksNonPublicAddresses(String address) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> TargetPolicy.validatedHost(address, NetworkAccessPolicy.PUBLIC_ONLY));
        assertTrue(exception.getMessage().contains("private or reserved"));
    }

    @Test
    void trustedPolicyAllowsLoopbackAndExtractsHostFromUris() {
        assertEquals("127.0.0.1",
                TargetPolicy.validatedHost("http://127.0.0.1:8080/path", NetworkAccessPolicy.TRUSTED_LOCAL));
        assertEquals("localhost",
                TargetPolicy.validatedHost("LOCALHOST", NetworkAccessPolicy.TRUSTED_LOCAL));
    }

    @Test
    void httpValidationAddsHttpsAndStripsFragments() {
        URI uri = TargetPolicy.validatedHttpUri("localhost/path?q=1#fragment", NetworkAccessPolicy.TRUSTED_LOCAL);
        assertEquals("https", uri.getScheme());
        assertEquals("localhost", uri.getHost());
        assertEquals("/path", uri.getPath());
        assertEquals("q=1", uri.getQuery());
        assertNull(uri.getFragment());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "file:///etc/passwd", "ftp://localhost/file", "http://user:pass@localhost"})
    void rejectsUnsafeOrMalformedUrls(String input) {
        assertThrows(IllegalArgumentException.class,
                () -> TargetPolicy.validatedHttpUri(input, NetworkAccessPolicy.TRUSTED_LOCAL));
    }

    @Test
    void networkToolValidatesOperationsWithoutExternalNetwork() {
        DefaultXenoToolsFacade facade = DefaultXenoToolsFacade.standard();
        var invalidOperation = facade.execute(
                new com.bluefoxhost.core.api.ToolRequest("net", "bad", java.util.Map.of()),
                com.bluefoxhost.core.api.InvocationContext.localCli());
        var invalidPort = facade.execute(
                new com.bluefoxhost.core.api.ToolRequest("net", "port",
                        java.util.Map.of("target", "127.0.0.1", "port", 0)),
                com.bluefoxhost.core.api.InvocationContext.localCli());
        assertEquals("invalid_input", invalidOperation.error().code());
        assertEquals("invalid_input", invalidPort.error().code());
    }
}
