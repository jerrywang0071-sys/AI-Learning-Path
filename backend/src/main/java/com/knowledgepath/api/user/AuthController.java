package com.knowledgepath.api.user;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import com.knowledgepath.api.user.UserDtos.AiCredentialList;
import com.knowledgepath.api.user.UserDtos.AiCredentialRequest;
import com.knowledgepath.api.user.UserDtos.AiCredentialResponse;
import com.knowledgepath.api.user.UserDtos.AppStateRequest;
import com.knowledgepath.api.user.UserDtos.AppStateResponse;
import com.knowledgepath.api.user.UserDtos.AppStateNavigationRequest;
import com.knowledgepath.api.user.UserDtos.LoginRequest;
import com.knowledgepath.api.user.UserDtos.RefreshRequest;
import com.knowledgepath.api.user.UserDtos.RegisterRequest;
import com.knowledgepath.api.user.UserDtos.TokenResponse;
import com.knowledgepath.api.user.UserDtos.UserProfile;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthController {
  private final AuthService authService;
  private final UserAppStateService appStateService;

  public AuthController(AuthService authService, UserAppStateService appStateService) {
    this.authService = authService;
    this.appStateService = appStateService;
  }

  @PostMapping("/auth/register")
  public ApiResponse<TokenResponse> register(@Valid @RequestBody RegisterRequest request) {
    return ApiResponse.ok("registered", authService.register(request));
  }

  @PostMapping("/auth/login")
  public ApiResponse<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
    return ApiResponse.ok("logged in", authService.login(request));
  }

  @PostMapping("/auth/refresh")
  public ApiResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
    return ApiResponse.ok("refreshed", authService.refresh(request.refreshToken()));
  }

  @PostMapping("/auth/logout")
  public ApiResponse<Void> logout(Authentication authentication) {
    authService.logout(CurrentUser.from(authentication), (String) authentication.getDetails());
    return ApiResponse.ok("logged out", null);
  }

  @GetMapping("/admin/overview")
  public ApiResponse<Map<String, Long>> adminOverview() {
    return ApiResponse.ok(Map.of("userCount", authService.userCount()));
  }

  @ExceptionHandler(CredentialsExpiredException.class)
  public ResponseEntity<ApiResponse<Void>> expired(CredentialsExpiredException exception) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.fail(exception.getMessage()));
  }

  @GetMapping("/users/me")
  public ApiResponse<UserProfile> me(Authentication authentication) {
    return ApiResponse.ok(UserProfile.from(CurrentUser.from(authentication)));
  }

  @GetMapping("/users/me/ai-credentials")
  public ApiResponse<AiCredentialList> credentials(Authentication authentication) {
    return ApiResponse.ok(new AiCredentialList(authService.credentials(CurrentUser.from(authentication))));
  }

  @PostMapping("/users/me/ai-credentials")
  public ApiResponse<AiCredentialResponse> saveCredential(
      Authentication authentication,
      @Valid @RequestBody AiCredentialRequest request) {
    return ApiResponse.ok("credential saved",
        authService.saveCredential(CurrentUser.from(authentication), request.provider(), request.apiKey(), request.customApiBaseUrl()));
  }

  @GetMapping("/users/me/app-state")
  public ApiResponse<AppStateResponse> appState(Authentication authentication) {
    return ApiResponse.ok(appStateService.current(CurrentUser.from(authentication)));
  }

  @PutMapping("/users/me/app-state")
  public ApiResponse<AppStateResponse> saveAppState(
      Authentication authentication,
      @Valid @RequestBody AppStateRequest request) {
    return ApiResponse.ok("app state saved", appStateService.update(CurrentUser.from(authentication), request));
  }

  @PutMapping("/users/me/app-state/navigation")
  public ApiResponse<AppStateResponse> saveAppStateNavigation(
      Authentication authentication,
      @Valid @RequestBody AppStateNavigationRequest request) {
    return ApiResponse.ok(
        "app navigation saved",
        appStateService.updateNavigation(CurrentUser.from(authentication), request));
  }

  @ExceptionHandler(AppStateConflictException.class)
  public ResponseEntity<ApiResponse<Void>> appStateConflict(AppStateConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail(exception.getMessage()));
  }
}
