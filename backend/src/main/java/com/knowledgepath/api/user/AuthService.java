package com.knowledgepath.api.user;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.security.CryptoService;
import com.knowledgepath.api.security.JwtService;
import com.knowledgepath.api.security.JwtService.TokenPair;
import com.knowledgepath.api.user.UserDtos.AiCredentialResponse;
import com.knowledgepath.api.user.UserDtos.LoginRequest;
import com.knowledgepath.api.user.UserDtos.RegisterRequest;
import com.knowledgepath.api.user.UserDtos.TokenResponse;
import com.knowledgepath.api.user.UserDtos.UserProfile;
import java.util.List;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final UserRepository userRepository;
  private final UserAiCredentialRepository credentialRepository;
  private final PasswordEncoder passwordEncoder;
  private final AuthenticationManager authenticationManager;
  private final JwtService jwtService;
  private final CryptoService cryptoService;

  public AuthService(
      UserRepository userRepository,
      UserAiCredentialRepository credentialRepository,
      PasswordEncoder passwordEncoder,
      AuthenticationManager authenticationManager,
      JwtService jwtService,
      CryptoService cryptoService) {
    this.userRepository = userRepository;
    this.credentialRepository = credentialRepository;
    this.passwordEncoder = passwordEncoder;
    this.authenticationManager = authenticationManager;
    this.jwtService = jwtService;
    this.cryptoService = cryptoService;
  }

  @Transactional
  public TokenResponse register(RegisterRequest request) {
    if (userRepository.existsByUsername(request.username())) {
      throw new BadRequestException("Username already exists");
    }
    User user = userRepository.save(new User(request.username(), passwordEncoder.encode(request.password()), request.nickname()));
    TokenPair pair = jwtService.createTokenPair(user);
    return new TokenResponse(pair.accessToken(), pair.refreshToken(), UserProfile.from(user));
  }

  public TokenResponse login(LoginRequest request) {
    authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(request.username(), request.password()));
    User user = userRepository.findByUsername(request.username()).orElseThrow();
    TokenPair pair = jwtService.createTokenPair(user);
    return new TokenResponse(pair.accessToken(), pair.refreshToken(), UserProfile.from(user));
  }

  public TokenResponse refresh(String refreshToken) {
    TokenPair pair = jwtService.refresh(refreshToken);
    return new TokenResponse(pair.accessToken(), pair.refreshToken(), UserProfile.from(pair.user()));
  }

  public void logout(User user, String sessionId) {
    jwtService.logout(user, sessionId);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public long userCount() {
    return userRepository.count();
  }

  @Transactional
  public AiCredentialResponse saveCredential(User user, String provider, String apiKey, String baseUrl) {
    String normalizedProvider = normalizeProvider(provider);
    String encrypted = cryptoService.encrypt(apiKey, credentialContext(user, normalizedProvider, baseUrl));
    if (encrypted.length() > 2048) throw new BadRequestException("API Key 过长");
    String preview = mask(apiKey);
    UserAiCredential credential = credentialRepository.findByUserAndProvider(user, normalizedProvider)
        .orElseGet(() -> new UserAiCredential(user, normalizedProvider, encrypted, preview));
    credential.replaceSecret(encrypted, preview);
    return AiCredentialResponse.from(credentialRepository.save(credential));
  }

  public List<AiCredentialResponse> credentials(User user) {
    return credentialRepository.findAllByUser(user).stream().map(AiCredentialResponse::from).toList();
  }

  public String resolveUserApiKey(User user, String provider, String baseUrl) {
    String normalized = normalizeProvider(provider);
    String context = credentialContext(user, normalized, baseUrl);
    return credentialRepository.findByUserAndProvider(user, normalized)
        .map(credential -> {
          try {
            return cryptoService.decrypt(credential.getEncryptedApiKey(), context);
          } catch (IllegalStateException error) {
            if (context == null) throw error;
            throw new BadRequestException("自定义接口地址与密钥不匹配，请核对地址并重新保存对应的 API Key");
          }
        }).orElse("");
  }

  // Built-in providers have fixed endpoints. For custom destinations, authenticate the URL
  // with the ciphertext, independently of editable preferences or subsequent job requests.
  private String credentialContext(User user, String provider, String baseUrl) {
    if (!"custom".equals(provider)) return null;
    if (baseUrl == null || baseUrl.isBlank()) throw new BadRequestException("请提供自定义接口地址");
    java.net.URI uri;
    try {
      uri = java.net.URI.create(baseUrl.trim().replaceAll("/$", ""));
    } catch (IllegalArgumentException invalid) {
      throw new BadRequestException("自定义接口地址格式无效");
    }
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
        || uri.getQuery() != null || uri.getFragment() != null) {
      throw new BadRequestException("自定义接口必须是无认证信息、查询参数和片段的 HTTPS 地址");
    }
    return "custom/" + user.getId() + "/" + uri;
  }

  private String mask(String apiKey) {
    return "configured";
  }

  private String normalizeProvider(String provider) {
    String value = provider == null ? "" : provider.trim().toLowerCase();
    if (value.startsWith("openai")) return "openai";
    if (value.startsWith("deepseek")) return "deepseek";
    if (value.startsWith("glm") || value.startsWith("zhipu")) return "zhipu";
    if (value.startsWith("kimi") || value.startsWith("moonshot")) return "moonshot";
    if (value.startsWith("doubao") || value.startsWith("volcengine")) return "doubao";
    if (value.startsWith("gemini")) return "gemini";
    if (value.startsWith("claude") || value.startsWith("anthropic")) return "anthropic";
    if (value.startsWith("custom")) return "custom";
    throw new BadRequestException("Unsupported AI provider: " + value);
  }
}
