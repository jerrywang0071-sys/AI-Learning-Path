package com.knowledgepath.api.mbti;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mbti")
public class MbtiController {
  private final MbtiService service;

  public MbtiController(MbtiService service) {
    this.service = service;
  }

  @PostMapping("/results")
  public ApiResponse<MbtiDtos.MbtiResponse> save(Authentication authentication, @Valid @RequestBody MbtiDtos.MbtiRequest request) {
    return ApiResponse.ok("mbti saved", service.save(CurrentUser.from(authentication), request));
  }

  @GetMapping("/me")
  public ApiResponse<MbtiDtos.MbtiResponse> current(Authentication authentication) {
    return ApiResponse.ok(service.current(CurrentUser.from(authentication)));
  }
}
