package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolHandler;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;

import javax.naming.NamingEnumeration;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.InitialDirContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class NetworkTool implements ToolHandler {
    private static final int TIMEOUT_MILLIS = 8_000;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(TIMEOUT_MILLIS))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Override
    public String name() {
        return "net";
    }

    @Override
    public ToolResult execute(ToolRequest request, InvocationContext context) {
        return switch (request.operation()) {
            case "ping" -> ping(request, context);
            case "ip" -> ip(request, context);
            case "dns" -> dns(request, context);
            case "port" -> port(request, context);
            case "http" -> http(request, context);
            case "ssl" -> ssl(request, context);
            case "whois" -> whois(request, context);
            case "blacklist" -> blacklist(request, context);
            default -> throw new IllegalArgumentException(
                    "operation must be ping, ip, dns, port, http, ssl, whois, or blacklist");
        };
    }

    private ToolResult ping(ToolRequest request, InvocationContext context) {
        try {
            String host = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
            InetAddress address = InetAddress.getByName(host);
            long started = System.nanoTime();
            boolean reachable = address.isReachable(request.integer("timeout_ms", 3_000));
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            return ToolResult.success(Map.of(
                    "target", host,
                    "address", address.getHostAddress(),
                    "reachable", reachable,
                    "elapsed_ms", elapsed
            ));
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private ToolResult ip(ToolRequest request, InvocationContext context) {
        try {
            String host = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
            List<String> addresses = new ArrayList<>();
            for (InetAddress address : InetAddress.getAllByName(host)) {
                addresses.add(address.getHostAddress());
            }
            return ToolResult.success(Map.of("target", host, "addresses", addresses));
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private ToolResult dns(ToolRequest request, InvocationContext context) {
        String host = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
        String type = request.string("type");
        type = type == null ? "A" : type.toUpperCase();
        if (!List.of("A", "AAAA", "CNAME", "MX", "TXT", "NS").contains(type)) {
            throw new IllegalArgumentException("unsupported DNS record type");
        }
        List<String> records = new ArrayList<>();
        try {
            Attributes attributes = new InitialDirContext().getAttributes("dns:/" + host, new String[]{type});
            Attribute attribute = attributes.get(type);
            if (attribute != null) {
                NamingEnumeration<?> values = attribute.getAll();
                while (values.hasMore()) records.add(String.valueOf(values.next()));
            }
            return ToolResult.success(Map.of("target", host, "type", type, "records", records));
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private ToolResult port(ToolRequest request, InvocationContext context) {
        String host = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
        int port = request.integer("port", 0);
        if (port < 1 || port > 65_535) throw new IllegalArgumentException("port must be between 1 and 65535");
        long started = System.nanoTime();
        boolean open;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), request.integer("timeout_ms", 5_000));
            open = true;
        } catch (Exception ignored) {
            open = false;
        }
        return ToolResult.success(Map.of(
                "target", host,
                "port", port,
                "open", open,
                "elapsed_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        ));
    }

    private ToolResult http(ToolRequest request, InvocationContext context) {
        URI uri = TargetPolicy.validatedHttpUri(request.string("url"), context.networkAccessPolicy());
        List<Map<String, Object>> redirects = new ArrayList<>();
        try {
            long started = System.nanoTime();
            HttpResponse<Void> response = null;
            for (int hop = 0; hop <= 5; hop++) {
                HttpRequest httpRequest = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofMillis(TIMEOUT_MILLIS))
                        .header("User-Agent", "XenoTools/2.0")
                        .method("HEAD", HttpRequest.BodyPublishers.noBody())
                        .build();
                response = HTTP.send(httpRequest, HttpResponse.BodyHandlers.discarding());
                int status = response.statusCode();
                String location = response.headers().firstValue("location").orElse(null);
                if (status < 300 || status >= 400 || location == null) break;
                URI next = TargetPolicy.validatedHttpUri(uri.resolve(location).toString(), context.networkAccessPolicy());
                redirects.add(Map.of("status", status, "url", uri.toString(), "location", next.toString()));
                uri = next;
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("final_url", uri.toString());
            data.put("status", response == null ? 0 : response.statusCode());
            data.put("elapsed_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            data.put("redirects", redirects);
            data.put("headers", response == null ? Map.of() : response.headers().map());
            return ToolResult.success(data);
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private ToolResult ssl(ToolRequest request, InvocationContext context) {
        String host = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
        int port = request.integer("port", 443);
        try (SSLSocket socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket()) {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT_MILLIS);
            socket.setSoTimeout(TIMEOUT_MILLIS);
            socket.startHandshake();
            X509Certificate certificate = (X509Certificate) socket.getSession().getPeerCertificates()[0];
            return ToolResult.success(Map.of(
                    "target", host,
                    "port", port,
                    "subject", certificate.getSubjectX500Principal().getName(),
                    "issuer", certificate.getIssuerX500Principal().getName(),
                    "not_before", certificate.getNotBefore().toInstant().toString(),
                    "not_after", certificate.getNotAfter().toInstant().toString(),
                    "days_remaining", Duration.between(Instant.now(), certificate.getNotAfter().toInstant()).toDays()
            ));
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private ToolResult whois(ToolRequest request, InvocationContext context) {
        String domain = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
        String iana = queryWhois("whois.iana.org", domain);
        String server = iana.lines()
                .filter(line -> line.toLowerCase().startsWith("refer:"))
                .map(line -> line.substring(line.indexOf(':') + 1).trim())
                .findFirst()
                .orElse("whois.iana.org");
        TargetPolicy.validatedHost(server, context.networkAccessPolicy());
        String response = "whois.iana.org".equals(server) ? iana : queryWhois(server, domain);
        return ToolResult.success(Map.of("target", domain, "server", server, "response", trim(response, 20_000)));
    }

    private ToolResult blacklist(ToolRequest request, InvocationContext context) {
        String host = TargetPolicy.validatedHost(request.string("target"), context.networkAccessPolicy());
        try {
            InetAddress address = InetAddress.getByName(host);
            if (!(address instanceof Inet4Address)) {
                throw new IllegalArgumentException("DNSBL checks require an IPv4 address");
            }
            String[] octets = address.getHostAddress().split("\\.");
            String reversed = octets[3] + "." + octets[2] + "." + octets[1] + "." + octets[0];
            String configured = request.string("zones");
            String[] zones = (configured == null ? "zen.spamhaus.org,bl.spamcop.net" : configured).split(",");
            List<String> listed = new ArrayList<>();
            for (String zone : zones) {
                String normalized = zone.trim();
                if (normalized.isEmpty()) continue;
                try {
                    InetAddress.getAllByName(reversed + "." + normalized);
                    listed.add(normalized);
                } catch (Exception ignored) {
                }
            }
            return ToolResult.success(Map.of("target", host, "address", address.getHostAddress(), "listed_on", listed));
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private static String queryWhois(String server, String query) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(server, 43), TIMEOUT_MILLIS);
            socket.setSoTimeout(TIMEOUT_MILLIS);
            try (OutputStreamWriter writer = new OutputStreamWriter(socket.getOutputStream());
                 BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
                writer.write(query + "\r\n");
                writer.flush();
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null && response.length() < 50_000) {
                    response.append(line).append('\n');
                }
                return response.toString();
            }
        } catch (Exception exception) {
            throw input(exception);
        }
    }

    private static IllegalArgumentException input(Exception exception) {
        if (exception instanceof IllegalArgumentException illegal) return illegal;
        return new IllegalArgumentException(exception.getMessage() == null ? "network operation failed" : exception.getMessage());
    }

    private static String trim(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "\n[truncated]";
    }
}
