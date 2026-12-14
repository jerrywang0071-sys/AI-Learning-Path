package com.knowledgepath.api.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.user.User;
import com.knowledgepath.api.ai.AiJob;
import com.knowledgepath.api.ai.AiJobRepository;
import com.knowledgepath.api.ai.AiJobStatus;
import com.knowledgepath.api.daily.RewardService;
import com.knowledgepath.api.pet.PetService;
import com.knowledgepath.api.quiz.QuizService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningPathService {
  private final LearningPathRepository repository;
  private final LearningPathVersionRepository versionRepository;
  private final ObjectMapper objectMapper;
  private final ReviewReceipt reviewReceipt;
  private final AssessmentContext assessments;
  private final AiJobRepository jobs;
  private final QuizService quizzes;
  private final RewardService rewards;
  private final PetService pets;

  public LearningPathService(
      LearningPathRepository repository,
      LearningPathVersionRepository versionRepository,
      ObjectMapper objectMapper, ReviewReceipt reviewReceipt, AssessmentContext assessments,
      AiJobRepository jobs, QuizService quizzes, RewardService rewards, PetService pets) {
    this.assessments = assessments;
    this.jobs = jobs;
    this.quizzes = quizzes;
    this.rewards = rewards;
    this.pets = pets;
    this.repository = repository;
    this.versionRepository = versionRepository;
    this.objectMapper = objectMapper;
    this.reviewReceipt = reviewReceipt;
  }

  @Transactional(readOnly = true)
  public List<LearningDtos.LearningPathResponse> list(User user) {
    return repository.findTop20ByUserOrderByUpdatedAtDesc(user).stream().map(this::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public LearningDtos.LearningPathResponse get(User user, Long id) {
    return toResponse(repository.findByIdAndUser(id, user).orElseThrow(() -> new NotFoundException("Learning path not found")));
  }

  @Transactional
  public LearningDtos.LearningPathResponse create(User user, LearningDtos.LearningPathRequest request) {
    rewards.lock(user);
    String id = request.sourceJobId();
    var existing = repository.findBySourceJobIdAndUser(id, user);
    if (existing.isPresent()) return toResponse(existing.get());

    AiJob job = jobs.findByIdAndUser(id, user).orElseThrow(() -> new NotFoundException("路径生成任务不存在"));
    if (!"learning_path".equals(job.getType()) || job.getStatus() != AiJobStatus.SUCCEEDED
        || !(readObjectJson(job.getInputJson()) instanceof Map<?, ?> input)
        || !(readObjectJson(job.getResultJson()) instanceof Map<?, ?> result)
        || !(result.get("nodes") instanceof List<?> nodes) || nodes.isEmpty()) {
      throw new BadRequestException("请使用已成功生成的学习路径");
    }
    LearningPath path = new LearningPath(user, requiredText(input.get("topic"), 160),
        requiredText(result.get("title"), 200), text(result.get("description")),
        text(input.get("mbtiType")), job.getScopeProfileJson());
    path.bindSource(id);
    path.updateGoalJson(writeObjectJson(input.get("goal")));
    int order = 0;
    for (Object item : nodes) {
      if (!(item instanceof Map<?, ?> data)) throw new BadRequestException("学习节点无效");
      LearningNode node = new LearningNode(++order, requiredText(data.get("title"), 180),
          text(data.get("description")), writeJson(data.get("resources")), "[]", "locked");
      node.updateGuidance(path.getGoalJson() == null ? null : writeObjectJson(data.get("task")),
          null, text(data.get("resourceWarning")));
      path.addNode(node);
    }
    applyProgress(path);
    LearningPath saved = repository.saveAndFlush(path);
    saveVersion(saved, "created");
    return toResponse(saved);
  }

  private String text(Object value) {
    return value instanceof String s ? s : null;
  }

  private String requiredText(Object value, int max) {
    if (!(value instanceof String s) || s.isBlank() || s.length() > max) {
      throw new BadRequestException("学习内容为空或超出长度限制");
    }
    return s;
  }

  @Transactional
  public LearningDtos.LearningPathResponse update(User user, Long id, LearningDtos.LearningPathUpdateRequest request) {
    // Lock before any reads: concurrent completions, purchases and focus awards share this account.
    rewards.lock(user);
    LearningPath path = repository.findByIdAndUser(id, user)
        .orElseThrow(() -> new NotFoundException("Learning path not found"));
    long updateSequence = validateUpdate(path, request.expectedRevision(), request.updateSequence());
    if ((request.goal() != null && !request.goal().equals(readObjectJson(path.getGoalJson())))
        || (request.scopeProfile() != null && !request.scopeProfile().equals(readObjectJson(path.getScopeProfileJson())))) {
      throw new BadRequestException("调整目标或学习范围需要重新生成路径");
    }
    List<Long> completed = new ArrayList<>();
    if (request.nodes() != null) {
      mergeNodes(user, path, request.nodes(), completed);
    }
    applyProgress(path);
    path.acceptUpdateSequence(updateSequence);
    for (Long nodeId : completed) {
      rewards.onNodeCompleted(user, nodeId);
      pets.onNodeCompleted(user);
    }
    return flushVersionAndRespond(path, "updated");
  }

  private void mergeNodes(User user, LearningPath path, List<LearningDtos.LearningNodeRequest> requests,
      List<Long> completed) {
    if (requests.size() != path.getNodes().size()) throw new BadRequestException("不能增删已生成的节点");
    Map<Long, LearningNode> remaining = new HashMap<>();
    for (LearningNode node : path.getNodes()) remaining.put(node.getId(), node);
    for (var request : requests) {
      LearningNode node = request == null ? null : remaining.remove(request.id());
      if (node == null || node.getNodeOrder() != request.order() || !node.getTitle().equals(request.title())
          || (request.description() != null && !request.description().equals(
              node.getDescription() == null ? "" : node.getDescription()))
          || (request.task() != null && !request.task().equals(readObjectJson(node.getTaskJson())))) {
        throw new BadRequestException("不能替换学习节点或修改验收标准");
      }
      String status = node.getStatus();
      Map<String, Object> study = request.study();
      if ("completed".equals(status)) {
        if (request.status() != null && !"completed".equals(request.status())) {
          throw new BadRequestException("已通过的节点不能回退");
        }
        study = null;
      } else if ("completed".equals(request.status())) {
        if (!"unlocked".equals(status) || study == null) throw new BadRequestException("请先完成前置任务和考核");
        Map<?, ?> task = assessments.task(path, node);
        if (study.get("quizJobId") instanceof String quizId) {
          if (path.getGoalJson() != null || !quizzes.hasPassingAttempt(user, path.getId(), node.getId(), quizId)) {
            throw new BadRequestException("缺少本节点的合格测验记录");
          }
          study = new HashMap<>(study);
          study.remove("review");
        } else if (!(task.get("criteria") instanceof List<?> criteria) || !passedReview(study, criteria)
            || !reviewReceipt.valid(user.getId(), node.getId(), task, study)) {
          throw new BadRequestException("请先提交成果并通过本节点的评阅");
        }
        status = "completed";
        completed.add(node.getId());
      } else if (study != null && (study.containsKey("quizJobId")
          || (study.get("review") instanceof Map<?, ?> review && !Boolean.FALSE.equals(review.get("passed"))))) {
        throw new BadRequestException("不能自行写入通关记录");
      }
      if (study != null) validateStudy(study);
      node.update(node.getNodeOrder(), node.getTitle(), node.getDescription(),
          request.resources() == null ? node.getResourcesJson() : writeJson(request.resources()),
          request.viewedResources() == null ? node.getViewedResourcesJson() : writeJson(request.viewedResources()), status);
      node.updateGuidance(null, writeObjectJson(study), request.resourceWarning());
    }
  }

  private void validateStudy(Map<String, Object> study) {
    if (!Set.of("lesson", "remedies", "review", "quizJobId").containsAll(study.keySet())) {
      throw new BadRequestException("学习记录字段无效");
    }
    if (study.containsKey("lesson")) validateLesson(study.get("lesson"));
    if (study.containsKey("remedies")) {
      if (!(study.get("remedies") instanceof List<?> items) || items.size() > 2) {
        throw new BadRequestException("补课记录无效");
      }
      for (Object item : items) {
        validateLesson(item);
        requiredText(((Map<?, ?>) item).get("difficulty"), 300);
      }
    }
    if (study.containsKey("review") && (!(study.get("review") instanceof Map<?, ?> review)
        || !(review.get("criteria") instanceof List<?> criteria) || criteria.isEmpty() || criteria.size() > 12
        || !(review.get("checks") instanceof List<?> checks) || checks.size() != criteria.size()
        || !(review.get("next") instanceof String next) || next.length() > 450
        || criteria.stream().anyMatch(c -> !(c instanceof String))
        || checks.stream().anyMatch(c -> !(c instanceof Map<?, ?> check)
            || !(check.get("index") instanceof Integer i) || i < 1 || i > criteria.size()
            || !(check.get("met") instanceof Boolean) || !(check.get("feedback") instanceof String feedback)
            || feedback.length() > 500))) {
      throw new BadRequestException("评阅记录无效");
    }
  }

  private void validateLesson(Object lesson) {
    if (!(lesson instanceof Map<?, ?> item) || !(item.get("prerequisites") instanceof List<?> prerequisites)
        || prerequisites.size() > 3 || prerequisites.stream().anyMatch(p -> !(p instanceof String))
        || !(item.get("explanation") instanceof String) || !(item.get("example") instanceof String)
        || !(item.get("question") instanceof String) || !(item.get("answer") instanceof String)) {
      throw new BadRequestException("讲解记录无效");
    }
  }

  private void applyProgress(LearningPath path) {
    List<LearningNode> nodes = path.getNodes();
    if (nodes.isEmpty()) throw new BadRequestException("学习路径至少需要一个任务");
    nodes.sort(Comparator.comparingInt(LearningNode::getNodeOrder));
    Set<Integer> done = new HashSet<>();
    int order = 0;
    for (LearningNode node : nodes) {
      if (node.getNodeOrder() != ++order) throw new BadRequestException("学习节点编号无效");
      boolean ready = order == 1 || done.contains(order - 1);
      if (path.getGoalJson() != null) {
        Map<?, ?> task = assessments.task(path, node);
        if (!(task.get("deliverable") instanceof String deliverable) || deliverable.isBlank()
            || !(task.get("criteria") instanceof List<?> criteria) || criteria.isEmpty()
            || criteria.stream().anyMatch(item -> !(item instanceof String text) || text.isBlank())
            || !(task.get("dependsOn") instanceof List<?> dependencies)) {
          throw new BadRequestException("任务依赖或验收标准无效");
        }
        for (Object dependency : dependencies) {
          if (!(dependency instanceof Integer ref) || ref < 1 || ref >= order) {
            throw new BadRequestException("任务只能依赖先前的节点");
          }
        }
        ready = done.containsAll(dependencies);
      }
      if ("completed".equals(node.getStatus())) {
        if (!ready) throw new BadRequestException("前置任务尚未完成");
        done.add(order);
      } else {
        node.setReady(ready);
      }
    }
    path.setProgress(progress(path));
  }

  private int progress(LearningPath path) {
    if (path.getNodes().isEmpty()) return 0;
    long done = path.getNodes().stream().filter(node -> "completed".equals(node.getStatus())).count();
    return (int) Math.round(100.0 * done / path.getNodes().size());
  }

  private boolean passedReview(Object study, List<?> criteria) {
    if (!(study instanceof Map<?, ?> data) || !(data.get("review") instanceof Map<?, ?> review)
        || !Boolean.TRUE.equals(review.get("passed")) || !criteria.equals(review.get("criteria"))
        || !(review.get("next") instanceof String next) || next.isBlank()
        || !(review.get("checks") instanceof List<?> checks) || checks.size() != criteria.size()) return false;
    for (int i = 0; i < checks.size(); i++) {
      if (!(checks.get(i) instanceof Map<?, ?> check) || !Integer.valueOf(i + 1).equals(check.get("index"))
          || !Boolean.TRUE.equals(check.get("met")) || !(check.get("feedback") instanceof String feedback)
          || feedback.isBlank()) return false;
    }
    return true;
  }

  private LearningDtos.LearningPathResponse toResponse(LearningPath path) {
    return new LearningDtos.LearningPathResponse(
        path.getId(),
        path.getTopic(),
        path.getTitle(),
        path.getDescription(),
        path.getMbtiType(),
        readObjectJson(path.getScopeProfileJson()),
        progress(path),
        path.getNodes().stream().map(this::toNodeResponse).toList(),
        path.getCreatedAt(),
        path.getRevision(),
        path.getLastUpdateSequence(),
        readObjectJson(path.getGoalJson()));
  }

  private LearningDtos.LearningNodeResponse toNodeResponse(LearningNode node) {
    return new LearningDtos.LearningNodeResponse(
        node.getId(),
        node.getNodeOrder(),
        node.getTitle(),
        node.getDescription(),
        readJson(node.getResourcesJson()),
        readJson(node.getViewedResourcesJson()),
        node.getStatus(),
        readObjectJson(node.getTaskJson()),
        readObjectJson(node.getStudyJson()),
        node.getResourceWarning());
  }

  private String writeJson(Object value) {
    return writeObjectJson(value == null ? List.of() : value);
  }

  private String writeObjectJson(Object value) {
    if (value == null) {
      return null;
    }
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception exception) {
      throw new BadRequestException("无法序列化学习记录，请检查提交内容");
    }
  }

  private Object readJson(String json) {
    try {
      return objectMapper.readValue(json == null ? "[]" : json, Object.class);
    } catch (Exception exception) {
      return List.of();
    }
  }

  private Object readObjectJson(String json) {
    if (json == null || json.isBlank()) {
      return null;
    }
    try {
      return objectMapper.readValue(json, Object.class);
    } catch (Exception exception) {
      return null;
    }
  }

  private void saveVersion(LearningPath path, String reason) {
    versionRepository.save(new LearningPathVersion(path, reason, writeObjectJson(toResponse(path))));
  }

  private long validateUpdate(LearningPath path, Long expectedRevision, Long requestedSequence) {
    if (expectedRevision != null && expectedRevision != path.getRevision()) {
      throw new LearningPathConflictException(
          "Learning path revision conflict: expected " + expectedRevision + ", current " + path.getRevision());
    }
    long last = path.getLastUpdateSequence();
    long nextSequence;
    if (requestedSequence == null) {
      // 兼容旧客户端：未携带序列时自动递增；序列耗尽时拒绝而非溢出锁死（评审 W1-02）
      if (last == Long.MAX_VALUE) {
        throw new LearningPathConflictException("Learning path update sequence exhausted");
      }
      nextSequence = last + 1;
    } else {
      nextSequence = requestedSequence;
    }
    if (nextSequence > 9_007_199_254_740_991L || nextSequence - last > 1000) {
      throw new LearningPathConflictException("学习路径更新序列无效，请重新加载");
    }
    if (nextSequence <= last) {
      throw new LearningPathConflictException(
          "Learning path update is stale: sequence " + nextSequence
              + " is not newer than " + last);
    }
    return nextSequence;
  }

  private LearningDtos.LearningPathResponse flushVersionAndRespond(LearningPath path, String reason) {
    try {
      repository.flush();
    } catch (ObjectOptimisticLockingFailureException exception) {
      throw new LearningPathConflictException("Learning path was updated concurrently; reload and retry");
    }
    saveVersion(path, reason);
    return toResponse(path);
  }
}
