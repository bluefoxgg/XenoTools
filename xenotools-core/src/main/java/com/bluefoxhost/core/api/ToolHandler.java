package com.bluefoxhost.core.api;

public interface ToolHandler {
    String name();

    ToolResult execute(ToolRequest request, InvocationContext context);
}
