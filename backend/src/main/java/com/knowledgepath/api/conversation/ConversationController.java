package com.knowledgepath.api.conversation;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {
  private final ConversationService service;

  public ConversationController(ConversationService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<List<ConversationDtos.ConversationResponse>> list(Authentication authentication) {
    return ApiResponse.ok(service.list(CurrentUser.from(authentication)));
  }

  @PostMapping
  public ApiResponse<ConversationDtos.ConversationResponse> create(
      Authentication authentication,
      @Valid @RequestBody ConversationDtos.ConversationRequest request) {
    return ApiResponse.ok("created", service.create(CurrentUser.from(authentication), request));
  }

  @GetMapping("/{id}")
  public ApiResponse<ConversationDtos.ConversationResponse> get(Authentication authentication, @PathVariable Long id) {
    return ApiResponse.ok(service.get(CurrentUser.from(authentication), id));
  }

  @PutMapping("/{id}")
  public ApiResponse<ConversationDtos.ConversationResponse> update(
      Authentication authentication,
      @PathVariable Long id,
      @Valid @RequestBody ConversationDtos.ConversationRequest request) {
    return ApiResponse.ok("updated", service.update(CurrentUser.from(authentication), id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(Authentication authentication, @PathVariable Long id) {
    service.delete(CurrentUser.from(authentication), id);
    return ApiResponse.ok("deleted", null);
  }

  @PostMapping("/{id}/messages")
  public ApiResponse<ConversationDtos.MessageResponse> addMessage(
      Authentication authentication,
      @PathVariable Long id,
      @Valid @RequestBody ConversationDtos.MessageRequest request) {
    return ApiResponse.ok("message saved", service.addMessage(CurrentUser.from(authentication), id, request));
  }
}
