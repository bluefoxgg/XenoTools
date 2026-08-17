package com.bluefoxhost.core;

import com.bluefoxhost.core.api.AdapterSource;
import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.NetworkAccessPolicy;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ToolRequestAndResultTest {
    @Test
    void requestNormalizesNamesAndDefensivelyCopiesArguments() {
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("number", "42");
        arguments.put("enabled", true);
        ToolRequest request = new ToolRequest(" HASH ", " SHA256 ", arguments);
        arguments.clear();

        assertEquals("hash", request.tool());
        assertEquals("sha256", request.operation());
        assertEquals(42, request.integer("number", -1));
        assertTrue(request.bool("enabled", false));
        assertNull(request.string("missing"));
        assertThrows(UnsupportedOperationException.class, () -> request.arguments().put("x", "y"));
    }

    @Test
    void requestUsesSafeFallbacksForMalformedValues() {
        ToolRequest request = new ToolRequest("tool", null, Map.of(
                "number", "not-a-number",
                "enabled", "anything-other-than-true"
        ));

        assertEquals("", request.operation());
        assertEquals(7, request.integer("number", 7));
        assertFalse(request.bool("enabled", true));
        assertEquals(9, request.integer("missing", 9));
        assertTrue(request.bool("missing", true));
    }

    @Test
    void requestRejectsMissingAndBlankToolNames() {
        assertThrows(NullPointerException.class, () -> new ToolRequest(null, "", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new ToolRequest("  ", "", Map.of()));
    }

    @Test
    void resultFactoriesProduceImmutableConsistentShapes() {
        Map<String, Object> data = new HashMap<>();
        data.put("value", 1);
        ToolResult success = ToolResult.success(data);
        data.clear();
        ToolResult failure = ToolResult.failure("bad", "Bad request");

        assertTrue(success.ok());
        assertEquals(Map.of("value", 1), success.data());
        assertNull(success.error());
        assertThrows(UnsupportedOperationException.class, () -> success.data().put("x", 2));
        assertFalse(failure.ok());
        assertTrue(failure.data().isEmpty());
        assertEquals("bad", failure.error().code());
    }

    @Test
    void invocationContextAppliesDefaultsAndRequiresSecurityPolicy() {
        InvocationContext context = new InvocationContext(
                null, AdapterSource.HTTP, null, NetworkAccessPolicy.PUBLIC_ONLY);

        assertEquals("anonymous", context.principal());
        assertEquals(Locale.ENGLISH, context.locale());
        assertEquals(AdapterSource.HTTP, context.source());
        assertEquals(NetworkAccessPolicy.TRUSTED_LOCAL, InvocationContext.localCli().networkAccessPolicy());
        assertThrows(NullPointerException.class,
                () -> new InvocationContext("x", null, Locale.ENGLISH, NetworkAccessPolicy.PUBLIC_ONLY));
        assertThrows(NullPointerException.class,
                () -> new InvocationContext("x", AdapterSource.CLI, Locale.ENGLISH, null));
    }
}
