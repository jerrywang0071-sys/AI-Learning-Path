package com.knowledgepath.api.security;

import com.knowledgepath.api.config.AppProperties;
import com.knowledgepath.api.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JwtService {
  private final AppProperties properties;
  private final SecretKey key;
  private final AuthSessionRepository sessions;

  public JwtService(AppProperties properties, AuthSessionRepository sessions) {
    this.properties = properties;
    this.sessions = sessions;
    String configuredSecret = requireSecret(properties.getJwt().getSecret(), "APP_JWT_SECRET");
    byte[] secret = configuredSecret.getBytes(StandardCharsets.UTF_8);
    this.key = Keys.hmacShaKeyFor(secret);
  }

  @Transactional
  public TokenPair createTokenPair(User user) {
    Instant now = Instant.now();
    sessions.purgeExpired(user.getId(), now.getEpochSecond());
    long expiry = now.plus(properties.getJwt().getRefreshTokenDays(), ChronoUnit.DAYS).getEpochSecond();
    return issue(sessions.save(new AuthSession(user, expiry)));
  }

  @Transactional(readOnly = true)
  public Access authenticate(String token) {
    TokenIdentity identity = parse(token, "access");
    User user = sessions.activeUser(identity.sessionId(), identity.userId(), Instant.now().getEpochSecond())
        .orElseThrow(JwtService::expired);
    return new Access(user, identity.sessionId());
  }

  @Transactional(noRollbackFor = CredentialsExpiredException.class)
  public TokenPair refresh(String token) {
    TokenIdentity identity = parse(token, "refresh");
    AuthSession session = sessions.lockSession(identity.sessionId(), identity.userId())
        .orElseThrow(JwtService::expired);
    if (session.expiresAt() <= Instant.now().getEpochSecond()) {
      throw expired();
    }
    if (!session.refreshId().equals(identity.tokenId())) {
      // A signed, already spent refresh token cannot be distinguished from a stolen copy.
      // Commit revocation before returning 401, including when the other rotation won a race.
      sessions.delete(session);
      throw expired();
    }
    session.rotate();
    return issue(session);
  }

  @Transactional
  public void logout(User user, String sessionId) {
    sessions.revoke(sessionId, user.getId());
  }

  private TokenPair issue(AuthSession session) {
    Instant now = Instant.now();
    Instant expiry = Instant.ofEpochSecond(session.expiresAt());
    Instant accessExpiry = now.plus(properties.getJwt().getAccessTokenMinutes(), ChronoUnit.MINUTES);
    String access = createToken(session, "access", now, accessExpiry.isBefore(expiry) ? accessExpiry : expiry);
    String refresh = createToken(session, "refresh", now, expiry);
    return new TokenPair(access, refresh, session.user());
  }

  private String createToken(AuthSession session, String type, Instant now, Instant expiresAt) {
    User user = session.user();
    return Jwts.builder()
        .id("refresh".equals(type) ? session.refreshId() : UUID.randomUUID().toString())
        .issuer(properties.getJwt().getIssuer())
        .subject(user.getUsername())
        .claim("sid", session.id())
        .claim("uid", user.getId())
        .claim("typ", type)
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiresAt))
        .signWith(key)
        .compact();
  }

  private TokenIdentity parse(String token, String type) {
    try {
      Claims claims = Jwts.parser()
          .verifyWith(key)
          .requireIssuer(properties.getJwt().getIssuer())
          .require("typ", type)
          .build()
          .parseSignedClaims(token)
          .getPayload();
      String sessionId = claims.get("sid", String.class);
      Long userId = claims.get("uid", Long.class);
      if (sessionId == null || userId == null || claims.getExpiration() == null) {
        throw expired();
      }
      return new TokenIdentity(sessionId, userId, claims.getId());
    } catch (JwtException | IllegalArgumentException invalid) {
      throw expired();
    }
  }

  private static CredentialsExpiredException expired() {
    return new CredentialsExpiredException("登录状态已失效，请重新登录。");
  }

  private record TokenIdentity(String sessionId, Long userId, String tokenId) {
  }

  public record Access(User user, String sessionId) {
  }

  public record TokenPair(String accessToken, String refreshToken, User user) {
  }

  private String requireSecret(String value, String envName) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(envName + " must be configured for this profile");
    }
    return value;
  }
}
