package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultXenoToolsFacadeTest {
    private final DefaultXenoToolsFacade facade = DefaultXenoToolsFacade.standard();

    @Test
    void base64RoundTrip() {
        ToolResult encoded = facade.execute(
                new ToolRequest("base64", "encode", Map.of("text", "xeno tools")),
                InvocationContext.localCli()
        );
        assertTrue(encoded.ok());
        ToolResult decoded = facade.execute(
                new ToolRequest("base64", "decode", Map.of("text", encoded.data().get("output"))),
                InvocationContext.localCli()
        );
        assertEquals("xeno tools", decoded.data().get("output"));
    }

    @Test
    void hashMatchesKnownSha256() {
        ToolResult result = facade.execute(
                new ToolRequest("hash", "", Map.of("text", "abc", "algorithm", "sha256")),
                InvocationContext.localCli()
        );
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", result.data().get("output"));
    }

    @Test
    void passwordHonorsLengthAndCount() {
        ToolResult result = facade.execute(
                new ToolRequest("password", "", Map.of("length", 32, "count", 3)),
                InvocationContext.localCli()
        );
        assertTrue(result.ok());
        @SuppressWarnings("unchecked")
        var passwords = (java.util.List<String>) result.data().get("passwords");
        assertEquals(3, passwords.size());
        assertTrue(passwords.stream().allMatch(password -> password.length() == 32));
    }

    @Test
    void invalidColorReturnsStableError() {
        ToolResult result = facade.execute(
                new ToolRequest("color", "", Map.of("value", "not-a-color")),
                InvocationContext.localCli()
        );
        assertFalse(result.ok());
        assertEquals("invalid_input", result.error().code());
    }
}
