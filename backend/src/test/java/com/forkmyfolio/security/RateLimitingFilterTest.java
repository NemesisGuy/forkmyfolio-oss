package com.forkmyfolio.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class RateLimitingFilterTest {

    private RateLimitingFilter rateLimitingFilter;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private FilterChain filterChain;

    @Mock
    private SecurityContext securityContext;

    @Mock
    private Authentication authentication;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        rateLimitingFilter = new RateLimitingFilter();
        SecurityContextHolder.setContext(securityContext);
    }

    @Test
    void testGuestGeneralRateLimitExceeded() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe");
        when(request.getRemoteAddr()).thenReturn("192.168.1.1");
        when(securityContext.getAuthentication()).thenReturn(null);

        // Mock response writer
        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        when(response.getWriter()).thenReturn(printWriter);

        // Guest general limit is 1000/min with a greedy refill, so a fast burst
        // will eventually hit the ceiling. Verify that requests DO get blocked.
        for (int i = 0; i < 3000; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }

        // Some requests must have been rejected at this volume.
        verify(response, atLeastOnce()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, atMost(3000)).doFilter(request, response);
    }

    @Test
    void testCfHeaderFromPublicPeerIsIgnored() throws ServletException, IOException {
        // v1.2.11 SECURITY: CF-Connecting-IP is CLIENT-supplied — a public
        // peer must never be able to pick a fresh bucket with it.
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe");
        when(request.getRemoteAddr()).thenReturn("172.68.0.1"); // public peer
        when(request.getHeader("CF-Connecting-IP")).thenReturn("203.0.113.1");
        when(securityContext.getAuthentication()).thenReturn(null);

        rateLimitingFilter.doFilter(request, response, filterChain);
        when(request.getHeader("CF-Connecting-IP")).thenReturn("203.0.113.2");
        rateLimitingFilter.doFilter(request, response, filterChain);

        // Both requests share the peer-IP bucket (not two attacker-chosen ones).
        verify(filterChain, times(2)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void testXForwardedForFallback() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe");
        when(request.getHeader("CF-Connecting-IP")).thenReturn(null);
        when(request.getHeader("X-Forwarded-For")).thenReturn("1.1.1.1, 2.2.2.2");
        when(securityContext.getAuthentication()).thenReturn(null);

        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testDownloadSlugIsolation() throws ServletException, IOException {
        // User A downloads Jane's PDF 5 times -> limited
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe/pdf");
        when(request.getRemoteAddr()).thenReturn("192.168.1.5");
        when(securityContext.getAuthentication()).thenReturn(null);

        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        when(response.getWriter()).thenReturn(printWriter);

        for (int i = 0; i < 400; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }

        // 401st download for Jane is blocked
        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        // BUT, 1st download for John should STILL work (isolation)
        reset(response);
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/john-smith/pdf");
        rateLimitingFilter.doFilter(request, response, filterChain);

        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(401)).doFilter(request, response);
    }

    @Test
    void testGuestDownloadRateLimitExceeded() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe/pdf");
        when(request.getRemoteAddr()).thenReturn("192.168.1.1");
        when(securityContext.getAuthentication()).thenReturn(null);

        // Mock response writer
        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        when(response.getWriter()).thenReturn(printWriter);

        // Exhaust the bucket (guest download limit is 400 per 10 minutes, §27n)
        for (int i = 0; i < 400; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }

        // The 401st request should be blocked
        rateLimitingFilter.doFilter(request, response, filterChain);

        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(400)).doFilter(request, response);
    }

    @Test
    void testAuthenticatedUserHigherLimit() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe");
        when(request.getRemoteAddr()).thenReturn("192.168.1.1");

        // Mock authenticated user
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getName()).thenReturn("user@example.com");
        when(authentication.getPrincipal()).thenReturn("user@example.com");

        // Authenticated users have 100 requests limit
        for (int i = 0; i < 50; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }

        // Should still be allowed after 50 requests
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(50)).doFilter(request, response);
    }

    // ------------------------------------------------------------------
    // v1.2.11 SECURITY: auth routes were completely unthrottled, and
    // client-supplied IP headers could be used to choose a fresh bucket.
    // ------------------------------------------------------------------

    private void stubWriter() throws IOException {
        when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
    }

    @Test
    void authLogin_exhaustsAtCapacity_andIgnoresPrincipal() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");
        when(request.getMethod()).thenReturn("POST");
        when(request.getRemoteAddr()).thenReturn("203.0.113.10");
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getName()).thenReturn("alice@example.com");
        when(authentication.getPrincipal()).thenReturn("alice@example.com");
        stubWriter();

        for (int i = 0; i < 120; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        verify(filterChain, times(120)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        rateLimitingFilter.doFilter(request, response, filterChain); // 121st
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(120)).doFilter(request, response);
    }

    @Test
    void authRoutesShareOnePerIpBucket() throws ServletException, IOException {
        stubWriter();
        when(request.getMethod()).thenReturn("POST");
        when(request.getRemoteAddr()).thenReturn("203.0.113.11");
        when(securityContext.getAuthentication()).thenReturn(null);

        String[] routes = {"/api/v1/auth/login", "/api/v1/auth/register",
                "/api/v1/auth/guest-login"};
        for (int i = 0; i < 40; i++) {
            for (String route : routes) {
                when(request.getRequestURI()).thenReturn(route);
                rateLimitingFilter.doFilter(request, response, filterChain);
            }
        }
        verify(filterChain, times(120)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");
        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void authBucketIsPerClientIp() throws ServletException, IOException {
        stubWriter();
        when(request.getMethod()).thenReturn("POST");
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");
        when(securityContext.getAuthentication()).thenReturn(null);

        when(request.getRemoteAddr()).thenReturn("203.0.113.20");
        for (int i = 0; i < 120; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        clearInvocations(response);
        stubWriter();

        // A different client IP gets its own bucket.
        when(request.getRemoteAddr()).thenReturn("203.0.113.21");
        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void spoofedProxyHeadersCannotResetAuthBucket() throws ServletException, IOException {
        stubWriter();
        when(request.getMethod()).thenReturn("POST");
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");
        when(request.getRemoteAddr()).thenReturn("192.168.1.9"); // trusted proxy
        when(request.getHeader("X-Forwarded-For")).thenReturn("1.2.3.4, 192.168.1.9");
        when(request.getHeader("CF-Connecting-IP")).thenReturn("9.9.9.9");
        when(securityContext.getAuthentication()).thenReturn(null);

        for (int i = 0; i < 120; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        // Attacker flips BOTH client-controlled headers, but nginx-appended
        // rightmost XFF entry is unchanged: still the same exhausted bucket.
        when(request.getHeader("X-Forwarded-For")).thenReturn("8.8.8.8, 192.168.1.9");
        when(request.getHeader("CF-Connecting-IP")).thenReturn("7.7.7.7");
        clearInvocations(response);
        stubWriter();
        rateLimitingFilter.doFilter(request, response, filterChain);

        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void nonAuthAuthPathsAreNotLimited() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/auth/logout");
        when(request.getMethod()).thenReturn("POST");
        when(securityContext.getAuthentication()).thenReturn(null);

        for (int i = 0; i < 5; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        verify(filterChain, times(5)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    // ------------------------------------------------------------------
    // Configurable budgets: defaults must be byte-for-byte the old hardcoded
    // values; overrides must move the 429 threshold; invalid values must fall
    // back to the defaults instead of becoming zero/unlimited.
    // ------------------------------------------------------------------

    private void stubAuthenticated(String principal) {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getName()).thenReturn(principal);
        when(authentication.getPrincipal()).thenReturn(principal);
    }

    /** Sends capacity+1 requests and asserts exactly the first `capacity`
     * ones pass while the next one gets a 429. */
    private void assertExhaustedAt(int capacity) throws ServletException, IOException {
        stubWriter();
        for (int i = 0; i < capacity; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        verify(filterChain, times(capacity)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        rateLimitingFilter.doFilter(request, response, filterChain); // capacity+1
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(capacity)).doFilter(request, response);
    }

    @Test
    void defaultsMatchPreviouslyHardcodedBudgets() {
        // The 1000/2000-per-minute buckets refill during a tight loop, so pin
        // their defaults by value (deterministic) rather than by an exact 429
        // request number. Smaller budgets are pinned behaviourally below.
        assertEquals(120, ReflectionTestUtils.getField(rateLimitingFilter, "authCapacity"));
        assertEquals(120, ReflectionTestUtils.getField(rateLimitingFilter, "authRefill"));
        assertEquals(5, ReflectionTestUtils.getField(rateLimitingFilter, "authRefillMinutes"));

        assertEquals(1000, ReflectionTestUtils.getField(rateLimitingFilter, "guestGeneralCapacity"));
        assertEquals(1000, ReflectionTestUtils.getField(rateLimitingFilter, "guestGeneralRefill"));
        assertEquals(1, ReflectionTestUtils.getField(rateLimitingFilter, "guestGeneralRefillMinutes"));

        assertEquals(400, ReflectionTestUtils.getField(rateLimitingFilter, "guestDownloadCapacity"));
        assertEquals(400, ReflectionTestUtils.getField(rateLimitingFilter, "guestDownloadRefill"));
        assertEquals(10, ReflectionTestUtils.getField(rateLimitingFilter, "guestDownloadRefillMinutes"));

        assertEquals(2000, ReflectionTestUtils.getField(rateLimitingFilter, "authGeneralCapacity"));
        assertEquals(2000, ReflectionTestUtils.getField(rateLimitingFilter, "authGeneralRefill"));
        assertEquals(1, ReflectionTestUtils.getField(rateLimitingFilter, "authGeneralRefillMinutes"));

        assertEquals(100, ReflectionTestUtils.getField(rateLimitingFilter, "authDownloadCapacity"));
        assertEquals(100, ReflectionTestUtils.getField(rateLimitingFilter, "authDownloadRefill"));
        assertEquals(60, ReflectionTestUtils.getField(rateLimitingFilter, "authDownloadRefillMinutes"));

        assertEquals(30, ReflectionTestUtils.getField(rateLimitingFilter, "guestAnalyticsCapacity"));
        assertEquals(30, ReflectionTestUtils.getField(rateLimitingFilter, "guestAnalyticsRefill"));
        assertEquals(1, ReflectionTestUtils.getField(rateLimitingFilter, "guestAnalyticsRefillMinutes"));

        assertEquals(60, ReflectionTestUtils.getField(rateLimitingFilter, "authAnalyticsCapacity"));
        assertEquals(60, ReflectionTestUtils.getField(rateLimitingFilter, "authAnalyticsRefill"));
        assertEquals(1, ReflectionTestUtils.getField(rateLimitingFilter, "authAnalyticsRefillMinutes"));
    }

    @Test
    void defaultGuestAnalyticsBudgetIsStill30PerMinute() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/me/analytics/overview");
        when(request.getRemoteAddr()).thenReturn("192.168.20.3");
        when(securityContext.getAuthentication()).thenReturn(null);

        assertExhaustedAt(30);
    }

    @Test
    void defaultAuthAnalyticsBudgetIsStill60PerMinute() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/admin/analytics/summary");
        when(request.getRemoteAddr()).thenReturn("192.168.20.4");
        stubAuthenticated("default-analytics@example.com");

        assertExhaustedAt(60);
    }

    @Test
    void defaultAuthDownloadBudgetIsStill100PerHour() throws ServletException, IOException {
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/default-auth-download/pdf");
        when(request.getRemoteAddr()).thenReturn("192.168.20.5");
        stubAuthenticated("default-download@example.com");

        assertExhaustedAt(100);
    }

    @Test
    void overriddenAnalyticsCapacityChanges429Threshold() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsCapacity", 3);
        when(request.getRequestURI()).thenReturn("/api/v1/me/analytics/overview");
        when(request.getRemoteAddr()).thenReturn("192.168.21.1");
        when(securityContext.getAuthentication()).thenReturn(null);

        assertExhaustedAt(3);
    }

    @Test
    void overriddenDownloadCapacityChanges429Threshold() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadCapacity", 2);
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/override-download/pdf");
        when(request.getRemoteAddr()).thenReturn("192.168.21.2");
        when(securityContext.getAuthentication()).thenReturn(null);

        assertExhaustedAt(2);
    }

    @Test
    void nonPositiveAnalyticsValuesFallBackToDefaults() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsCapacity", 0);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsRefill", -1);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsRefillMinutes", 0);
        when(request.getRequestURI()).thenReturn("/api/v1/me/analytics/overview");
        when(request.getRemoteAddr()).thenReturn("192.168.22.1");
        when(securityContext.getAuthentication()).thenReturn(null);

        assertExhaustedAt(30);
    }

    @Test
    void nonPositiveAuthValuesFallBackToDefaults() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "authCapacity", -1);
        ReflectionTestUtils.setField(rateLimitingFilter, "authRefill", 0);
        ReflectionTestUtils.setField(rateLimitingFilter, "authRefillMinutes", 0);
        when(request.getRequestURI()).thenReturn("/api/v1/auth/login");
        when(request.getMethod()).thenReturn("POST");
        when(request.getRemoteAddr()).thenReturn("203.0.113.77");
        when(securityContext.getAuthentication()).thenReturn(null);

        assertExhaustedAt(120);
    }

    // §27c (2026-12-13): analytics and general requests shared the GEN: bucket
    // key, so whichever type hit a fresh IP first fixed that bucket's budget
    // for both — a tracking-config call landing first created the tiny
    // 30/min analytics bucket for ALL general traffic from that IP
    // ("Unable to Load Projects" e2e/prod failures), and vice versa let
    // analytics escape its tight budget behind a general bucket.
    @Test
    void analyticsFirstRequest_doesNotShrinkGeneralBucketForSameIp() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestGeneralCapacity", 100000);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestGeneralRefill", 100000);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsCapacity", 30);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsRefill", 30);
        when(request.getRemoteAddr()).thenReturn("192.168.1.50");
        when(securityContext.getAuthentication()).thenReturn(null);
        StringWriter stringWriter = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(stringWriter));

        // Analytics lands first (creates the ANA: bucket).
        when(request.getRequestURI()).thenReturn("/api/v1/public/analytics/jane/tracking-config");
        rateLimitingFilter.doFilter(request, response, filterChain);

        // 200 general requests from the same IP must ALL pass (general budget,
        // not the 30/min analytics budget the old shared key imposed).
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe");
        for (int i = 0; i < 200; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }

        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(201)).doFilter(request, response);
    }

    @Test
    void generalFirstRequest_doesNotGrantAnalyticsTheGeneralBudget() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestGeneralCapacity", 100000);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestGeneralRefill", 100000);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsCapacity", 30);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestAnalyticsRefill", 30);
        when(request.getRemoteAddr()).thenReturn("192.168.1.51");
        when(securityContext.getAuthentication()).thenReturn(null);
        StringWriter stringWriter = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(stringWriter));

        // General lands first (creates the GEN: bucket).
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/jane-doe");
        rateLimitingFilter.doFilter(request, response, filterChain);

        // Analytics burst must still hit ITS OWN 30/min ceiling.
        when(request.getRequestURI()).thenReturn("/api/v1/public/analytics/jane/tracking-config");
        for (int i = 0; i < 40; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }

        verify(response, atLeastOnce()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    // ------------------------------------------------------------------
    // §27n: Cloudflare Tunnel client-IP resolution for GUEST buckets.
    // Behind cloudflared + the bundled nginx, the previous last-XFF-entry
    // rule keyed every anonymous visitor on the cloudflared container IP
    // (one shared bucket site-wide; 50/hour download cap per slug across
    // ALL visitors). Guests now resolve via CF-Connecting-IP (edge-set,
    // unstrippable by clients) or the rightmost untrusted XFF hop.
    // ------------------------------------------------------------------

    @Test
    void cfConnectingIpFromTrustedPeerSplitsGuestDownloadBuckets() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadCapacity", 2);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadRefill", 2);
        stubWriter();
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/tunnel-user/pdf");
        when(request.getRemoteAddr()).thenReturn("172.18.0.2"); // bundled nginx (trusted)
        when(request.getHeader("X-Forwarded-For")).thenReturn("172.18.0.9");
        when(securityContext.getAuthentication()).thenReturn(null);

        // Visitor A (via tunnel) exhausts their own download bucket.
        when(request.getHeader("CF-Connecting-IP")).thenReturn("203.0.113.50");
        for (int i = 0; i < 3; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        // Visitor B (different tunnel client IP) still gets served.
        clearInvocations(response);
        stubWriter();
        when(request.getHeader("CF-Connecting-IP")).thenReturn("203.0.113.51");
        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void xffRightWalkSkipsPrivateHopsAndIgnoresForgedLeftEntries() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadCapacity", 2);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadRefill", 2);
        stubWriter();
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/walk-user/pdf");
        when(request.getRemoteAddr()).thenReturn("172.18.0.2");
        when(request.getHeader("CF-Connecting-IP")).thenReturn(null);
        when(securityContext.getAuthentication()).thenReturn(null);

        // Chain: forged-left, real client, cloudflared priv, nginx priv.
        when(request.getHeader("X-Forwarded-For")).thenReturn("1.1.1.1, 203.0.113.60, 172.18.0.5, 172.18.0.2");
        for (int i = 0; i < 3; i++) {
            rateLimitingFilter.doFilter(request, response, filterChain);
        }
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        // Flipping the forged LEFT entry must not reset the bucket.
        clearInvocations(response);
        stubWriter();
        when(request.getHeader("X-Forwarded-For")).thenReturn("9.9.9.9, 203.0.113.60, 172.18.0.5, 172.18.0.2");
        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void invalidCfConnectingIpFallsThroughToXffWalk() throws ServletException, IOException {
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadCapacity", 1);
        ReflectionTestUtils.setField(rateLimitingFilter, "guestDownloadRefill", 1);
        stubWriter();
        when(request.getRequestURI()).thenReturn("/api/v1/portfolios/walk-user-2/pdf");
        when(request.getRemoteAddr()).thenReturn("172.18.0.2");
        when(request.getHeader("CF-Connecting-IP")).thenReturn("not-an-ip");
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.70, 172.18.0.2");
        when(securityContext.getAuthentication()).thenReturn(null);

        rateLimitingFilter.doFilter(request, response, filterChain);
        rateLimitingFilter.doFilter(request, response, filterChain);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        verify(filterChain, times(1)).doFilter(request, response);
    }
}
