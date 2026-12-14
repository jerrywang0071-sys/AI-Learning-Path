package com.knowledgepath.api.resource;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.security.CurrentUser;
import com.knowledgepath.api.user.User;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {
  private final ResourceService service;
  private final VideoSummaryService videoSummaryService;

  private final ResourceTickets tickets;

  public ResourceController(ResourceService service, VideoSummaryService videoSummaryService, ResourceTickets tickets) {
    this.tickets = tickets;
    this.service = service;
    this.videoSummaryService = videoSummaryService;
  }

  @GetMapping("/search")
  public ApiResponse<ResourceDtos.ResourceSearchResponse> search(
      Authentication authentication,
      @RequestParam(defaultValue = "") String query,
      @RequestParam(required = false) String mbti) {
    return results(authentication, query, mbti, 20, ResourceProvider.Scope.ALL);
  }

  @GetMapping("/videos/search")
  public ApiResponse<ResourceDtos.ResourceSearchResponse> searchVerifiedVideos(
      Authentication authentication,
      @RequestParam String query,
      @RequestParam(required = false) String mbti,
      @RequestParam(defaultValue = "5") int limit) {
    return results(authentication, query, mbti, Math.clamp(limit, 1, 10), ResourceProvider.Scope.VIDEO);
  }

  private ApiResponse<ResourceDtos.ResourceSearchResponse> results(
      Authentication authentication, String query, String mbti, int limit, ResourceProvider.Scope scope) {
    if (query.length() > 500 || (mbti != null && mbti.length() > 32)) {
      throw new BadRequestException("搜索条件过长");
    }
    String topic = query.trim();
    User user = authentication != null && authentication.getPrincipal() instanceof User u ? u : null;
    List<ResourceDtos.ResourceResponse> matches;
    if (user == null) {
      matches = service.searchLocal(topic, mbti, limit, scope);
    } else if (scope == ResourceProvider.Scope.VIDEO) {
      matches = service.searchVerifiedVideos(topic, mbti, limit);
    } else {
      matches = service.search(topic, mbti);
    }
    return ApiResponse.ok(new ResourceDtos.ResourceSearchResponse(matches.stream()
        .map(resource -> new ResourceDtos.SearchItem(resource, tickets.issue(user, resource)))
        .toList()));
  }

  @PostMapping("/import")
  public ApiResponse<ResourceDtos.ResourceResponse> importResource(@Valid @RequestBody ResourceDtos.ResourceRequest request) {
    return ApiResponse.ok("imported", service.importResource(request));
  }

  @PostMapping("/refresh")
  public ApiResponse<ResourceDtos.RefreshResponse> refresh(Authentication authentication, @Valid @RequestBody ResourceDtos.RefreshRequest request) {
    return ApiResponse.ok("refresh queued", service.refreshAsync(CurrentUser.from(authentication), request.topic()));
  }

  @PostMapping("/{id}/feedback")
  public ApiResponse<Long> feedback(
      Authentication authentication,
      @PathVariable Long id,
      @Valid @RequestBody ResourceDtos.FeedbackRequest request) {
    return ApiResponse.ok("feedback saved", service.feedback(CurrentUser.from(authentication), id, request.action()));
  }

  @PostMapping("/summary")
  public ApiResponse<VideoSummaryDtos.SummaryResponse> temporarySummary(
      Authentication authentication,
      @Valid @RequestBody VideoSummaryDtos.SummaryRequest request) {
    User user = CurrentUser.from(authentication);
    return ApiResponse.ok("video summary generated",
        videoSummaryService.generateTemporary(user, tickets.resolve(user, request.ticket()), request));
  }

  @PostMapping("/{id}/summary")
  public ApiResponse<VideoSummaryDtos.SummaryResponse> videoSummary(
      Authentication authentication,
      @PathVariable Long id,
      @Valid @RequestBody VideoSummaryDtos.SummaryRequest request) {
    return ApiResponse.ok(
        "video summary generated",
        videoSummaryService.generate(CurrentUser.from(authentication), id, request));
  }
}
