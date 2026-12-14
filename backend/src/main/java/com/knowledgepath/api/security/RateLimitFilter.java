package com.knowledgepath.api.security;

import com.knowledgepath.api.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {
  private static final long WINDOW_MS = 60_000L;

  private final AppProperties properties;
  private final Clock clock;
  private final Map<String, Window> windows = new ConcurrentHashMap<>();
  private final AtomicInteger cleanupTicker = new AtomicInteger();

  @Autowired
  public RateLimitFilter(AppProperties properties) {
    this(properties, Clock.systemUTC());
  }

  RateLimitFilter(AppProperties properties, Clock clock) {
    this.properties = properties;
    this.clock = clock;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (shouldSkip(request)) {
      filterChain.doFilter(request, response);
      return;
    }

    int limit = limitFor(request);
    if (limit <= 0 || allow(request, limit)) {
      filterChain.doFilter(request, response);
      return;
    }

    response.setStatus(429);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    response.setHeader("Retry-After", "60");
    response.getWriter().write("""
        {"success":false,"message":"Too many requests. Please retry later.","data":null}
        """);
  }

  private boolean shouldSkip(HttpServletRequest request) {
    return !properties.getSecurity().isRateLimitEnabled()
        || HttpMethod.OPTIONS.matches(request.getMethod())
        || !request.getRequestURI().startsWith("/api/");
  }

  private int limitFor(HttpServletRequest request) {
    if (request.getRequestURI().startsWith("/api/auth/")) {
      return properties.getSecurity().getAuthRequestsPerMinute();
    }
    return properties.getSecurity().getRequestsPerMinute();
  }

  private boolean allow(HttpServletRequest request, int limit) {
    long now = clock.millis();
    String bucket = request.getRequestURI().startsWith("/api/auth/") ? "auth" : "api";
    String key = bucket + ":" + clientIp(request);
    Window window = windows.computeIfAbsent(key, unused -> new Window(now));

    boolean allowed;
    synchronized (window) {
      if (now - window.startedAt >= WINDOW_MS) {
        window.startedAt = now;
        window.count = 0;
      }
      allowed = window.count < limit;
      if (allowed) {
        window.count++;
      }
    }

    if (cleanupTicker.incrementAndGet() % 500 == 0) {
      windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt > WINDOW_MS * 2);
    }
    return allowed;
  }

  private String clientIp(HttpServletRequest request) {
    if (!isLoopbackAddress(request.getRemoteAddr())) {
      return request.getRemoteAddr();
    }
    String forwardedFor = request.getHeader("X-Forwarded-For");
    if (forwardedFor != null && !forwardedFor.isBlank()) {
      return forwardedFor.split(",")[0].trim();
    }
    String realIp = request.getHeader("X-Real-IP");
    if (realIp != null && !realIp.isBlank()) {
      return realIp.trim();
    }
    return request.getRemoteAddr();
  }

  private boolean isLoopbackAddress(String address) {
    return "127.0.0.1".equals(address)
        || "0:0:0:0:0:0:0:1".equals(address)
        || "::1".equals(address);
  }

  private static final class Window {
    private long startedAt;
    private int count;

    private Window(long startedAt) {
      this.startedAt = startedAt;
    }
  }
}
