package com.knowledgepath.api.resource;

import com.knowledgepath.api.config.AppProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class SecureResourceHttpClient {
  private final AppProperties properties;
  private final HttpClient httpClient;
  private final Map<String, RateWindow> rateWindows = new ConcurrentHashMap<>();
  private final Map<String, Object> rateKeyLocks = new ConcurrentHashMap<>();
  private final ScheduledExecutorService readTimeouts = Executors.newSingleThreadScheduledExecutor(runnable -> {
    Thread thread = new Thread(runnable, "resource-read-timeout");
    thread.setDaemon(true);
    return thread;
  });

  @Autowired
  public SecureResourceHttpClient(AppProperties properties) {
    this(properties, HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getResources().getRequestTimeoutSeconds())))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build());
  }

  SecureResourceHttpClient(AppProperties properties, HttpClient httpClient) {
    this.properties = properties;
    this.httpClient = httpClient;
  }

  public String get(URI uri, Set<String> allowedHosts, String rateLimitKey) throws IOException, InterruptedException {
    return get(uri, allowedHosts, rateLimitKey, Map.of(), null);
  }

  public String get(URI uri, Set<String> allowedHosts, String rateLimitKey, Map<String, String> extraHeaders)
      throws IOException, InterruptedException {
    return get(uri, allowedHosts, rateLimitKey, extraHeaders, null);
  }

  public String get(URI uri, Set<String> allowedHosts, String rateLimitKey, Duration timeout)
      throws IOException, InterruptedException {
    return get(uri, allowedHosts, rateLimitKey, Map.of(), timeout);
  }

  private String get(
      URI uri,
      Set<String> allowedHosts,
      String rateLimitKey,
      Map<String, String> extraHeaders,
      Duration timeout)
      throws IOException, InterruptedException {
    return request("GET", uri, null, allowedHosts, rateLimitKey, extraHeaders, timeout);
  }

  public String postJson(URI uri, String body, Set<String> allowedHosts, String rateLimitKey)
      throws IOException, InterruptedException {
    return request("POST", uri, body == null ? "{}" : body, allowedHosts, rateLimitKey, Map.of(), null);
  }

  private String request(
      String method,
      URI initialUri,
      String body,
      Set<String> allowedHosts,
      String rateLimitKey,
      Map<String, String> extraHeaders,
      Duration timeoutOverride)
      throws IOException, InterruptedException {
    acquire(rateLimitKey);
    URI current = initialUri;
    int maxRedirects = Math.max(0, properties.getResources().getMaxRedirects());
    Duration effectiveTimeout = timeoutOverride != null
        ? timeoutOverride
        : Duration.ofSeconds(Math.max(1, properties.getResources().getRequestTimeoutSeconds()));
    for (int redirect = 0; redirect <= maxRedirects; redirect++) {
      validateTarget(current, allowedHosts);
      HttpRequest.Builder builder = HttpRequest.newBuilder(current)
          .timeout(effectiveTimeout)
          .header("Accept", "application/json,text/event-stream;q=0.9,text/plain;q=0.8,*/*;q=0.1")
          .header("User-Agent", "KnowledgePath-ResourceProvider/1.0");
      if (extraHeaders != null) {
        for (Map.Entry<String, String> header : extraHeaders.entrySet()) {
          if (header.getKey() != null && header.getValue() != null && !header.getKey().isBlank()) {
            builder.header(header.getKey().trim(), header.getValue().trim());
          }
        }
      }
      if ("POST".equals(method)) {
        builder.header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
      } else {
        builder.GET();
      }
      HttpResponse<InputStream> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
      int status = response.statusCode();
      if (status >= 300 && status < 400) {
        response.body().close();
        String location = response.headers().firstValue("Location")
            .orElseThrow(() -> new IOException("Redirect response missing Location header"));
        if (redirect == maxRedirects) {
          throw new IOException("Resource redirect limit exceeded");
        }
        current = current.resolve(location);
        continue;
      }
      if (status < 200 || status >= 300) {
        response.body().close();
        throw new IOException("Resource provider returned HTTP " + status);
      }
      return readBounded(response.body(), Math.max(1_024, properties.getResources().getMaxResponseBytes()), effectiveTimeout);
    }
    throw new IOException("Resource redirect limit exceeded");
  }

  void validateTarget(URI uri, Set<String> allowedHosts) throws IOException {
    validateUri(uri, allowedHosts);
    for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
      if (isPrivateAddress(address)) {
        throw new IOException("Private or local network addresses are not allowed");
      }
    }
  }

  static void validateUri(URI uri, Set<String> allowedHosts) throws IOException {
    if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
        || uri.getUserInfo() != null) {
      throw new IOException("Only HTTPS provider URLs without userinfo are allowed");
    }
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    boolean allowed = allowedHosts != null && allowedHosts.stream()
        .map(value -> value == null ? "" : value.trim().toLowerCase(Locale.ROOT))
        .anyMatch(domain -> !domain.isBlank() && (host.equals(domain) || host.endsWith("." + domain)));
    if (!allowed) {
      throw new IOException("Provider host is not allowlisted");
    }
  }

  public static boolean isPrivateAddress(InetAddress address) {
    if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
        || address.isSiteLocalAddress() || address.isMulticastAddress()) {
      return true;
    }
    byte[] bytes = address.getAddress();
    if (address instanceof Inet4Address) {
      return isPrivateIpv4(bytes[0] & 0xff, bytes[1] & 0xff);
    }
    if (address instanceof Inet6Address) {
      int first = bytes[0] & 0xff;
      boolean ipv4Mapped = bytes.length == 16
          && bytes[0] == 0 && bytes[1] == 0 && bytes[2] == 0 && bytes[3] == 0
          && bytes[4] == 0 && bytes[5] == 0 && bytes[6] == 0 && bytes[7] == 0
          && bytes[8] == 0 && bytes[9] == 0 && bytes[10] == (byte) 0xff && bytes[11] == (byte) 0xff;
      if (ipv4Mapped) {
        return isPrivateIpv4(bytes[12] & 0xff, bytes[13] & 0xff);
      }
      return (first & 0xfe) == 0xfc || (first == 0xfe && ((bytes[1] & 0xc0) == 0x80));
    }
    return true;
  }

  private static boolean isPrivateIpv4(int first, int second) {
    return first == 0 || first == 10 || first == 127 || first >= 224
        || (first == 100 && second >= 64 && second <= 127)
        || (first == 169 && second == 254)
        || (first == 172 && second >= 16 && second <= 31)
        || (first == 192 && second == 168)
        || (first == 198 && (second == 18 || second == 19));
  }

  private String readBounded(InputStream input, int maxBytes, Duration timeout) throws IOException {
    long readTimeoutMillis = Math.max(1_000, timeout.toMillis());
    ScheduledFuture<?> timeoutTask = readTimeouts.schedule(
        () -> {
          try {
            input.close();
          } catch (IOException ignored) {
            // Closing the stream from the timeout thread is best-effort.
          }
        },
        readTimeoutMillis,
        TimeUnit.MILLISECONDS);
    try {
      try (input; ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(maxBytes, 16_384))) {
        byte[] buffer = new byte[8_192];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) >= 0) {
          total += read;
          if (total > maxBytes) {
            throw new IOException("Resource provider response exceeds configured size limit");
          }
          output.write(buffer, 0, read);
        }
        return output.toString(StandardCharsets.UTF_8);
      } finally {
        timeoutTask.cancel(false);
      }
    } catch (IOException exception) {
      if (exception.getMessage() != null && exception.getMessage().contains("Stream closed")
          && timeoutTask.isDone()) {
        throw new IOException("Resource provider response timed out while reading body", exception);
      }
      throw exception;
    }
  }

  private void acquire(String key) throws IOException {
    String safeKey = key == null || key.isBlank() ? "resource-provider" : key;
    Object lock = rateKeyLocks.computeIfAbsent(safeKey, ignored -> new Object());
    synchronized (lock) {
      acquireLocked(safeKey);
    }
    purgeExpiredWindowsIfNeeded();
  }

  private void acquireLocked(String safeKey) throws IOException {
    int limit = Math.max(1, properties.getResources().getProviderRequestsPerMinute());
    Instant now = Instant.now();
    RateWindow current = rateWindows.get(safeKey);
    if (current == null || Duration.between(current.startedAt(), now).toMinutes() >= 1) {
      rateWindows.put(safeKey, new RateWindow(now, 1));
      return;
    }
    if (current.count() >= limit) {
      throw new IOException("Resource provider rate limit exceeded");
    }
    rateWindows.put(safeKey, new RateWindow(current.startedAt(), current.count() + 1));
  }

  private void purgeExpiredWindowsIfNeeded() {
    if (rateWindows.size() <= 128 && rateKeyLocks.size() <= 256) {
      return;
    }
    Instant cutoff = Instant.now().minus(Duration.ofMinutes(1));
    rateWindows.entrySet().removeIf(entry -> entry.getValue().startedAt().isBefore(cutoff));
    if (rateKeyLocks.size() > 256) {
      rateKeyLocks.keySet().removeIf(rateKey -> !rateWindows.containsKey(rateKey));
    }
  }

  private record RateWindow(Instant startedAt, int count) {
  }
}
