package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolHandler;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import com.bluefoxhost.core.api.XenoToolsFacade;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DefaultXenoToolsFacade implements XenoToolsFacade {
    private final Map<String, ToolHandler> handlers;

    public DefaultXenoToolsFacade(Collection<? extends ToolHandler> handlers) {
        Map<String, ToolHandler> indexed = new LinkedHashMap<>();
        for (ToolHandler handler : handlers) {
            ToolHandler previous = indexed.put(handler.name(), handler);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate tool: " + handler.name());
            }
        }
        this.handlers = Map.copyOf(indexed);
    }

    public static DefaultXenoToolsFacade standard() {
        return new DefaultXenoToolsFacade(List.of(
                new Base64Tool(),
                new HashTool(),
                new PasswordTool(),
                new ColorTool(),
                new NetworkTool()
        ));
    }

    @Override
    public ToolResult execute(ToolRequest request, InvocationContext context) {
        ToolHandler handler = handlers.get(request.tool());
        if (handler == null) {
            return ToolResult.failure("tool_not_found", "Unknown tool: " + request.tool());
        }
        try {
            return handler.execute(request, context);
        } catch (IllegalArgumentException exception) {
            return ToolResult.failure("invalid_input", exception.getMessage());
        } catch (Exception exception) {
            return ToolResult.failure("internal_error", "The tool failed unexpectedly.");
        }
    }

    @Override
    public Collection<String> tools() {
        return handlers.keySet();
    }
}
