package com.bluefoxhost.http;

import com.bluefoxhost.core.api.AdapterSource;
import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.NetworkAccessPolicy;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import com.bluefoxhost.core.api.XenoToolsFacade;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class XenoHttpServer implements AutoCloseable {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final XenoToolsFacade facade;
    private final String token;
    private Javalin server;

    public XenoHttpServer(XenoToolsFacade facade, String token) {
        this.facade = facade;
        this.token = token == null ? "" : token;
        if (this.token.isBlank()) {
            throw new IllegalArgumentException("XENOTOOLS_API_TOKEN is required when HTTP is enabled");
        }
    }

    public synchronized void start(String host, int port) {
        if (server != null) {
            throw new IllegalStateException("HTTP server is already running");
        }
        server = Javalin.create(config -> {
            config.routes.get("/healthz", context -> context.json(Map.of(
                    "status", "ok",
                    "version", "2.0.0"
            )));
            config.routes.get("/readyz", context -> context.json(Map.of(
                    "status", "ready",
                    "tools", facade.tools()
            )));
            config.routes.before("/api/v1/*", this::authenticate);
            config.routes.get("/api/v1/tools", context -> context.json(Map.of("tools", facade.tools())));
            config.routes.post("/api/v1/tools/{tool}/{operation}", this::execute);
        }).start(host, port);
    }

    public synchronized int port() {
        if (server == null) {
            throw new IllegalStateException("HTTP server is not running");
        }
        return server.port();
    }

    private void authenticate(Context context) {
        String authorization = context.header("Authorization");
        String presented = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring("Bearer ".length())
                : "";
        if (!MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8),
                presented.getBytes(StandardCharsets.UTF_8)
        )) {
            context.status(HttpStatus.UNAUTHORIZED).json(problem("unauthorized", "A valid bearer token is required."));
            context.skipRemainingHandlers();
        }
    }

    private void execute(Context context) throws Exception {
        Map<String, Object> arguments;
        try {
            arguments = context.body().isBlank()
                    ? Map.of()
                    : JSON.readValue(context.body(), new TypeReference<>() {});
        } catch (JsonProcessingException exception) {
            context.status(HttpStatus.BAD_REQUEST)
                    .json(problem("invalid_json", "The request body must be a JSON object."));
            return;
        }
        ToolRequest request = new ToolRequest(
                context.pathParam("tool"),
                context.pathParam("operation"),
                arguments
        );
        InvocationContext invocation = new InvocationContext(
                "api:default",
                AdapterSource.HTTP,
                Locale.ENGLISH,
                NetworkAccessPolicy.PUBLIC_ONLY
        );
        ToolResult result = facade.execute(request, invocation);
        if (result.ok()) {
            context.json(result);
            return;
        }
        HttpStatus status = "invalid_input".equals(result.error().code())
                ? HttpStatus.BAD_REQUEST
                : "tool_not_found".equals(result.error().code())
                ? HttpStatus.NOT_FOUND
                : HttpStatus.INTERNAL_SERVER_ERROR;
        context.status(status).json(problem(result.error().code(), result.error().message()));
    }

    private static Map<String, Object> problem(String code, String detail) {
        return Map.of(
                "type", "about:blank",
                "title", code,
                "detail", detail,
                "requestId", UUID.randomUUID().toString()
        );
    }

    @Override
    public synchronized void close() {
        if (server != null) {
            server.stop();
            server = null;
        }
    }
}
