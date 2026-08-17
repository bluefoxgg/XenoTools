package com.bluefoxhost.services;

import com.bluefoxhost.util.LogHelper;
import io.github.cdimascio.dotenv.Dotenv;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.ScreenshotType;
import com.microsoft.playwright.options.WaitUntilState;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ScreenshotService {
    private static final Logger LOGGER = LogHelper.getLogger(ScreenshotService.class);
    private static final int VIEWPORT_WIDTH = 1280;
    private static final int VIEWPORT_HEIGHT = 900;
    private static final int MOBILE_VIEWPORT_WIDTH = 390;
    private static final int MOBILE_VIEWPORT_HEIGHT = 844;
    private static final double NAVIGATION_TIMEOUT_MS = 15000.0;
    private static final double SCREENSHOT_TIMEOUT_MS = 20000.0;
    private static final String INSTALL_HINT = "Run `mvn exec:java -e -D exec.mainClass=com.microsoft.playwright.CLI -D exec.args=\"install chromium\"`.";
    private static final String DEFAULT_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final String DEFAULT_MOBILE_USER_AGENT = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1";
    private static final String DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9";
    private static final String DEFAULT_TIMEZONE = "America/Chicago";
    private static final Set<String> BLOCKED_HOSTS = new HashSet<>(Arrays.asList(
            "pornhub.com",
            "xvideos.com",
            "xnxx.com",
            "xhamster.com",
            "redtube.com",
            "youporn.com",
            "onlyfans.com",
            "fansly.com",
            "chaturbate.com",
            "stripchat.com",
            "livejasmin.com",
            "brazzers.com"
    ));
    private static final String[] BLOCKED_TERMS = {
            "porn",
            "porno",
            "xxx",
            "xhamster",
            "sex",
            "adult",
            "hentai",
            "erotic",
            "camgirl",
            "camgirls",
            "onlyfans",
            "nsfw"
    };

    private final Semaphore renderPermit = new Semaphore(1);
    private final String userAgent;
    private final String mobileUserAgent;
    private final String acceptLanguage;
    private final String timezoneId;
    private Playwright playwright;
    private Browser browser;

    public ScreenshotService() {
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        this.userAgent = dotenv.get("SCREENSHOT_USER_AGENT", DEFAULT_USER_AGENT);
        this.mobileUserAgent = dotenv.get("SCREENSHOT_MOBILE_USER_AGENT", DEFAULT_MOBILE_USER_AGENT);
        this.acceptLanguage = dotenv.get("SCREENSHOT_ACCEPT_LANGUAGE", DEFAULT_ACCEPT_LANGUAGE);
        this.timezoneId = dotenv.get("SCREENSHOT_TIMEZONE", DEFAULT_TIMEZONE);
        Runtime.getRuntime().addShutdownHook(new Thread(this::close));
    }

    public CaptureResult capture(String url) {
        return capture(url, false);
    }

    public CaptureResult capture(String url, boolean allowPrivate) {
        return capture(url, allowPrivate, CaptureOptions.defaults());
    }

    public CaptureResult capture(String url, boolean allowPrivate, CaptureOptions options) {
        CaptureOptions normalizedOptions = options == null ? CaptureOptions.defaults() : options.normalized();
        boolean acquired = false;
        try {
            renderPermit.acquire();
            acquired = true;
            Browser activeBrowser = browser();
            AtomicReference<Failure> blockedFailure = new AtomicReference<>();
            try (BrowserContext context = activeBrowser.newContext(new Browser.NewContextOptions()
                    .setViewportSize(normalizedOptions.width(), normalizedOptions.height())
                    .setDeviceScaleFactor(1)
                    .setIsMobile(normalizedOptions.mobile())
                    .setHasTouch(normalizedOptions.mobile())
                    .setLocale(primaryLocale())
                    .setTimezoneId(timezoneId)
                    .setUserAgent(normalizedOptions.mobile() ? mobileUserAgent : userAgent)
                    .setExtraHTTPHeaders(browserHeaders(normalizedOptions.mobile())))) {
                context.setDefaultNavigationTimeout(NAVIGATION_TIMEOUT_MS);
                context.setDefaultTimeout(SCREENSHOT_TIMEOUT_MS);
                context.route("**/*", route -> routeRequest(route, route.request(), blockedFailure, allowPrivate));

                Page page = context.newPage();
                page.addInitScript("Object.defineProperty(navigator, 'webdriver', { get: () => undefined });");
                page.navigate(url, new Page.NavigateOptions()
                        .setTimeout(NAVIGATION_TIMEOUT_MS)
                        .setWaitUntil(normalizedOptions.waitUntilState()));
                Failure blocked = blockedFailure.get();
                if (blocked != null) {
                    return CaptureResult.failure(blocked);
                }

                String finalUrl = page.url();
                Failure finalFailure = validateHost(host(finalUrl), allowPrivate);
                if (finalFailure != null) {
                    return CaptureResult.failure(finalFailure);
                }

                if (!normalizedOptions.networkIdle()) {
                    try {
                        page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(3000.0));
                    } catch (Exception ignored) {
                        // Some pages keep connections open. DOMContentLoaded is enough for this command.
                    }
                }

                if (normalizedOptions.delaySeconds() > 0) {
                    page.waitForTimeout(normalizedOptions.delaySeconds() * 1000.0);
                }

                blocked = blockedFailure.get();
                if (blocked != null) {
                    return CaptureResult.failure(blocked);
                }

                byte[] bytes = page.screenshot(new Page.ScreenshotOptions()
                        .setType(ScreenshotType.PNG)
                        .setFullPage(normalizedOptions.fullPage())
                        .setTimeout(SCREENSHOT_TIMEOUT_MS));
                return CaptureResult.success(bytes, finalUrl);
            } catch (Exception e) {
                Failure blocked = blockedFailure.get();
                if (blocked != null) {
                    return CaptureResult.failure(blocked);
                }
                throw e;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CaptureResult.failure(Failure.FAILED);
        } catch (BrowserUnavailableException e) {
            LOGGER.log(Level.WARNING, "Chromium is unavailable for screenshots. " + INSTALL_HINT, e);
            return CaptureResult.failure(Failure.BROWSER_UNAVAILABLE);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to capture screenshot for " + url, e);
            if (isTimeout(e)) {
                return CaptureResult.failure(Failure.TIMEOUT);
            }
            return CaptureResult.failure(Failure.FAILED);
        } finally {
            if (acquired) {
                renderPermit.release();
            }
        }
    }

    private synchronized Browser browser() {
        try {
            if (playwright == null) {
                playwright = Playwright.create();
            }
            if (browser == null || !browser.isConnected()) {
                browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
            }
            return browser;
        } catch (Exception e) {
            throw new BrowserUnavailableException(e);
        }
    }

    private Map<String, String> browserHeaders(boolean mobile) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept-Language", acceptLanguage);
        headers.put("Upgrade-Insecure-Requests", "1");
        if (mobile) {
            headers.put("Sec-CH-UA-Mobile", "?1");
            headers.put("Sec-CH-UA-Platform", "\"iOS\"");
        } else {
            headers.put("Sec-CH-UA", "\"Chromium\";v=\"124\", \"Google Chrome\";v=\"124\", \"Not-A.Brand\";v=\"99\"");
            headers.put("Sec-CH-UA-Mobile", "?0");
            headers.put("Sec-CH-UA-Platform", "\"Windows\"");
        }
        return headers;
    }

    private String primaryLocale() {
        int commaIndex = acceptLanguage.indexOf(',');
        if (commaIndex > 0) {
            return acceptLanguage.substring(0, commaIndex).trim();
        }
        return acceptLanguage.trim().isEmpty() ? "en-US" : acceptLanguage.trim();
    }

    private void routeRequest(Route route, Request request, AtomicReference<Failure> blockedFailure, boolean allowPrivate) {
        Failure failure = validateHost(host(request.url()), allowPrivate);
        if (failure != null) {
            blockedFailure.compareAndSet(null, failure);
            route.abort();
            return;
        }
        route.resume();
    }

    private Failure validateHost(String host, boolean allowPrivate) {
        if (host == null) {
            return Failure.PRIVATE_HOST;
        }
        if (isBlockedAdultHost(host)) {
            return Failure.BLOCKED_SITE;
        }
        if (!allowPrivate && !isPublicHost(host)) {
            return Failure.PRIVATE_HOST;
        }
        return null;
    }

    private boolean isBlockedAdultHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        for (String blockedHost : BLOCKED_HOSTS) {
            if (normalized.equals(blockedHost) || normalized.endsWith("." + blockedHost)) {
                return true;
            }
        }
        for (String term : BLOCKED_TERMS) {
            if (normalized.contains(term)) {
                return true;
            }
        }
        return false;
    }

    private String host(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                return null;
            }
            String host = uri.getHost();
            if (host == null || host.trim().isEmpty()) {
                return null;
            }
            return IDN.toASCII(host.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isPublicHost(String host) {
        if ("localhost".equals(host) || host.endsWith(".localhost") || host.endsWith(".local")) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return false;
            }
            for (InetAddress address : addresses) {
                if (!isPublicAddress(address)) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isPublicAddress(InetAddress address) {
        if (address == null
                || address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        if (address instanceof Inet4Address) {
            byte[] bytes = address.getAddress();
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            int third = bytes[2] & 0xff;
            if (first == 0 || first == 10 || first == 127 || first >= 224) return false;
            if (first == 100 && second >= 64 && second <= 127) return false;
            if (first == 169 && second == 254) return false;
            if (first == 172 && second >= 16 && second <= 31) return false;
            if (first == 192 && second == 168) return false;
            if (first == 192 && second == 0 && (third == 0 || third == 2)) return false;
            if (first == 198 && (second == 18 || second == 19 || (second == 51 && third == 100))) return false;
            return !(first == 203 && second == 0 && third == 113);
        }
        if (address instanceof Inet6Address) {
            byte[] bytes = address.getAddress();
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            if ((first & 0xfe) == 0xfc) return false;
            return !(first == 0x20 && second == 0x01 && (bytes[2] & 0xff) == 0x0d && (bytes[3] & 0xff) == 0xb8);
        }
        return false;
    }

    private boolean isTimeout(Exception e) {
        String message = e.getMessage();
        return message != null && message.toLowerCase(Locale.ROOT).contains("timeout");
    }

    private synchronized void close() {
        try {
            if (browser != null) {
                browser.close();
            }
        } catch (Exception ignored) {
        }
        try {
            if (playwright != null) {
                playwright.close();
            }
        } catch (Exception ignored) {
        }
    }

    public enum Failure {
        BLOCKED_SITE,
        PRIVATE_HOST,
        TIMEOUT,
        BROWSER_UNAVAILABLE,
        FAILED
    }

    public static class CaptureOptions {
        private final String viewport;
        private final String waitMode;
        private final int delaySeconds;
        private final boolean fullPage;

        public CaptureOptions(String viewport, String waitMode, int delaySeconds, boolean fullPage) {
            this.viewport = viewport;
            this.waitMode = waitMode;
            this.delaySeconds = delaySeconds;
            this.fullPage = fullPage;
        }

        public static CaptureOptions defaults() {
            return new CaptureOptions("desktop", "domcontent", 0, false);
        }

        private CaptureOptions normalized() {
            String normalizedViewport = "mobile".equalsIgnoreCase(viewport) ? "mobile" : "desktop";
            String normalizedWaitMode = "networkidle".equalsIgnoreCase(waitMode) ? "networkidle" : "domcontent";
            int normalizedDelay = Math.max(0, Math.min(5, delaySeconds));
            return new CaptureOptions(normalizedViewport, normalizedWaitMode, normalizedDelay, fullPage);
        }

        public String viewport() {
            return viewport;
        }

        public String waitMode() {
            return waitMode;
        }

        public int delaySeconds() {
            return delaySeconds;
        }

        public boolean fullPage() {
            return fullPage;
        }

        private boolean mobile() {
            return "mobile".equals(viewport);
        }

        private boolean networkIdle() {
            return "networkidle".equals(waitMode);
        }

        private int width() {
            return mobile() ? MOBILE_VIEWPORT_WIDTH : VIEWPORT_WIDTH;
        }

        private int height() {
            return mobile() ? MOBILE_VIEWPORT_HEIGHT : VIEWPORT_HEIGHT;
        }

        private WaitUntilState waitUntilState() {
            return networkIdle() ? WaitUntilState.NETWORKIDLE : WaitUntilState.DOMCONTENTLOADED;
        }
    }

    public static class CaptureResult {
        private final byte[] bytes;
        private final String finalUrl;
        private final Failure failure;

        private CaptureResult(byte[] bytes, String finalUrl, Failure failure) {
            this.bytes = bytes;
            this.finalUrl = finalUrl;
            this.failure = failure;
        }

        public static CaptureResult success(byte[] bytes, String finalUrl) {
            return new CaptureResult(bytes, finalUrl, null);
        }

        public static CaptureResult failure(Failure failure) {
            return new CaptureResult(null, "", failure);
        }

        public boolean success() {
            return failure == null;
        }

        public byte[] bytes() {
            return bytes;
        }

        public String finalUrl() {
            return finalUrl;
        }

        public Failure failure() {
            return failure;
        }
    }

    private static class BrowserUnavailableException extends RuntimeException {
        private BrowserUnavailableException(Throwable cause) {
            super(cause);
        }
    }
}
