package com.knowledgepath.api.mbti;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.user.User;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MbtiService {
  private final MbtiResultRepository repository;
  private final ObjectMapper objectMapper;

  public MbtiService(MbtiResultRepository repository, ObjectMapper objectMapper) {
    this.repository = repository;
    this.objectMapper = objectMapper;
  }

  @Transactional
  public MbtiDtos.MbtiResponse save(User user, MbtiDtos.MbtiRequest request) {
    MbtiResult result = new MbtiResult(user, request.type(), request.mode(), writeJson(request.scores()));
    return toResponse(repository.save(result));
  }

  @Transactional(readOnly = true)
  public MbtiDtos.MbtiResponse current(User user) {
    return repository.findTopByUserOrderByCreatedAtDesc(user).map(this::toResponse).orElse(null);
  }

  private MbtiDtos.MbtiResponse toResponse(MbtiResult result) {
    return new MbtiDtos.MbtiResponse(result.getId(), result.getType(), result.getMode(), readJson(result.getScoresJson()), result.getCreatedAt());
  }

  private String writeJson(Object value) {
    try {
      return objectMapper.writeValueAsString(value == null ? Map.of() : value);
    } catch (Exception exception) {
      return "{}";
    }
  }

  private Object readJson(String json) {
    try {
      return objectMapper.readValue(json == null ? "{}" : json, Object.class);
    } catch (Exception exception) {
      return Map.of();
    }
  }
}
