package com.knowledgepath.api.quiz;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.ai.AiJob;
import com.knowledgepath.api.ai.AiJobStatus;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.learning.AssessmentContext;
import com.knowledgepath.api.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuizService {
  private final QuizAttemptRepository repository;
  private final ObjectMapper objectMapper;
  private final EntityManager entityManager;
  private final AssessmentContext assessmentContext;

  public QuizService(QuizAttemptRepository repository, ObjectMapper objectMapper,
      EntityManager entityManager, AssessmentContext assessmentContext) {
    this.repository = repository;
    this.objectMapper = objectMapper;
    this.entityManager = entityManager;
    this.assessmentContext = assessmentContext;
  }

  @Transactional
  public QuizDtos.AttemptResponse save(User user, QuizDtos.AttemptRequest request) {
    // 先锁定本人题单再读取提交记录，防止并发提交使用不同答案重复判分。
    AiJob job = entityManager.createQuery(
            "select j from AiJob j where j.id = :id and j.user = :user and j.type = 'quiz'", AiJob.class)
        .setParameter("id", request.jobId()).setParameter("user", user)
        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
        .getResultList().stream().findFirst()
        .orElseThrow(() -> new NotFoundException("未找到测验任务"));
    if (job.getStatus() != AiJobStatus.SUCCEEDED) {
      throw new BadRequestException("测验尚未生成成功");
    }
    String answers = writeJson(request.answers());
    var existing = repository.findByJobIdAndUser(job.getId(), user);
    if (existing.isPresent()) {
      if (!answers.equals(existing.get().getAnswersJson())) {
        throw new BadRequestException("该测验已经交卷，不能修改答案，请重新出题");
      }
      return toResponse(existing.get());
    }

    JsonNode input = readJobData(job.getInputJson());
    JsonNode questions = readJobData(job.getResultJson());
    long pathId = input.path("pathId").asLong();
    long nodeId = input.path("nodeId").asLong();
    if (pathId <= 0 || nodeId <= 0 || !questions.isArray() || questions.size() != 3
        || request.answers().size() != questions.size()) {
      throw new BadRequestException("题单无效或已过期，请重新出题");
    }
    var path = assessmentContext.find(user, pathId, nodeId);
    var node = path.getNodes().stream().filter(n -> n.getId().equals(nodeId))
        .findFirst().orElseThrow(() -> new NotFoundException("未找到测验节点"));
    if (!node.getTitle().equals(input.path("nodeTitle").asText())) {
      throw new BadRequestException("测验节点已变更，请重新出题");
    }
    int score = 0;
    for (int i = 0; i < questions.size(); i++) {
      JsonNode answer = questions.get(i).path("answer");
      if (!answer.isInt() || answer.intValue() < 0 || answer.intValue() > 3) {
        throw new BadRequestException("题单答案无效，请重新出题");
      }
      if (answer.intValue() == request.answers().get(i)) score++;
    }
    boolean passed = score >= 2 && input.path("countsForProgress").asBoolean(false)
        && input.path("batchRound").asInt(-1) == 0 && !"custom".equals(job.getProvider())
        && path.getGoalJson() == null && node.getTaskJson() == null && !"completed".equals(node.getStatus());
    QuizAttempt attempt = new QuizAttempt(user, job.getId(), pathId, nodeId, node.getTitle(),
        score, questions.size(), passed, job.getResultJson(), answers);
    return toResponse(repository.save(attempt));
  }

  @Transactional(readOnly = true)
  public boolean hasPassingAttempt(User user, Long pathId, Long nodeId, String jobId) {
    return jobId != null && jobId.length() == 36
        && repository.existsByUserAndPathIdAndNodeIdAndJobIdAndPassedTrue(user, pathId, nodeId, jobId);
  }

  @Transactional(readOnly = true)
  public List<QuizDtos.AttemptResponse> history(User user) {
    return repository.findTop30ByUserOrderByCreatedAtDesc(user).stream().map(this::toResponse).toList();
  }

  private QuizDtos.AttemptResponse toResponse(QuizAttempt attempt) {
    return new QuizDtos.AttemptResponse(
        attempt.getId(),
        attempt.getJobId(),
        attempt.getNodeTitle(),
        attempt.getScore(),
        attempt.getTotal(),
        attempt.isPassed(),
        readJson(attempt.getQuestionsJson()),
        readJson(attempt.getAnswersJson()),
        attempt.getCreatedAt());
  }

  private String writeJson(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (JsonProcessingException exception) {
      throw new BadRequestException("无法保存答案");
    }
  }

  private JsonNode readJobData(String json) {
    try {
      if (json != null) return objectMapper.readTree(json);
    } catch (JsonProcessingException ignored) {
      // 无法解析的题单不能判分。
    }
    throw new BadRequestException("题单无效，请重新出题");
  }

  private Object readJson(String json) {
    try {
      return objectMapper.readValue(json == null ? "[]" : json, Object.class);
    } catch (Exception exception) {
      return List.of();
    }
  }
}
