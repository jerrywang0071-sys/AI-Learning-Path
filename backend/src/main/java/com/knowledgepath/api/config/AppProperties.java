package com.knowledgepath.api.config;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {
  private final Cors cors = new Cors();
  private final Jwt jwt = new Jwt();
  private final Security security = new Security();
  private final Ai ai = new Ai();
  private final Upload upload = new Upload();
  private final Resources resources = new Resources();

  public Cors getCors() {
    return cors;
  }

  public Jwt getJwt() {
    return jwt;
  }

  public Security getSecurity() {
    return security;
  }

  public Ai getAi() {
    return ai;
  }

  public Upload getUpload() {
    return upload;
  }

  public Resources getResources() {
    return resources;
  }

  public static class Cors {
    private String allowedOrigins = "http://localhost,http://127.0.0.1,http://localhost:5173,http://127.0.0.1:5173,http://localhost:4173,http://127.0.0.1:4173,http://localhost:5200,http://127.0.0.1:5200,http://localhost:8088,https://localhost";

    public String getAllowedOrigins() {
      return allowedOrigins;
    }

    public void setAllowedOrigins(String allowedOrigins) {
      this.allowedOrigins = allowedOrigins;
    }
  }

  public static class Jwt {
    private String issuer = "knowledge-path";
    private String secret = "";
    private long accessTokenMinutes = 30;
    private long refreshTokenDays = 14;

    public String getIssuer() {
      return issuer;
    }

    public void setIssuer(String issuer) {
      this.issuer = issuer;
    }

    public String getSecret() {
      return secret;
    }

    public void setSecret(String secret) {
      this.secret = secret;
    }

    public long getAccessTokenMinutes() {
      return accessTokenMinutes;
    }

    public void setAccessTokenMinutes(long accessTokenMinutes) {
      this.accessTokenMinutes = accessTokenMinutes;
    }

    public long getRefreshTokenDays() {
      return refreshTokenDays;
    }

    public void setRefreshTokenDays(long refreshTokenDays) {
      this.refreshTokenDays = refreshTokenDays;
    }
  }

  public static class Security {
    private String encryptionKey = "";
    private boolean rateLimitEnabled = true;
    private int requestsPerMinute = 120;
    private int authRequestsPerMinute = 20;

    public String getEncryptionKey() {
      return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
      this.encryptionKey = encryptionKey;
    }

    public boolean isRateLimitEnabled() {
      return rateLimitEnabled;
    }

    public void setRateLimitEnabled(boolean rateLimitEnabled) {
      this.rateLimitEnabled = rateLimitEnabled;
    }

    public int getRequestsPerMinute() {
      return requestsPerMinute;
    }

    public void setRequestsPerMinute(int requestsPerMinute) {
      this.requestsPerMinute = requestsPerMinute;
    }

    public int getAuthRequestsPerMinute() {
      return authRequestsPerMinute;
    }

    public void setAuthRequestsPerMinute(int authRequestsPerMinute) {
      this.authRequestsPerMinute = authRequestsPerMinute;
    }

  }

  public static class Ai {
    private String defaultProvider = "openai";

    public String getDefaultProvider() {
      return defaultProvider;
    }

    public void setDefaultProvider(String defaultProvider) {
      this.defaultProvider = defaultProvider;
    }
  }

  public static class Upload {
    private String petDir = "uploads/pets";

    public String getPetDir() {
      return petDir;
    }

    public void setPetDir(String petDir) {
      this.petDir = petDir;
    }
  }

  public static class Resources {
    private boolean videoSearchEnabled = true;
    private int videoSearchLimit = 5;
    private int videoSearchTimeoutSeconds = 6;
    private boolean accessibilityCheckEnabled = true;
    private boolean wikipediaEnabled = true;
    private boolean googleEnabled = false;
    private String googleApiKey = "";
    private String googleCx = "";
    private boolean mcpEnabled = false;
    private String mcpEndpoint = "";
    private String mcpAllowedHosts = "";
    private int requestTimeoutSeconds = 6;
    private int maxRedirects = 5;
    private int maxResponseBytes = 1_048_576;
    private int providerRequestsPerMinute = 30;
    private boolean transcriptVerificationEnabled = true;
    private int transcriptCheckTimeoutSeconds = 3;
    private int transcriptMaxChecksPerQuery = 3;
    private int transcriptSummaryMaxChars = 12_000;
    private int videoSummaryCacheTtlSeconds = 30 * 60;
    private int videoSummaryMinIntervalSeconds = 60;
    private int videoSummaryResourceCooldownSeconds = 5 * 60;
    private boolean videoSummaryUserQuotaEnabled = false;
    private int videoSummaryUserQuotaPerDay = 50;
    private boolean resourceRelevanceAiEnabled = true;
    private int resourceRelevanceMaxCandidatesPerNode = 6;
    private int resourceRelevanceBudgetPerJob = 30;
    private int resourceRelevanceTimeoutSeconds = 30;

    public boolean isVideoSearchEnabled() {
      return videoSearchEnabled;
    }

    public void setVideoSearchEnabled(boolean videoSearchEnabled) {
      this.videoSearchEnabled = videoSearchEnabled;
    }

    public int getVideoSearchLimit() {
      return videoSearchLimit;
    }

    public void setVideoSearchLimit(int videoSearchLimit) {
      this.videoSearchLimit = videoSearchLimit;
    }

    public int getVideoSearchTimeoutSeconds() {
      return videoSearchTimeoutSeconds;
    }

    public void setVideoSearchTimeoutSeconds(int videoSearchTimeoutSeconds) {
      this.videoSearchTimeoutSeconds = videoSearchTimeoutSeconds;
    }

    public boolean isAccessibilityCheckEnabled() {
      return accessibilityCheckEnabled;
    }

    public void setAccessibilityCheckEnabled(boolean accessibilityCheckEnabled) {
      this.accessibilityCheckEnabled = accessibilityCheckEnabled;
    }

    public boolean isWikipediaEnabled() {
      return wikipediaEnabled;
    }

    public void setWikipediaEnabled(boolean wikipediaEnabled) {
      this.wikipediaEnabled = wikipediaEnabled;
    }

    public boolean isGoogleEnabled() {
      return googleEnabled;
    }

    public void setGoogleEnabled(boolean googleEnabled) {
      this.googleEnabled = googleEnabled;
    }

    public String getGoogleApiKey() {
      return googleApiKey;
    }

    public void setGoogleApiKey(String googleApiKey) {
      this.googleApiKey = googleApiKey == null ? "" : googleApiKey;
    }

    public String getGoogleCx() {
      return googleCx;
    }

    public void setGoogleCx(String googleCx) {
      this.googleCx = googleCx == null ? "" : googleCx;
    }

    public boolean isMcpEnabled() {
      return mcpEnabled;
    }

    public void setMcpEnabled(boolean mcpEnabled) {
      this.mcpEnabled = mcpEnabled;
    }

    public String getMcpEndpoint() {
      return mcpEndpoint;
    }

    public void setMcpEndpoint(String mcpEndpoint) {
      this.mcpEndpoint = mcpEndpoint == null ? "" : mcpEndpoint;
    }

    public String getMcpAllowedHosts() {
      return mcpAllowedHosts;
    }

    public void setMcpAllowedHosts(String mcpAllowedHosts) {
      this.mcpAllowedHosts = mcpAllowedHosts == null ? "" : mcpAllowedHosts;
    }

    public Set<String> mcpAllowedHostSet() {
      Set<String> hosts = new LinkedHashSet<>();
      Arrays.stream(mcpAllowedHosts.split(","))
          .map(String::trim)
          .map(value -> value.toLowerCase(Locale.ROOT))
          .filter(value -> !value.isBlank())
          .forEach(hosts::add);
      return Set.copyOf(hosts);
    }

    public int getRequestTimeoutSeconds() {
      return requestTimeoutSeconds;
    }

    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) {
      this.requestTimeoutSeconds = requestTimeoutSeconds;
    }

    public int getMaxRedirects() {
      return maxRedirects;
    }

    public void setMaxRedirects(int maxRedirects) {
      this.maxRedirects = maxRedirects;
    }

    public int getMaxResponseBytes() {
      return maxResponseBytes;
    }

    public void setMaxResponseBytes(int maxResponseBytes) {
      this.maxResponseBytes = maxResponseBytes;
    }

    public int getProviderRequestsPerMinute() {
      return providerRequestsPerMinute;
    }

    public void setProviderRequestsPerMinute(int providerRequestsPerMinute) {
      this.providerRequestsPerMinute = providerRequestsPerMinute;
    }

    public boolean isTranscriptVerificationEnabled() {
      return transcriptVerificationEnabled;
    }

    public void setTranscriptVerificationEnabled(boolean transcriptVerificationEnabled) {
      this.transcriptVerificationEnabled = transcriptVerificationEnabled;
    }

    public int getTranscriptCheckTimeoutSeconds() {
      return transcriptCheckTimeoutSeconds;
    }

    public void setTranscriptCheckTimeoutSeconds(int transcriptCheckTimeoutSeconds) {
      this.transcriptCheckTimeoutSeconds = transcriptCheckTimeoutSeconds;
    }

    public int getTranscriptMaxChecksPerQuery() {
      return transcriptMaxChecksPerQuery;
    }

    public void setTranscriptMaxChecksPerQuery(int transcriptMaxChecksPerQuery) {
      this.transcriptMaxChecksPerQuery = transcriptMaxChecksPerQuery;
    }

    public int getTranscriptSummaryMaxChars() {
      return transcriptSummaryMaxChars;
    }

    public void setTranscriptSummaryMaxChars(int transcriptSummaryMaxChars) {
      this.transcriptSummaryMaxChars = transcriptSummaryMaxChars;
    }

    public int getVideoSummaryCacheTtlSeconds() {
      return videoSummaryCacheTtlSeconds;
    }

    public void setVideoSummaryCacheTtlSeconds(int videoSummaryCacheTtlSeconds) {
      this.videoSummaryCacheTtlSeconds = videoSummaryCacheTtlSeconds;
    }

    public int getVideoSummaryMinIntervalSeconds() {
      return videoSummaryMinIntervalSeconds;
    }

    public void setVideoSummaryMinIntervalSeconds(int videoSummaryMinIntervalSeconds) {
      this.videoSummaryMinIntervalSeconds = videoSummaryMinIntervalSeconds;
    }

    public int getVideoSummaryResourceCooldownSeconds() {
      return videoSummaryResourceCooldownSeconds;
    }

    public void setVideoSummaryResourceCooldownSeconds(int videoSummaryResourceCooldownSeconds) {
      this.videoSummaryResourceCooldownSeconds = videoSummaryResourceCooldownSeconds;
    }

    public boolean isVideoSummaryUserQuotaEnabled() {
      return videoSummaryUserQuotaEnabled;
    }

    public void setVideoSummaryUserQuotaEnabled(boolean videoSummaryUserQuotaEnabled) {
      this.videoSummaryUserQuotaEnabled = videoSummaryUserQuotaEnabled;
    }

    public int getVideoSummaryUserQuotaPerDay() {
      return videoSummaryUserQuotaPerDay;
    }

    public void setVideoSummaryUserQuotaPerDay(int videoSummaryUserQuotaPerDay) {
      this.videoSummaryUserQuotaPerDay = videoSummaryUserQuotaPerDay;
    }

    public boolean isResourceRelevanceAiEnabled() {
      return resourceRelevanceAiEnabled;
    }

    public void setResourceRelevanceAiEnabled(boolean resourceRelevanceAiEnabled) {
      this.resourceRelevanceAiEnabled = resourceRelevanceAiEnabled;
    }

    public int getResourceRelevanceMaxCandidatesPerNode() {
      return resourceRelevanceMaxCandidatesPerNode;
    }

    public void setResourceRelevanceMaxCandidatesPerNode(int resourceRelevanceMaxCandidatesPerNode) {
      this.resourceRelevanceMaxCandidatesPerNode = resourceRelevanceMaxCandidatesPerNode;
    }

    public int getResourceRelevanceBudgetPerJob() {
      return resourceRelevanceBudgetPerJob;
    }

    public void setResourceRelevanceBudgetPerJob(int resourceRelevanceBudgetPerJob) {
      this.resourceRelevanceBudgetPerJob = resourceRelevanceBudgetPerJob;
    }

    public int getResourceRelevanceTimeoutSeconds() {
      return resourceRelevanceTimeoutSeconds;
    }

    public void setResourceRelevanceTimeoutSeconds(int resourceRelevanceTimeoutSeconds) {
      this.resourceRelevanceTimeoutSeconds = resourceRelevanceTimeoutSeconds;
    }
  }

}
