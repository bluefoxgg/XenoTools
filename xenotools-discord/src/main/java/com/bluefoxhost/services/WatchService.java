package com.bluefoxhost.services;

import com.bluefoxhost.models.Watch;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.SecretBox;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.JDA;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONObject;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class WatchService {
    private static final String DEFAULT_USER_AGENT = "XenoTools-Watch/1.2 (+https://bluefoxhost.com; Discord bot website monitor)";
    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().load();
    private static final OkHttpClient HTTP = new OkHttpClient();
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private final DatabaseService databaseService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final Map<Long, Boolean> running = new ConcurrentHashMap<>();
    private final String userAgent;
    private JDA jda;

    public WatchService(DatabaseService databaseService) {
        this.databaseService = databaseService;
        this.userAgent = DOTENV.get("WATCH_USER_AGENT", DEFAULT_USER_AGENT);
    }

    public void initialize(JDA jda) {
        this.jda = jda;
        scheduler.scheduleWithFixedDelay(this::runDueWatches, 10, 60, TimeUnit.SECONDS);
    }

    public WatchResult runCheck(Watch watch) {
        try {
            JSONObject config = new JSONObject(watch.getTargetConfig());
            if ("http".equals(watch.getType())) {
                return checkHttp(config);
            }
            if ("ssl".equals(watch.getType())) {
                return checkSsl(config);
            }
            if ("port".equals(watch.getType())) {
                return checkPort(config);
            }
            return new WatchResult("failed", "Unknown watch type.");
        } catch (Exception e) {
            return new WatchResult("failed", e.getClass().getSimpleName());
        }
    }

    public void sendTestNotification(Watch watch, WatchResult result) {
        notify(watch, result, true);
    }

    private void runDueWatches() {
        if (jda == null) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Watch> due = databaseService.getDueWatches(now, 25);
        for (Watch watch : due) {
            if (running.putIfAbsent(watch.getId(), true) != null) {
                continue;
            }
            try {
                if (!databaseService.isGuildPremium(watch.getGuildId())) {
                    databaseService.setWatchEnabled(watch.getId(), false);
                    continue;
                }
                WatchResult result = runCheck(watch);
                boolean changed = watch.getLastStatus() == null || !watch.getLastStatus().equals(result.status);
                databaseService.updateWatchResult(watch.getId(), result.status, result.summary, now + watch.getIntervalMillis());
                if (changed) {
                    notify(watch, result, false);
                }
            } finally {
                running.remove(watch.getId());
            }
        }
    }

    private WatchResult checkHttp(JSONObject config) throws Exception {
        String url = config.getString("url");
        if (!publicHost(new URL(url).getHost())) {
            return new WatchResult("failed", "Target resolved to a private or local address.");
        }
        int expected = config.optInt("expected_status", 0);
        long started = System.currentTimeMillis();
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", userAgent);
        int status = connection.getResponseCode();
        long elapsed = System.currentTimeMillis() - started;
        boolean ok = expected > 0 ? status == expected : status >= 200 && status < 400;
        return new WatchResult(ok ? "ok" : "failed", "HTTP " + status + " in " + elapsed + " ms for " + url);
    }

    private WatchResult checkSsl(JSONObject config) throws Exception {
        String host = config.getString("domain");
        if (!publicHost(host)) {
            return new WatchResult("failed", "Target resolved to a private or local address.");
        }
        int port = config.optInt("port", 443);
        int threshold = config.optInt("threshold_days", 14);
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        try (SSLSocket socket = (SSLSocket) factory.createSocket()) {
            socket.connect(new InetSocketAddress(host, port), 8000);
            socket.setSoTimeout(8000);
            socket.startHandshake();
            X509Certificate cert = (X509Certificate) socket.getSession().getPeerCertificates()[0];
            long days = TimeUnit.MILLISECONDS.toDays(cert.getNotAfter().getTime() - System.currentTimeMillis());
            return new WatchResult(days >= threshold ? "ok" : "failed", "TLS certificate for " + host + " expires in " + days + " day(s).");
        }
    }

    private WatchResult checkPort(JSONObject config) throws Exception {
        String target = config.getString("target");
        if (!publicHost(target)) {
            return new WatchResult("failed", "Target resolved to a private or local address.");
        }
        int port = config.getInt("port");
        InetAddress address = InetAddress.getByName(target);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address, port), 5000);
            return new WatchResult("ok", target + ":" + port + " is open.");
        } catch (Exception e) {
            return new WatchResult("failed", target + ":" + port + " is closed or timed out.");
        }
    }

    private void notify(Watch watch, WatchResult result, boolean test) {
        String title = test ? "Watch Test" : "Watch State Changed";
        CustomEmbedBuilder embed = new CustomEmbedBuilder()
                .setTitle(title)
                .setDescription("Watch `#" + watch.getId() + "` is `" + result.status + "`.\n" + result.summary + "\n\nRun `/watch useragent` to see the HTTP User-Agent for firewall allowlisting.");
        if ("webhook".equals(watch.getNotifyMethod()) && watch.getWebhookUrl() != null) {
            sendWebhook(SecretBox.decrypt(watch.getWebhookUrl()), title, result.summary + "\n\nRun `/watch useragent` to see the HTTP User-Agent for firewall allowlisting.");
            return;
        }
        if (jda != null && jda.getUserById(watch.getCreatorUserId()) != null) {
            jda.getUserById(watch.getCreatorUserId()).openPrivateChannel().queue(
                    channel -> channel.sendMessageEmbeds(embed.build()).queue(success -> {}, failure -> {}),
                    failure -> {}
            );
        }
    }

    private void sendWebhook(String webhookUrl, String title, String description) {
        try {
            JSONObject embed = new JSONObject()
                    .put("title", title)
                    .put("description", description);
            JSONObject payload = new JSONObject().put("embeds", new org.json.JSONArray().put(embed));
            Request request = new Request.Builder()
                    .url(webhookUrl)
                    .post(RequestBody.create(JSON, payload.toString()))
                    .build();
            try (Response ignored = HTTP.newCall(request).execute()) {
            }
        } catch (Exception ignored) {
        }
    }

    private boolean publicHost(String host) {
        if (host == null || "localhost".equalsIgnoreCase(host) || host.endsWith(".localhost") || host.endsWith(".local")) {
            return false;
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public String userAgent() {
        return userAgent;
    }

    public static class WatchResult {
        public final String status;
        public final String summary;

        public WatchResult(String status, String summary) {
            this.status = status;
            this.summary = summary;
        }
    }
}
