package com.policeacademy.backend.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String name, int max, long windowMillis) {
    }

    private static final Rule LOGIN = new Rule("login", 10, 5 * 60_000L);
    private static final Rule FORGOT = new Rule("forgot", 5, 10 * 60_000L);
    private static final Rule LINKS = new Rule("links", 10, 10 * 60_000L);
    private static final Rule REGISTER = new Rule("register", 10, 10 * 60_000L);
    private static final Rule SITE_READ = new Rule("siteread", 120, 60_000L);
    private static final Rule INQUIRY = new Rule("inquiry", 5, 60 * 60_000L);

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    private Rule ruleFor(String path, String method) {
        if (path.equals("/api/public/login")) return LOGIN;
        if (path.equals("/api/public/forgot-password")) return FORGOT;
        if ((path.equals("/api/public/syllabus") || path.equals("/api/public/gallery")
                || path.equals("/api/gallery")) && "GET".equals(method)) return SITE_READ;
        if ((path.equals("/api/inquiries") || path.equals("/api/public/inquiries"))
                && "POST".equals(method)) return INQUIRY;
        if (path.startsWith("/api/public/")) return LINKS;
        if (path.startsWith("/api/registrations/")) return REGISTER;
        return null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = ruleFor(req.getRequestURI(), req.getMethod());
        if (rule == null || "OPTIONS".equals(req.getMethod())) {
            chain.doFilter(req, res);
            return;
        }

        long now = System.currentTimeMillis();
        String key = rule.name() + "|" + req.getRemoteAddr();
        Deque<Long> queue = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        long retryAfter = 0;

        synchronized (queue) {
            while (!queue.isEmpty() && now - queue.peekFirst() > rule.windowMillis()) {
                queue.pollFirst();
            }
            if (queue.size() >= rule.max()) {
                retryAfter = (rule.windowMillis() - (now - queue.peekFirst())) / 1000 + 1;
            } else {
                queue.addLast(now);
            }
        }

        if (retryAfter > 0) {
            res.setStatus(429);
            res.setHeader("Retry-After", String.valueOf(retryAfter));
            res.setContentType("application/json");
            res.getWriter().write("{\"message\":\"Too many requests. Please wait and try again.\"}");
            return;
        }

        if (hits.size() > 10_000) {
            hits.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    Deque<Long> d = e.getValue();
                    return d.isEmpty() || now - d.peekLast() > 60 * 60_000L;
                }
            });
        }
        chain.doFilter(req, res);
    }
}
