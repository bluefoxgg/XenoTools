package com.bluefoxhost.cli;

import com.bluefoxhost.core.DefaultXenoToolsFacade;
import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import com.bluefoxhost.core.api.XenoToolsFacade;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class XenoToolsCliTest {
    @Test
    void printsRootHelpAndVersion() {
        Execution help = run(DefaultXenoToolsFacade.standard());
        Execution version = run(DefaultXenoToolsFacade.standard(), "--version");

        assertEquals(0, help.code);
        assertTrue(help.out.contains("Self-hosted utility and operations toolkit"));
        assertTrue(help.out.contains("base64"));
        assertEquals("XenoTools 2.0.0", version.out.trim());
    }

    @Test
    void executesEveryNonNetworkCommandInTextMode() {
        Execution base64 = run(DefaultXenoToolsFacade.standard(), "base64", "encode", "hello");
        assertTrue(base64.out.contains("operation: encode"));
        assertTrue(base64.out.contains("output: aGVsbG8="));
        assertTrue(run(DefaultXenoToolsFacade.standard(),
                "hash", "--algorithm", "md5", "abc").out.contains("900150983cd24fb0d6963f7d28e17f72"));
        assertTrue(run(DefaultXenoToolsFacade.standard(),
                "color", "#5865F2").out.contains("hex: #5865F2"));
        assertEquals(2, run(DefaultXenoToolsFacade.standard(),
                "password", "--length", "7").code);
    }

    @Test
    void producesValidMachineReadableJsonForSuccessAndFailure() {
        Execution success = run(DefaultXenoToolsFacade.standard(),
                "base64", "--output", "json", "encode", "line\n\"quoted\"");
        Execution failure = run(DefaultXenoToolsFacade.standard(),
                "base64", "--output", "json", "decode", "%%%");

        assertEquals(0, success.code);
        assertTrue(success.out.startsWith("{\"ok\":true,\"data\":"));
        assertTrue(success.out.contains("\"output\":"));
        assertEquals(2, failure.code);
        assertTrue(failure.err.contains("\"ok\":false"));
        assertTrue(failure.err.contains("\"code\":\"invalid_input\""));
    }

    @Test
    void mapsNetworkArgumentsAndUsesTrustedLocalContext() {
        AtomicReference<ToolRequest> capturedRequest = new AtomicReference<>();
        AtomicReference<InvocationContext> capturedContext = new AtomicReference<>();
        XenoToolsFacade facade = capturingFacade(capturedRequest, capturedContext);

        Execution execution = run(facade,
                "net", "--type", "MX", "--port", "443", "--timeout-ms", "250", "http", "localhost");

        assertEquals(0, execution.code);
        assertEquals("net", capturedRequest.get().tool());
        assertEquals("http", capturedRequest.get().operation());
        assertEquals("localhost", capturedRequest.get().arguments().get("url"));
        assertEquals("MX", capturedRequest.get().arguments().get("type"));
        assertEquals(443, capturedRequest.get().arguments().get("port"));
        assertEquals(250, capturedRequest.get().arguments().get("timeout_ms"));
        assertEquals(com.bluefoxhost.core.api.NetworkAccessPolicy.TRUSTED_LOCAL,
                capturedContext.get().networkAccessPolicy());
    }

    @Test
    void mapsPasswordFlags() {
        AtomicReference<ToolRequest> request = new AtomicReference<>();
        run(capturingFacade(request, new AtomicReference<>()),
                "password", "--length", "12", "--count", "2",
                "--no-uppercase", "--no-symbols");

        assertEquals(Map.of(
                "length", 12,
                "count", 2,
                "uppercase", false,
                "lowercase", true,
                "numbers", true,
                "symbols", false
        ), request.get().arguments());
    }

    @Test
    void returnsPicocliUsageCodeForMalformedCommandsAndStableCodeForInternalFailure() {
        Execution missing = run(DefaultXenoToolsFacade.standard(), "base64", "encode");
        Execution unknown = run(DefaultXenoToolsFacade.standard(), "not-a-command");
        Execution internal = run((ExecuteOnlyFacade) (request, context) ->
                ToolResult.failure("internal_error", "failed"), "color", "#000000");

        assertEquals(2, missing.code);
        assertTrue(missing.err.contains("Missing required parameter"));
        assertEquals(2, unknown.code);
        assertEquals(5, internal.code);
        assertTrue(internal.err.contains("Error [internal_error]"));
    }

    private static XenoToolsFacade capturingFacade(
            AtomicReference<ToolRequest> request,
            AtomicReference<InvocationContext> context
    ) {
        return new XenoToolsFacade() {
            @Override
            public ToolResult execute(ToolRequest value, InvocationContext invocation) {
                request.set(value);
                context.set(invocation);
                return ToolResult.success(Map.of("captured", true));
            }

            @Override
            public Collection<String> tools() {
                return List.of("captured");
            }
        };
    }

    private static Execution run(XenoToolsFacade facade, String... arguments) {
        StringWriter output = new StringWriter();
        StringWriter error = new StringWriter();
        int code = XenoToolsCli.execute(
                facade,
                new PrintWriter(output, true),
                new PrintWriter(error, true),
                arguments
        );
        return new Execution(code, output.toString(), error.toString());
    }

    private record Execution(int code, String out, String err) {
    }

    @FunctionalInterface
    private interface ExecuteOnlyFacade extends XenoToolsFacade {
        @Override
        default Collection<String> tools() {
            return List.of();
        }
    }
}
