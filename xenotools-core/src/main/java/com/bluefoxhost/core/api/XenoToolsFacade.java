package com.bluefoxhost.core.api;

import java.util.Collection;

public interface XenoToolsFacade {
    ToolResult execute(ToolRequest request, InvocationContext context);

    Collection<String> tools();
}
