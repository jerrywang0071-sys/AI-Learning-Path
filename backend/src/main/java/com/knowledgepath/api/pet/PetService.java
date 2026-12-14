package com.knowledgepath.api.pet;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.config.AppProperties;
import com.knowledgepath.api.daily.RewardService;
import com.knowledgepath.api.user.User;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.NoSuchFileException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PetService {
  private static final long MAX_BYTES = 8L * 1024 * 1024;
  private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");
  private static final Set<String> PETDEX_TYPES = Set.of("image/png", "image/webp");

  private final PetStateRepository stateRepository;
  private final PetAssetRepository assetRepository;
  private final AppProperties properties;
  private final RewardService rewards;

  public PetService(PetStateRepository stateRepository, PetAssetRepository assetRepository, AppProperties properties,
                    RewardService rewards) {
    this.stateRepository = stateRepository;
    this.assetRepository = assetRepository;
    this.properties = properties;
    this.rewards = rewards;
  }

  @Transactional
  public PetDtos.PetStateResponse current(User user) {
    return toStateResponse(lockedState(user), user);
  }

  @Transactional
  public PetDtos.PetStateResponse act(User user, String action, long actionVersion) {
    PetState state = lockedState(user);
    int price = state.act(action, actionVersion);
    // A failed debit rolls back the action and its version in this same transaction.
    if (price > 0) rewards.spend(user, price);
    return toStateResponse(state, user);
  }

  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
  public void onNodeCompleted(User user) {
    PetState state = lockedState(user);
    boolean metGoal = state.isDead() && rewards.completedToday(user) >= rewards.dailyGoal(user);
    state.onNodeCompleted(LocalDate.now(), metGoal);
  }

  private PetState lockedState(User user) {
    rewards.lock(user);
    PetState state = stateRepository.findByUser(user).orElseGet(() -> stateRepository.save(new PetState(user)));
    state.advance(Instant.now().getEpochSecond());
    return state;
  }

  @Transactional
  public PetDtos.PetAssetResponse upload(User user, String visualMode, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BadRequestException("Pet asset file is required");
    }
    if (file.getSize() > MAX_BYTES) {
      throw new BadRequestException("Pet asset cannot exceed 8MB");
    }
    String mode = visualMode == null || visualMode.isBlank() ? "image" : visualMode;
    if (!"image".equals(mode) && !"petdex".equals(mode)) {
      throw new BadRequestException("Unsupported pet visual mode");
    }
    String contentType = file.getContentType() == null ? "" : file.getContentType();
    Set<String> allowedTypes = "petdex".equals(mode) ? PETDEX_TYPES : IMAGE_TYPES;
    if (!allowedTypes.contains(contentType)) {
      throw new BadRequestException("Unsupported pet asset type");
    }

    try {
      byte[] bytes = file.getBytes();
      if (!looksLikeImage(contentType, bytes)) {
        throw new BadRequestException("Pet asset content does not match the declared image type");
      }
      if ("petdex".equals(mode)) {
        validatePetDexDimensions(contentType, bytes);
      }
      PetState state = lockedState(user);
      String extension = Map.of(
          "image/png", ".png",
          "image/jpeg", ".jpg",
          "image/webp", ".webp",
          "image/gif", ".gif").getOrDefault(contentType, ".bin");
      Path uploadDir = Path.of(properties.getUpload().getPetDir(), String.valueOf(user.getId()))
          .toAbsolutePath()
          .normalize();
      Files.createDirectories(uploadDir);
      Path target = uploadDir.resolve(java.util.UUID.randomUUID() + extension).normalize();
      if (!target.startsWith(uploadDir)) {
        throw new BadRequestException("Invalid upload path");
      }
      Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
      PetAsset asset = assetRepository.save(new PetAsset(
          user,
          mode,
          safeFilename(file.getOriginalFilename()),
          contentType,
          file.getSize(),
          target.toString()));
      state.setActiveAssetId(asset.getId());
      return PetDtos.PetAssetResponse.from(asset);
    } catch (BadRequestException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new BadRequestException("Unable to save pet asset");
    }
  }

  @Transactional
  public PetDtos.PetStateResponse activeAsset(User user, String assetId) {
    PetState state = lockedState(user);
    if (assetId == null || assetId.isBlank()) {
      state.setActiveAssetId(null);
      return toStateResponse(state, user);
    }
    PetAsset asset = assetRepository.findByIdAndUser(assetId, user).orElseThrow(() -> new NotFoundException("Pet asset not found"));
    state.setActiveAssetId(asset.getId());
    return toStateResponse(state, user);
  }

  @Transactional(readOnly = true)
  public List<PetDtos.PetAssetResponse> assets(User user) {
    return assetRepository.findAllByUserOrderByCreatedAtDesc(user).stream()
        .map(PetDtos.PetAssetResponse::from)
        .toList();
  }

  @Transactional(readOnly = true)
  public PetAssetContent content(User user, String assetId) {
    PetAsset asset = assetRepository.findByIdAndUser(assetId, user).orElseThrow(() -> new NotFoundException("Pet asset not found"));
    try {
      return new PetAssetContent(asset.getContentType(), Files.readAllBytes(Path.of(asset.getStoragePath())));
    } catch (NoSuchFileException exception) {
      throw new NotFoundException("Pet asset content not found");
    } catch (Exception exception) {
      throw new BadRequestException("Unable to read pet asset");
    }
  }

  private PetDtos.PetStateResponse toStateResponse(PetState state, User user) {
    PetAsset activeAsset = state.getActiveAssetId() == null
        ? null
        : assetRepository.findByIdAndUser(state.getActiveAssetId(), user).orElse(null);
    return PetDtos.PetStateResponse.from(state, activeAsset, rewards.balance(user));
  }

  private void validatePetDexDimensions(String contentType, byte[] bytes) {
    ImageDimensions dimensions;
    if ("image/png".equals(contentType)) {
      ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
      dimensions = new ImageDimensions(buffer.getInt(16), buffer.getInt(20));
    } else if ("image/webp".equals(contentType)) {
      dimensions = readWebpDimensions(bytes);
    } else {
      throw new BadRequestException("Unsupported PetDex spritesheet type");
    }
    if (dimensions.width() != 1536 || dimensions.height() != 1872) {
      throw new BadRequestException("PetDex spritesheet must be 1536x1872 pixels");
    }
  }

  private ImageDimensions readWebpDimensions(byte[] bytes) {
    if (bytes.length >= 30 && isChunk(bytes, "VP8X")) {
      return new ImageDimensions(1 + uint24LittleEndian(bytes, 24), 1 + uint24LittleEndian(bytes, 27));
    }
    if (bytes.length >= 25 && isChunk(bytes, "VP8L")) {
      int bits = (bytes[21] & 0xff)
          | ((bytes[22] & 0xff) << 8)
          | ((bytes[23] & 0xff) << 16)
          | ((bytes[24] & 0xff) << 24);
      return new ImageDimensions((bits & 0x3fff) + 1, ((bits >>> 14) & 0x3fff) + 1);
    }
    if (bytes.length >= 30 && isChunk(bytes, "VP8 ")) {
      int width = ((bytes[26] & 0xff) | ((bytes[27] & 0xff) << 8)) & 0x3fff;
      int height = ((bytes[28] & 0xff) | ((bytes[29] & 0xff) << 8)) & 0x3fff;
      return new ImageDimensions(width, height);
    }
    throw new BadRequestException("Unsupported PetDex WebP bitstream");
  }

  private boolean isChunk(byte[] bytes, String chunk) {
    return bytes[12] == chunk.charAt(0)
        && bytes[13] == chunk.charAt(1)
        && bytes[14] == chunk.charAt(2)
        && bytes[15] == chunk.charAt(3);
  }

  private int uint24LittleEndian(byte[] bytes, int offset) {
    return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8) | ((bytes[offset + 2] & 0xff) << 16);
  }

  private String safeFilename(String filename) {
    if (filename == null || filename.isBlank()) {
      return "pet-asset";
    }
    String safe = filename.replaceAll("[^a-zA-Z0-9._-]", "_");
    return safe.substring(0, Math.min(120, safe.length()));
  }

  private boolean looksLikeImage(String contentType, byte[] bytes) {
    if (bytes.length < 4) {
      return false;
    }
    if ("image/png".equals(contentType)) {
      return bytes.length >= 33
          && (bytes[0] & 0xff) == 0x89
          && bytes[1] == 0x50
          && bytes[2] == 0x4e
          && bytes[3] == 0x47
          && bytes[4] == 0x0d
          && bytes[5] == 0x0a
          && bytes[6] == 0x1a
          && bytes[7] == 0x0a
          && ByteBuffer.wrap(bytes).getInt(8) == 13
          && isChunk(bytes, "IHDR");
    }
    if ("image/jpeg".equals(contentType)) {
      return (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
    }
    if ("image/gif".equals(contentType)) {
      return bytes.length >= 6
          && bytes[0] == 0x47
          && bytes[1] == 0x49
          && bytes[2] == 0x46
          && bytes[3] == 0x38
          && (bytes[4] == 0x37 || bytes[4] == 0x39)
          && bytes[5] == 0x61;
    }
    if ("image/webp".equals(contentType)) {
      return bytes.length >= 12
          && bytes[0] == 0x52
          && bytes[1] == 0x49
          && bytes[2] == 0x46
          && bytes[3] == 0x46
          && bytes[8] == 0x57
          && bytes[9] == 0x45
          && bytes[10] == 0x42
          && bytes[11] == 0x50;
    }
    return false;
  }

  public record PetAssetContent(String contentType, byte[] bytes) {
  }

  private record ImageDimensions(int width, int height) {
  }
}
