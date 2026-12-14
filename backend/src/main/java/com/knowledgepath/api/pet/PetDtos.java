package com.knowledgepath.api.pet;

import java.time.LocalDateTime;
import java.util.List;

public final class PetDtos {
  private PetDtos() {
  }

  public record ActiveAssetRequest(String assetId) {
  }

  public record PetAssetList(List<PetAssetResponse> assets) {
  }

  public record PetStateResponse(
      Long id,
      int hp,
      int hunger,
      int thirst,
      int mood,
      int experience,
      boolean sick,
      boolean dead,
      long actionVersion,
      int coins,
      String activeAssetId,
      PetAssetResponse activeAsset) {
    public static PetStateResponse from(PetState state, PetAsset activeAsset, int coins) {
      return new PetStateResponse(
          state.getId(),
          state.getHp(),
          state.getHunger(),
          state.getThirst(),
          state.getMood(),
          state.getExperience(),
          state.isSick(),
          state.isDead(),
          state.getActionVersion(),
          coins,
          state.getActiveAssetId(),
          activeAsset == null ? null : PetAssetResponse.from(activeAsset));
    }
  }

  public record PetAssetResponse(
      String id,
      String visualMode,
      String originalFilename,
      String contentType,
      long sizeBytes,
      String contentUrl,
      LocalDateTime createdAt) {
    public static PetAssetResponse from(PetAsset asset) {
      return new PetAssetResponse(
          asset.getId(),
          asset.getVisualMode(),
          asset.getOriginalFilename(),
          asset.getContentType(),
          asset.getSizeBytes(),
          "/api/pet/assets/" + asset.getId() + "/content",
          asset.getCreatedAt());
    }
  }
}
