package com.bluefoxhost.http;

import com.bluefoxhost.core.DefaultXenoToolsFacade;
import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.NetworkAccessPolicy;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import com.bluefoxhost.core.api.XenoToolsFacade;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class XenoHttpServerTest {
    private static final String TOKEN = "test-token-with-enough-entropy";
    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient client = HttpClient.newHttpClient();
    private XenoHttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) server.close();
    }

    @Test
    void requiresNonBlankToken() {
        assertThrows(IllegalArgumentException.class,
                () -> new XenoHttpServer(DefaultXenoToolsFacade.standard(), null));
        assertThrows(IllegalArgumentException.class,
                () -> new XenoHttpServer(DefaultXenoToolsFacade.standard(), "  "));
    }

    @Test
    void healthAndReadinessArePublicAndDescribeAvailableTools() throws Exception {
        start(DefaultXenoToolsFacade.standard());

        Response health = get("/healthz", null);
        Response ready = get("/readyz", null);

        assertEquals(200, health.status);
        assertEquals("ok", health.json.path("status").asText());
        assertEquals("2.0.0", health.json.path("version").asText());
        assertEquals(200, ready.status);
        assertEquals("ready", ready.json.path("status").asText());
        assertTrue(ready.json.path("tools").isArray());
        assertTrue(ready.body.contains("base64"));
    }

    @Test
    void protectsEveryApiRouteWithBearerAuthentication() throws Exception {
        start(DefaultXenoToolsFacade.standard());

        for (String authorization : new String[]{null, "", "Basic dGVzdA==", "Bearer wrong"}) {
            Response response = get("/api/v1/tools", authorization);
            assertEquals(401, response.status);
            assertProblem(response, "unauthorized");
        }
        assertEquals(200, get("/api/v1/tools", "Bearer " + TOKEN).status);
    }

    @Test
    void executesToolsAndUsesPublicOnlyHttpContext() throws Exception {
        AtomicReference<ToolRequest> request = new AtomicReference<>();
        AtomicReference<InvocationContext> context = new AtomicReference<>();
        start(new StubFacade(request, context, ToolResult.success(Map.of("answer", 42))));

        Response response = post("/api/v1/tools/example/run", "{\"name\":\"fox\",\"count\":2}");

        assertEquals(200, response.status);
        assertTrue(response.json.path("ok").asBoolean());
        assertEquals(42, response.json.path("data").path("answer").asInt());
        assertEquals("example", request.get().tool());
        assertEquals("run", request.get().operation());
        assertEquals("fox", request.get().arguments().get("name"));
        assertEquals(2, request.get().arguments().get("count"));
        assertEquals(NetworkAccessPolicy.PUBLIC_ONLY, context.get().networkAccessPolicy());
        assertEquals("api:default", context.get().principal());
    }

    @Test
    void mapsFacadeErrorsToStableHttpStatusesAndProblemDocuments() throws Exception {
        assertErrorMapping(ToolResult.failure("invalid_input", "bad value"), 400);
        assertErrorMapping(ToolResult.failure("tool_not_found", "missing"), 404);
        assertErrorMapping(ToolResult.failure("internal_error", "failed"), 500);
    }

    @Test
    void rejectsMalformedOrNonObjectJsonWithRequestId() throws Exception {
        start(DefaultXenoToolsFacade.standard());

        Response malformed = post("/api/v1/tools/base64/encode", "{not-json");
        Response array = post("/api/v1/tools/base64/encode", "[]");

        assertEquals(400, malformed.status);
        assertProblem(malformed, "invalid_json");
        assertEquals(400, array.status);
        assertProblem(array, "invalid_json");
        assertNotEquals(malformed.json.path("requestId").asText(), array.json.path("requestId").asText());
    }

    @Test
    void supportsEmptyRequestBodies() throws Exception {
        AtomicReference<ToolRequest> request = new AtomicReference<>();
        start(new StubFacade(request, new AtomicReference<>(), ToolResult.success(Map.of())));

        Response response = post("/api/v1/tools/example/run", "");

        assertEquals(200, response.status);
        assertTrue(request.get().arguments().isEmpty());
    }

    @Test
    void lifecycleRejectsDuplicateStartAndReportsStoppedPort() {
        start(DefaultXenoToolsFacade.standard());
        assertTrue(server.port() > 0);
        assertThrows(IllegalStateException.class, () -> server.start("127.0.0.1", 0));
        server.close();
        assertThrows(IllegalStateException.class, server::port);
        server.close();
    }

    private void assertErrorMapping(ToolResult result, int expectedStatus) throws Exception {
        stopServer();
        server = null;
        start(new StubFacade(new AtomicReference<>(), new AtomicReference<>(), result));
        Response response = post("/api/v1/tools/test/run", "{}");
        assertEquals(expectedStatus, response.status);
        assertProblem(response, result.error().code());
    }

    private void start(XenoToolsFacade facade) {
        server = new XenoHttpServer(facade, TOKEN);
        server.start("127.0.0.1", 0);
    }

    private Response get(String path, String authorization) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        if (authorization != null && !authorization.isEmpty()) builder.header("Authorization", authorization);
        return send(builder.build());
    }

    private Response post(String path, String body) throws Exception {
        return send(HttpRequest.newBuilder(uri(path))
                .header("Authorization", "Bearer " + TOKEN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build());
    }

    private Response send(HttpRequest request) throws Exception {
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), response.body(), JSON.readTree(response.body()));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.port() + path);
    }

    private static void assertProblem(Response response, String code) {
        assertEquals(code, response.json.path("title").asText());
        assertEquals("about:blank", response.json.path("type").asText());
        assertFalse(response.json.path("detail").asText().isBlank());
        assertDoesNotThrow(() -> java.util.UUID.fromString(response.json.path("requestId").asText()));
    }

    private record Response(int status, String body, JsonNode json) {
    }

    private record StubFacade(
            AtomicReference<ToolRequest> request,
            AtomicReference<InvocationContext> context,
            ToolResult result
    ) implements XenoToolsFacade {
        @Override
        public ToolResult execute(ToolRequest value, InvocationContext invocation) {
            request.set(value);
            context.set(invocation);
            return result;
        }

        @Override
        public Collection<String> tools() {
            return List.of("example");
        }
    }
}
