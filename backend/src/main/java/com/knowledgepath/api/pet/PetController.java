package com.knowledgepath.api.pet;

import com.fasterxml.jackson.databind.JsonNode;
import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/pet")
public class PetController {
  private final PetService service;

  public PetController(PetService service) {
    this.service = service;
  }

  @GetMapping("/me")
  public ApiResponse<PetDtos.PetStateResponse> me(Authentication authentication) {
    return ApiResponse.ok(service.current(CurrentUser.from(authentication)));
  }

  @PutMapping("/state")
  public ApiResponse<Void> rejectStateWrite() {
    throw new BadRequestException("宠物状态由服务端计算，请刷新页面后使用宠物操作");
  }

  @PostMapping("/actions")
  public ApiResponse<PetDtos.PetStateResponse> act(Authentication authentication, @RequestBody JsonNode body) {
    JsonNode version = body.path("actionVersion");
    if (body.size() != 2 || !body.path("action").isTextual()
        || !version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
      throw new BadRequestException("请仅提交宠物操作和当前操作版本");
    }
    return ApiResponse.ok(service.act(CurrentUser.from(authentication), body.get("action").textValue(), version.longValue()));
  }

  @PostMapping("/assets")
  public ApiResponse<PetDtos.PetAssetResponse> upload(
      Authentication authentication,
      @RequestParam(defaultValue = "image") String visualMode,
      @RequestParam("file") MultipartFile file) {
    return ApiResponse.ok("asset uploaded", service.upload(CurrentUser.from(authentication), visualMode, file));
  }

  @GetMapping("/assets")
  public ApiResponse<PetDtos.PetAssetList> assets(Authentication authentication) {
    return ApiResponse.ok(new PetDtos.PetAssetList(service.assets(CurrentUser.from(authentication))));
  }

  @PutMapping("/active-asset")
  public ApiResponse<PetDtos.PetStateResponse> activeAsset(
      Authentication authentication,
      @Valid @RequestBody PetDtos.ActiveAssetRequest request) {
    return ApiResponse.ok("active asset updated", service.activeAsset(CurrentUser.from(authentication), request.assetId()));
  }

  @GetMapping("/assets/{id}/content")
  public ResponseEntity<byte[]> content(Authentication authentication, @PathVariable String id) {
    PetService.PetAssetContent content = service.content(CurrentUser.from(authentication), id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(content.contentType()))
        .body(content.bytes());
  }
}
