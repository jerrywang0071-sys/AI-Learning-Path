package com.knowledgepath.api.resource;

import com.fasterxml.jackson.databind.JsonNode;
import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.resource.ResourceDtos.SearchItem;
import com.knowledgepath.api.security.CurrentUser;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/resources/personal")
public class PersonalResourceController {
  private final PersonalResourceService service;

  public PersonalResourceController(PersonalResourceService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<Map<String, List<SearchItem>>> list(Authentication authentication) {
    return ApiResponse.ok(Map.of("resources", service.list(CurrentUser.from(authentication))));
  }

  @PostMapping
  public ApiResponse<SearchItem> save(Authentication authentication, @RequestBody JsonNode body) {
    if (!body.isObject() || body.size() != 1 || !body.path("ticket").isTextual()) {
      throw new BadRequestException("保存个人资源时仅接受资源凭证");
    }
    return ApiResponse.ok(service.save(CurrentUser.from(authentication), body.get("ticket").textValue()));
  }
}
