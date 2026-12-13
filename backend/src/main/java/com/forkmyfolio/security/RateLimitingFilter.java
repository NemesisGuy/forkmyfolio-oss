package com.forkmyfolio.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Filter that implements rate limiting for sensitive endpoints using Bucket4j.
 * It differentiates between anonymous (guest) and authenticated users.
 *
 * <p>
 * The bucket map is bounded to prevent unbounded memory growth from spoofed
 * client identifiers (e.g. random {@code CF-Connecting-IP} / {@code X-Forwarded-For}
 * values). Only proxy headers from trusted (loopback/private) peers are honoured.
 */
@Slf4j
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    /** Hard cap on the number of distinct rate-limit buckets kept in memory. */
    static final int MAX_BUCKETS = 10_000;

    // Defaults are the previously hardcoded budgets. They are kept as constants
    // so the field initializers (unit tests without Spring) and the fallback for
    // invalid @Value input can never drift apart. Behaviour is unchanged when
    // no app.rate-limit.* property is set.
    private static final int DEFAULT_AUTH_CAPACITY = 120;
    private static final int DEFAULT_AUTH_REFILL = 120;
    private static final int DEFAULT_AUTH_REFILL_MINUTES = 5;

    private static final int DEFAULT_GUEST_GENERAL_CAPACITY = 1000;
    private static final int DEFAULT_GUEST_GENERAL_REFILL = 1000;
    private static final int DEFAULT_GUEST_GENERAL_REFILL_MINUTES = 1;

    private static final int DEFAULT_GUEST_DOWNLOAD_CAPACITY = 50;
    private static final int DEFAULT_GUEST_DOWNLOAD_REFILL = 50;
    private static final int DEFAULT_GUEST_DOWNLOAD_REFILL_HOURS = 1;

    private static final int DEFAULT_AUTH_GENERAL_CAPACITY = 2000;
    private static final int DEFAULT_AUTH_GENERAL_REFILL = 2000;
    private static final int DEFAULT_AUTH_GENERAL_REFILL_MINUTES = 1;

    private static final int DEFAULT_AUTH_DOWNLOAD_CAPACITY = 100;
    private static final int DEFAULT_AUTH_DOWNLOAD_REFILL = 100;
    private static final int DEFAULT_AUTH_DOWNLOAD_REFILL_HOURS = 1;

    // Analytics (DEF-1): reporting endpoints are cached server-side; a modest
    // budget per identity is plenty for dashboard polling and blocks abuse
    // from reaching the external provider.
    private static final int DEFAULT_GUEST_ANALYTICS_CAPACITY = 30;
    private static final int DEFAULT_GUEST_ANALYTICS_REFILL = 30;
    private static final int DEFAULT_GUEST_ANALYTICS_REFILL_MINUTES = 1;
    private static final int DEFAULT_AUTH_ANALYTICS_CAPACITY = 60;
    private static final int DEFAULT_AUTH_ANALYTICS_REFILL = 60;
    private static final int DEFAULT_AUTH_ANALYTICS_REFILL_MINUTES = 1;

    private final Map<String, Bucket> buckets = Collections.synchronizedMap(
            new LinkedHashMap<String, Bucket>(1024, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
                    return size() > MAX_BUCKETS;
                }
            });

    // v1.2.11 SECURITY: /auth/** was previously unthrottled (brute-force and
    // registration-abuse surface). Defaults allow ~24 auth calls/minute per
    // client IP with 4x headroom over a full e2e suite run; tunable by env,
    // no secrets involved.
    @Value("${app.rate-limit.auth-capacity:120}")
    private int authCapacity = DEFAULT_AUTH_CAPACITY;

    @Value("${app.rate-limit.auth-refill:120}")
    private int authRefill = DEFAULT_AUTH_REFILL;

    @Value("${app.rate-limit.auth-refill-minutes:5}")
    private int authRefillMinutes = DEFAULT_AUTH_REFILL_MINUTES;

    // Guest public API: 1000 requests/minute (relaxed for testing).
    @Value("${app.rate-limit.guest-general-capacity:1000}")
    private int guestGeneralCapacity = DEFAULT_GUEST_GENERAL_CAPACITY;

    @Value("${app.rate-limit.guest-general-refill:1000}")
    private int guestGeneralRefill = DEFAULT_GUEST_GENERAL_REFILL;

    @Value("${app.rate-limit.guest-general-refill-minutes:1}")
    private int guestGeneralRefillMinutes = DEFAULT_GUEST_GENERAL_REFILL_MINUTES;

    // Guest downloads: 50/hour, bucketed per portfolio slug.
    @Value("${app.rate-limit.guest-download-capacity:50}")
    private int guestDownloadCapacity = DEFAULT_GUEST_DOWNLOAD_CAPACITY;

    @Value("${app.rate-limit.guest-download-refill:50}")
    private int guestDownloadRefill = DEFAULT_GUEST_DOWNLOAD_REFILL;

    @Value("${app.rate-limit.guest-download-refill-hours:1}")
    private int guestDownloadRefillHours = DEFAULT_GUEST_DOWNLOAD_REFILL_HOURS;

    // Authenticated public API: 2000 requests/minute, 100 downloads/hour.
    @Value("${app.rate-limit.auth-general-capacity:2000}")
    private int authGeneralCapacity = DEFAULT_AUTH_GENERAL_CAPACITY;

    @Value("${app.rate-limit.auth-general-refill:2000}")
    private int authGeneralRefill = DEFAULT_AUTH_GENERAL_REFILL;

    @Value("${app.rate-limit.auth-general-refill-minutes:1}")
    private int authGeneralRefillMinutes = DEFAULT_AUTH_GENERAL_REFILL_MINUTES;

    @Value("${app.rate-limit.auth-download-capacity:100}")
    private int authDownloadCapacity = DEFAULT_AUTH_DOWNLOAD_CAPACITY;

    @Value("${app.rate-limit.auth-download-refill:100}")
    private int authDownloadRefill = DEFAULT_AUTH_DOWNLOAD_REFILL;

    @Value("${app.rate-limit.auth-download-refill-hours:1}")
    private int authDownloadRefillHours = DEFAULT_AUTH_DOWNLOAD_REFILL_HOURS;

    @Value("${app.rate-limit.guest-analytics-capacity:30}")
    private int guestAnalyticsCapacity = DEFAULT_GUEST_ANALYTICS_CAPACITY;

    @Value("${app.rate-limit.guest-analytics-refill:30}")
    private int guestAnalyticsRefill = DEFAULT_GUEST_ANALYTICS_REFILL;

    @Value("${app.rate-limit.guest-analytics-refill-minutes:1}")
    private int guestAnalyticsRefillMinutes = DEFAULT_GUEST_ANALYTICS_REFILL_MINUTES;

    @Value("${app.rate-limit.auth-analytics-capacity:60}")
    private int authAnalyticsCapacity = DEFAULT_AUTH_ANALYTICS_CAPACITY;

    @Value("${app.rate-limit.auth-analytics-refill:60}")
    private int authAnalyticsRefill = DEFAULT_AUTH_ANALYTICS_REFILL;

    @Value("${app.rate-limit.auth-analytics-refill-minutes:1}")
    private int authAnalyticsRefillMinutes = DEFAULT_AUTH_ANALYTICS_REFILL_MINUTES;

    /** A non-positive budget would either throw at bucket creation or behave
     * like an unlimited/zero bucket; fall back to the documented default. */
    private static int positiveOrDefault(int value, int defaultValue) {
        return value > 0 ? value : defaultValue;
    }

    private static Bandwidth bandwidth(int capacity, int defaultCapacity,
                                       int refill, int defaultRefill,
                                       int period, int defaultPeriod, boolean hours) {
        int safePeriod = positiveOrDefault(period, defaultPeriod);
        return Bandwidth.classic(positiveOrDefault(capacity, defaultCapacity),
                Refill.greedy(positiveOrDefault(refill, defaultRefill),
                        hours ? Duration.ofHours(safePeriod) : Duration.ofMinutes(safePeriod)));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        // Determine if this is a download request or a general public API request
        // Phase 0.19: /cover-letter is a PDF download endpoint and shares the
        // download budget with /pdf, /markdown and /vcard.
        boolean isDownload = path.contains("/pdf") || path.contains("/markdown") || path.contains("/vcard")
                || path.contains("/cover-letter") || path.contains("/backup");
        boolean isPublicPortfolio = path.startsWith("/api/v1/portfolios");
        // DEF-1: analytics endpoints get their own tighter budget — they proxy
        // to an external provider and are cached server-side, so bursts are
        // pointless and abusive volume must not reach Umami.
        boolean isAnalytics = path.startsWith("/api/v1/me/analytics")
                || path.startsWith("/api/v1/admin/analytics")
                || path.startsWith("/api/v1/public/analytics");
        // v1.2.11 SECURITY: these are the unauthenticated credential/account
        // endpoints that used to bypass the filter entirely.
        // /refresh-token is deliberately NOT here: every SPA page load probes
        // it, and it only consumes a server-issued random UUID (no brute-force
        // value). Including it would exhaust one shared bucket mid-e2e.
        boolean isAuthRoute = "POST".equalsIgnoreCase(request.getMethod()) && (
                path.equals("/api/v1/auth/login")
                        || path.equals("/api/v1/auth/register")
                        || path.equals("/api/v1/auth/guest-login"));

        if (!isAuthRoute && !isPublicPortfolio && !isAnalytics
                && !path.startsWith("/api/v1/me/portfolio/download")) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = resolveKey(request, isDownload, isAnalytics, path, isAuthRoute);
        Bucket bucket = buckets.computeIfAbsent(key,
                k -> createNewBucket(isDownload, isAnalytics, isAuthRoute));

        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
        } else {
            log.warn("Rate limit exceeded for key: {} on path: {}", key, path);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\": \"Too many requests\", \"message\": \"Rate limit exceeded. Please try again later.\"}");
        }
    }

    private String resolveKey(HttpServletRequest request, boolean isDownload, boolean isAnalytics, String path, boolean isAuthRoute) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        // §27c: analytics MUST NOT share the GEN: namespace with general
        // traffic — buckets are created computeIfAbsent-style from the FIRST
        // request's type, so a tracking-config call landing first on a fresh
        // IP created the tiny analytics bucket (30/min) for ALL general
        // requests from that IP (and vice versa: analytics escaped its tight
        // budget behind a general bucket). Separate ANA: namespace fixes both.
        String prefix = isAuthRoute ? "AUTH-IP:" : (isDownload ? "DL:" : (isAnalytics ? "ANA:" : "GEN:"));

        // Auth endpoints are ALWAYS keyed by client IP, never by a principal:
        // a stale SecurityContext from another request must not let a caller
        // switch buckets mid-burst.
        if (isAuthRoute) {
            return prefix + resolveClientIp(request);
        }

        String identifier;
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            identifier = "AUTH:" + auth.getName();
        } else {
            identifier = "GUEST:" + resolveClientIp(request);
        }

        // SENIOR IMPROVEMENT: For downloads, include the portfolio slug in the key.
        // This ensures that a user can download 5 different portfolios' PDFs,
        // but can't nuke the download limit for everyone by spamming one.
        if (isDownload) {
            String slug = extractSlug(path);
            return prefix + identifier + ":" + (slug != null ? slug : "global");
        }

        return prefix + identifier;
    }

    /**
     * Resolves the real client IP.
     *
     * <p>
     * Proxy headers are honoured ONLY when the direct peer is trusted
     * (loopback/private — i.e. the bundled nginx/docker network). From a
     * multi-value {@code X-Forwarded-For} we take the <b>last</b> entry: nginx
     * appends the real peer itself, while anything to the left is
     * client-supplied and therefore forgeable. {@code CF-Connecting-IP} is
     * ignored entirely (a client can set that header directly). From a public
     * peer we use {@code getRemoteAddr()} only — no headers at all.
     *
     * <p>Trade-off: behind Docker NAT every visitor shares the nginx peer IP,
     * so the bucket is per-host rather than per-visitor. That is conservative
     * (no bypass) and the auth budget is sized accordingly.
     */
    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isTrustedProxy(remoteAddr)) {
            // nginx appends the real peer as the LAST XFF entry. Anything to
            // the left came from the client and must be ignored (v1.2.11).
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] parts = xff.split(",");
                String last = parts[parts.length - 1].trim();
                if (!last.isEmpty()) {
                    return last;
                }
            }
        }

        // Direct/public peer (or no usable proxy header): never trust headers.
        return remoteAddr;
    }

    private boolean isTrustedProxy(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            // Preserve behaviour for unit tests / direct invocation without a peer.
            return true;
        }
        try {
            InetAddress addr = InetAddress.getByName(remoteAddr);
            return addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress();
        } catch (Exception e) {
            return false;
        }
    }

    private String extractSlug(String path) {
        // Path pattern: /api/v1/portfolios/{slug}/...
        if (path.startsWith("/api/v1/portfolios/")) {
            String sub = path.substring("/api/v1/portfolios/".length());
            int nextSlash = sub.indexOf("/");
            return nextSlash != -1 ? sub.substring(0, nextSlash) : sub;
        }
        return null;
    }

    private Bucket createNewBucket(boolean isDownload, boolean isAnalytics, boolean isAuthRoute) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAuthenticated = (auth != null && auth.isAuthenticated()
                && !"anonymousUser".equals(auth.getPrincipal()));

        Bandwidth limit;
        if (isAuthRoute) {
            // Credential/account endpoints: independent per-IP budget.
            limit = bandwidth(authCapacity, DEFAULT_AUTH_CAPACITY,
                    authRefill, DEFAULT_AUTH_REFILL,
                    authRefillMinutes, DEFAULT_AUTH_REFILL_MINUTES, false);
        } else if (isAnalytics) {
            // Analytics proxy endpoints: modest per-identity budget (server-side
            // caching makes higher rates pointless).
            limit = isAuthenticated
                    ? bandwidth(authAnalyticsCapacity, DEFAULT_AUTH_ANALYTICS_CAPACITY,
                            authAnalyticsRefill, DEFAULT_AUTH_ANALYTICS_REFILL,
                            authAnalyticsRefillMinutes, DEFAULT_AUTH_ANALYTICS_REFILL_MINUTES, false)
                    : bandwidth(guestAnalyticsCapacity, DEFAULT_GUEST_ANALYTICS_CAPACITY,
                            guestAnalyticsRefill, DEFAULT_GUEST_ANALYTICS_REFILL,
                            guestAnalyticsRefillMinutes, DEFAULT_GUEST_ANALYTICS_REFILL_MINUTES, false);
        } else if (isDownload) {
            limit = isAuthenticated
                    ? bandwidth(authDownloadCapacity, DEFAULT_AUTH_DOWNLOAD_CAPACITY,
                            authDownloadRefill, DEFAULT_AUTH_DOWNLOAD_REFILL,
                            authDownloadRefillHours, DEFAULT_AUTH_DOWNLOAD_REFILL_HOURS, true)
                    : bandwidth(guestDownloadCapacity, DEFAULT_GUEST_DOWNLOAD_CAPACITY,
                            guestDownloadRefill, DEFAULT_GUEST_DOWNLOAD_REFILL,
                            guestDownloadRefillHours, DEFAULT_GUEST_DOWNLOAD_REFILL_HOURS, true);
        } else {
            limit = isAuthenticated
                    ? bandwidth(authGeneralCapacity, DEFAULT_AUTH_GENERAL_CAPACITY,
                            authGeneralRefill, DEFAULT_AUTH_GENERAL_REFILL,
                            authGeneralRefillMinutes, DEFAULT_AUTH_GENERAL_REFILL_MINUTES, false)
                    : bandwidth(guestGeneralCapacity, DEFAULT_GUEST_GENERAL_CAPACITY,
                            guestGeneralRefill, DEFAULT_GUEST_GENERAL_REFILL,
                            guestGeneralRefillMinutes, DEFAULT_GUEST_GENERAL_REFILL_MINUTES, false);
        }

        return Bucket.builder()
                .addLimit(limit)
                .build();
    }
}
