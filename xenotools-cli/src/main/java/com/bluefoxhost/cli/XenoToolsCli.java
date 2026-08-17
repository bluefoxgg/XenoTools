package com.bluefoxhost.cli;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;
import com.bluefoxhost.core.api.XenoToolsFacade;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

public final class XenoToolsCli {
    private XenoToolsCli() {
    }

    public static int execute(XenoToolsFacade facade, String... arguments) {
        return execute(facade, new PrintWriter(System.out, true), new PrintWriter(System.err, true), arguments);
    }

    public static int execute(
            XenoToolsFacade facade,
            PrintWriter output,
            PrintWriter error,
            String... arguments
    ) {
        Root root = new Root(facade);
        return new CommandLine(root)
                .setOut(output)
                .setErr(error)
                .setExecutionExceptionHandler((exception, commandLine, parseResult) -> {
                    commandLine.getErr().println("Error: " + exception.getMessage());
                    return 5;
                })
                .execute(arguments);
    }

    @Command(
            name = "xenotools",
            description = "Self-hosted utility and operations toolkit",
            mixinStandardHelpOptions = true,
            version = "XenoTools 2.0.0",
            subcommands = {Base64Command.class, HashCommand.class, PasswordCommand.class, ColorCommand.class, NetCommand.class}
    )
    static final class Root implements Runnable {
        private final XenoToolsFacade facade;

        Root(XenoToolsFacade facade) {
            this.facade = facade;
        }

        @Override
        public void run() {
            CommandLine commandLine = spec.commandLine();
            commandLine.usage(commandLine.getOut());
        }

        @CommandLine.Spec
        CommandLine.Model.CommandSpec spec;
    }

    abstract static class ToolCommand implements Callable<Integer> {
        @CommandLine.ParentCommand
        Root root;

        @Option(names = "--output", defaultValue = "text", description = "Output format: text or json")
        String output;

        final int execute(String tool, String operation, Map<String, Object> arguments) {
            ToolResult result = root.facade.execute(
                    new ToolRequest(tool, operation, arguments),
                    InvocationContext.localCli()
            );
            PrintWriter writer = result.ok()
                    ? root.spec.commandLine().getOut()
                    : root.spec.commandLine().getErr();
            if ("json".equalsIgnoreCase(output)) {
                writer.println(Json.render(result));
            } else if (result.ok()) {
                renderText(result.data(), writer);
            } else {
                writer.println("Error [" + result.error().code() + "]: " + result.error().message());
            }
            return result.ok() ? 0 : "invalid_input".equals(result.error().code()) ? 2 : 5;
        }

        private static void renderText(Map<String, Object> data, PrintWriter writer) {
            if (data.size() == 1) {
                Object value = data.values().iterator().next();
                if (value instanceof List<?> list) {
                    list.forEach(writer::println);
                } else {
                    writer.println(value);
                }
                return;
            }
            data.forEach((key, value) -> writer.println(key + ": " + value));
        }
    }

    @Command(name = "base64", description = "Encode or decode Base64 text")
    static final class Base64Command extends ToolCommand {
        @Parameters(index = "0", description = "encode or decode")
        String operation;

        @Parameters(index = "1", description = "Text to process")
        String text;

        @Override
        public Integer call() {
            return execute("base64", operation, Map.of("text", text));
        }
    }

    @Command(name = "hash", description = "Hash text")
    static final class HashCommand extends ToolCommand {
        @Parameters(index = "0", description = "Text to hash")
        String text;

        @Option(names = {"-a", "--algorithm"}, defaultValue = "sha256")
        String algorithm;

        @Override
        public Integer call() {
            return execute("hash", "", Map.of("text", text, "algorithm", algorithm));
        }
    }

    @Command(name = "password", description = "Generate secure passwords")
    static final class PasswordCommand extends ToolCommand {
        @Option(names = {"-l", "--length"}, defaultValue = "20")
        int length;

        @Option(names = {"-n", "--count"}, defaultValue = "1")
        int count;

        @Option(names = "--no-uppercase")
        boolean noUppercase;

        @Option(names = "--no-lowercase")
        boolean noLowercase;

        @Option(names = "--no-numbers")
        boolean noNumbers;

        @Option(names = "--no-symbols")
        boolean noSymbols;

        @Override
        public Integer call() {
            Map<String, Object> arguments = new LinkedHashMap<>();
            arguments.put("length", length);
            arguments.put("count", count);
            arguments.put("uppercase", !noUppercase);
            arguments.put("lowercase", !noLowercase);
            arguments.put("numbers", !noNumbers);
            arguments.put("symbols", !noSymbols);
            return execute("password", "", arguments);
        }
    }

    @Command(name = "color", description = "Parse a hexadecimal or RGB color")
    static final class ColorCommand extends ToolCommand {
        @Parameters(index = "0", description = "Color value")
        String value;

        @Override
        public Integer call() {
            return execute("color", "", Map.of("value", value));
        }
    }

    @Command(name = "net", description = "Run network diagnostics")
    static final class NetCommand extends ToolCommand {
        @Parameters(index = "0", description = "ping, ip, dns, port, http, ssl, whois, or blacklist")
        String operation;

        @Parameters(index = "1", description = "Target host or URL")
        String target;

        @Option(names = "--type", description = "DNS record type")
        String type;

        @Option(names = {"-p", "--port"}, description = "TCP/TLS port")
        Integer port;

        @Option(names = "--timeout-ms", description = "Timeout in milliseconds")
        Integer timeout;

        @Override
        public Integer call() {
            Map<String, Object> arguments = new LinkedHashMap<>();
            if ("http".equalsIgnoreCase(operation)) arguments.put("url", target);
            else arguments.put("target", target);
            if (type != null) arguments.put("type", type);
            if (port != null) arguments.put("port", port);
            if (timeout != null) arguments.put("timeout_ms", timeout);
            return execute("net", operation, arguments);
        }
    }

    private static final class Json {
        private Json() {
        }

        static String render(Object value) {
            if (value == null) return "null";
            if (value instanceof String string) return "\"" + escape(string) + "\"";
            if (value instanceof Number || value instanceof Boolean) return String.valueOf(value);
            if (value instanceof Map<?, ?> map) {
                StringBuilder output = new StringBuilder("{");
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (output.length() > 1) output.append(',');
                    output.append(render(String.valueOf(entry.getKey()))).append(':').append(render(entry.getValue()));
                }
                return output.append('}').toString();
            }
            if (value instanceof Iterable<?> iterable) {
                StringBuilder output = new StringBuilder("[");
                for (Object item : iterable) {
                    if (output.length() > 1) output.append(',');
                    output.append(render(item));
                }
                return output.append(']').toString();
            }
            if (value instanceof ToolResult result) {
                Map<String, Object> object = new LinkedHashMap<>();
                object.put("ok", result.ok());
                if (result.ok()) {
                    object.put("data", result.data());
                    if (!result.warnings().isEmpty()) object.put("warnings", result.warnings());
                } else {
                    object.put("error", Map.of("code", result.error().code(), "message", result.error().message()));
                }
                return render(object);
            }
            return render(String.valueOf(value));
        }

        private static String escape(String value) {
            return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
        }
    }
}
