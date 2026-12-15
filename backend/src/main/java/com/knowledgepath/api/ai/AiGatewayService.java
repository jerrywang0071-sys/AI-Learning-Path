package com.knowledgepath.api.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.config.AppProperties;
import com.knowledgepath.api.learning.AssessmentContext;
import com.knowledgepath.api.learning.ReviewReceipt;
import com.knowledgepath.api.logging.OperationAudit;
import com.knowledgepath.api.quality.MathCourseScope;
import com.knowledgepath.api.quality.ResourceMatchService;
import com.knowledgepath.api.quiz.FactAssertionValidator;
import com.knowledgepath.api.quiz.QuizQuestionRegistry;
import com.knowledgepath.api.resource.ResourceDtos;
import com.knowledgepath.api.resource.ResourceRelevanceService;
import com.knowledgepath.api.resource.ResourceUrlNormalizer;
import com.knowledgepath.api.resource.ResourceService;
import com.knowledgepath.api.resource.ResourceTickets;
import com.knowledgepath.api.resource.ResourceVerificationService;
import com.knowledgepath.api.user.AuthService;
import com.knowledgepath.api.user.User;
import java.net.URI;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.knowledgepath.api.resource.SecureResourceHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiGatewayService {
  private static final Logger log = LoggerFactory.getLogger(AiGatewayService.class);
  private static final Duration AI_REQUEST_TIMEOUT = Duration.ofMinutes(30);
  private static final String CANCELLED_MESSAGE = "用户已取消该任务。";

  private final AiJobRepository jobRepository;
  private final AiJobDispatcher jobDispatcher;
  private final AiPromptFactory promptFactory;
  private final ScopeProfileResolver scopeProfileResolver;
  private final ResourceVerificationService resourceVerificationService;
  private final ResourceService resourceService;
  private final ResourceTickets resourceTickets;
  private final ResourceMatchService resourceMatchService;
  private final ResourceRelevanceService resourceRelevanceService;
  private final QuizQuestionRegistry quizQuestionRegistry;
  private final AssessmentContext assessmentContext;
  private final AuthService authService;
  private final AppProperties properties;
  private final ObjectMapper objectMapper;
  private final ReviewReceipt reviewReceipt;
  private final HttpClient httpClient;

  public AiGatewayService(
      AiJobRepository jobRepository,
      AiJobDispatcher jobDispatcher,
      AiPromptFactory promptFactory,
      ScopeProfileResolver scopeProfileResolver,
      ResourceVerificationService resourceVerificationService,
      ResourceService resourceService,
      ResourceTickets resourceTickets,
      ResourceMatchService resourceMatchService,
      ResourceRelevanceService resourceRelevanceService,
      QuizQuestionRegistry quizQuestionRegistry,
      AssessmentContext assessmentContext,
      AuthService authService,
      AppProperties properties,
      ObjectMapper objectMapper, ReviewReceipt reviewReceipt) {
    this.jobRepository = jobRepository;
    this.jobDispatcher = jobDispatcher;
    this.promptFactory = promptFactory;
    this.scopeProfileResolver = scopeProfileResolver;
    this.resourceVerificationService = resourceVerificationService;
    this.resourceService = resourceService;
    this.resourceTickets = resourceTickets;
    this.resourceMatchService = resourceMatchService;
    this.resourceRelevanceService = resourceRelevanceService;
    this.quizQuestionRegistry = quizQuestionRegistry;
    this.assessmentContext = assessmentContext;
    this.authService = authService;
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.reviewReceipt = reviewReceipt;
    this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
  }

  /** 资源附着阶段需要的模型调用上下文（来自 AI 任务的用户与 BYOK 配置）。 */
  record AiContext(
      User user,
      String provider,
      String model,
      String customApiBaseUrl,
      String customApiModel) {
  }

  public AiDtos.AiJobResponse createLearningPath(User user, AiDtos.LearningPathRequest request) {
    String provider = normalizeProvider(request.provider());
    String model = modelOrDefault(provider, request.model(), request.customApiModel());
    ScopeProfileResolver.Resolution scopeResolution = scopeProfileResolver.resolve(request.topic(), request.scopeProfile());
    AiDtos.ScopeProfile scopeProfile = scopeResolution.profile();
    Map<String, Object> goal = checkedGoal(request.goal());
    String prompt = pathPrompt(request.topic(), request.mbtiType(), scopeProfile, goal);
    Map<String, Object> input = new LinkedHashMap<>();
    if (goal != null) {
      input.put("goal", goal);
    }
    input.put("topic", request.topic());
    input.put("mbtiType", request.mbtiType());
    input.put("customApiBaseUrl", request.customApiBaseUrl());
    input.put("scopeProfile", scopeProfile);
    AiJob job = jobRepository.save(new AiJob(user, "learning_path", provider, model, prompt, toJson(input)));
    job.initialize(AiJobPhase.SCOPE_DEFINITION, 0, "正在锁定学习路径范围。", toJson(scopeProfile));
    jobRepository.save(job);
    dispatchJob(user.getId(), job.getId(), job.getType());
    return response(job);
  }

  // Short interactive turns are not retained as AI jobs. Only the selected feedback
  // and lesson are saved with the learner's path by the client.
  public Map<String, Object> guidance(User user, AiDtos.GuidanceRequest request) {
    StudyImage image = StudyImage.read(request.imageDataUrl(), request.action());
    boolean grading = "review".equals(request.action());
    if (grading && "custom".equals(normalizeProvider(request.provider()))) {
      throw new BadRequestException("自定义接口可用于学习，正式评阅请切换为内置供应商");
    }
    Map<String, Object> payload = grading ? assessmentContext.review(user, request.payload())
        : new LinkedHashMap<>(request.payload());
    payload.put("hasImage", image != null);
    String data = toJson(payload);
    if (data.length() > 24000) {
      throw new BadRequestException("本次材料过长，请选取相关片段后再试");
    }
    String action = request.action();
    boolean planning = switch (action) {
      case "explore", "diagnose" -> true;
      case "lesson", "remedy", "review" -> false;
      default -> throw new BadRequestException("不支持的辅导操作");
    };
    String prompt = planning ? GoalPrompts.prompt(action, data) : NodeCoachPrompts.prompt(action, data);
    String response;
    try {
      String provider = normalizeProvider(request.provider());
      response = callModel(user, provider, modelOrDefault(provider, request.model(), request.customApiModel()),
          request.customApiBaseUrl(), prompt, image);
    } catch (BadRequestException error) {
      throw error;
    } catch (Exception error) {
      throw new BadRequestException("暂时无法获得模型回复，请检查连接和模型设置后重试");
    }
    try {
      Map<String, Object> result = parseObject(response);
      if (result != null) {
        if (planning) return GoalPrompts.validate(action, result);
        Map<String, Object> validated = NodeCoachPrompts.validate(action, result, payload);
        if (grading && Boolean.TRUE.equals(validated.get("passed")) && payload.get("nodeId") instanceof Number id
            && payload.get("deliverable") instanceof String) {
          validated = new LinkedHashMap<>(validated);
          validated.put("receipt", reviewReceipt.issue(user.getId(), id.longValue(), payload, validated));
        }
        return validated;
      }
    } catch (BadRequestException error) {
      throw error;
    } catch (Exception malformed) {
      // Avoid returning excerpts of student work or model output on parse errors.
    }
    throw new BadRequestException("本次模型回复格式不完整，请重试");
  }

  private String pathPrompt(String topic, String mbtiType, AiDtos.ScopeProfile scope, Map<String, Object> goal) {
    return goal == null ? promptFactory.learningPathPrompt(topic, mbtiType, scope)
        : GoalPrompts.pathPrompt(topic, toJson(goal), scope);
  }

  private Map<String, Object> goalFromInput(Map<String, Object> input) {
    return input.get("goal") == null ? null : parseInput(toJson(input.get("goal")));
  }

  private Map<String, Object> checkedGoal(Map<String, Object> goal) {
    if (goal == null) return null;
    if (!(goal.get("level") instanceof Integer level) || level < 1 || level > 6
        || !(goal.get("objective") instanceof String objective) || objective.isBlank() || objective.length() > 160
        || !(goal.get("route") instanceof String route) || route.isBlank() || route.length() > 200
        || !(goal.get("background") instanceof String background) || background.length() > 300
        || !(goal.get("diagnosis") instanceof List<?> diagnosis) || diagnosis.size() > 5
        || !(goal.getOrDefault("completedSkills", List.of()) instanceof List<?> skills) || skills.size() > 24
        || skills.stream().anyMatch(value -> !(value instanceof String s) || s.length() > 180)) {
      throw new BadRequestException("目标、路线或起点信息不完整，请重新确认");
    }
    for (Object item : diagnosis) {
      if (!(item instanceof Map<?, ?> entry) || !(entry.get("skill") instanceof String skill)
          || skill.isBlank() || skill.length() > 80 || entry.size() != 2
          || !Set.of("known", "review", "unknown", "untested").contains(String.valueOf(entry.get("state")))) {
        throw new BadRequestException("起点诊断格式不正确");
      }
    }
    return Map.of("level", level, "objective", objective, "route", route, "background", background,
        "diagnosis", diagnosis, "completedSkills", skills);
  }

  public AiDtos.AiJobResponse createQuiz(User user, AiDtos.QuizRequest request) {
    var path = assessmentContext.find(user, request.pathId(), request.nodeId());
    var node = path.getNodes().stream().filter(n -> request.nodeId().equals(n.getId()))
        .findFirst().orElseThrow(() -> new NotFoundException("未找到测验节点"));
    String provider = normalizeProvider(request.provider());
    String model = modelOrDefault(provider, request.model(), request.customApiModel());
    int batchRound = request.batchRound() == null ? 0 : request.batchRound();
    List<Map<String, Object>> issuedSummary = quizQuestionRegistry.issuedSummary(user);
    AiDtos.ScopeProfile scopeProfile = readJson(path.getScopeProfileJson(), AiDtos.ScopeProfile.class);
    String prompt = promptFactory.quizPrompt(
        node.getTitle(),
        node.getDescription(),
        batchRound,
        issuedSummary,
        List.of(),
        List.of(),
        scopeProfile);
    Map<String, Object> input = new LinkedHashMap<>();
    input.put("pathId", path.getId());
    input.put("nodeId", node.getId());
    input.put("nodeTitle", node.getTitle());
    input.put("nodeDescription", node.getDescription());
    input.put("countsForProgress", path.getGoalJson() == null && node.getTaskJson() == null
        && !"completed".equals(node.getStatus()) && batchRound == 0 && !"custom".equals(provider));
    input.put("customApiBaseUrl", request.customApiBaseUrl());
    input.put("batchRound", batchRound);
    input.put("scopeProfile", scopeProfile);
    AiJob job = jobRepository.save(new AiJob(user, "quiz", provider, model, prompt, toJson(input)));
    job.initialize(AiJobPhase.QUIZ_GENERATION, 0, "等待生成测验。", null);
    jobRepository.save(job);
    dispatchJob(user.getId(), job.getId(), job.getType());
    return response(job);
  }

  @Transactional(readOnly = true)
  public AiDtos.AiJobResponse getJob(User user, String id) {
    return response(jobRepository.findByIdAndUser(id, user).orElseThrow(() -> new NotFoundException("AI job not found")));
  }

  public AiDtos.AiJobResponse answerClarification(
      User user,
      String id,
      AiDtos.ClarificationAnswer request) {
    AiJob job = jobRepository.findByIdAndUser(id, user)
        .orElseThrow(() -> new NotFoundException("AI job not found"));
    if (job.getStatus() != AiJobStatus.NEEDS_INPUT || !"learning_path".equals(job.getType())) {
      throw new BadRequestException("AI job is not waiting for clarification");
    }
    Map<String, Object> input = parseInput(job.getInputJson());
    AiDtos.ScopeProfile currentProfile = readJson(job.getScopeProfileJson(), AiDtos.ScopeProfile.class);
    AiDtos.Clarification clarification = readJson(job.getClarificationJson(), AiDtos.Clarification.class);
    if (currentProfile == null || clarification == null) {
      throw new BadRequestException("AI job clarification context is unavailable");
    }
    String topic = stringInput(input, "topic");
    AiDtos.ScopeProfile resolvedProfile;
    try {
      resolvedProfile = scopeProfileResolver.validateAnsweredProfile(
          topic,
          objectMapper.readValue(
              callModel(
                  user,
                  job.getProvider(),
                  job.getModel(),
                  stringInput(input, "customApiBaseUrl"),
                  promptFactory.scopeAnswerPrompt(topic, currentProfile, clarification, request.answer())),
              AiDtos.ScopeProfile.class));
    } catch (BadRequestException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new BadRequestException("AI 无法根据澄清答案锁定学习范围，请重试");
    }
    input.put("scopeProfile", resolvedProfile);
    String prompt = pathPrompt(
        stringInput(input, "topic"),
        stringInput(input, "mbtiType"),
        resolvedProfile, goalFromInput(input));
    job.resumeAfterClarification(prompt, toJson(input), toJson(resolvedProfile));
    jobRepository.save(job);
    dispatchJob(user.getId(), job.getId(), job.getType());
    return response(job);
  }

  private ScopeProfileResolver.Resolution resolveScopeWithModel(
      User user,
      String provider,
      String model,
      String customApiBaseUrl,
      String topic,
      AiDtos.ScopeProfile requested) {
    ScopeProfileResolver.Resolution local = scopeProfileResolver.resolve(topic, requested);
    if (!scopeProfileResolver.requiresModel(local.profile())) {
      return local;
    }
    try {
      Map<String, Object> result = parseObject(callModel(
          user,
          provider,
          model,
          customApiBaseUrl,
          promptFactory.scopeResolutionPrompt(topic, requested)));
      AiDtos.ScopeProfile profile = objectMapper.convertValue(result.get("scopeProfile"), AiDtos.ScopeProfile.class);
      AiDtos.Clarification clarification = result.get("clarification") == null
          ? null
          : objectMapper.convertValue(result.get("clarification"), AiDtos.Clarification.class);
      return scopeProfileResolver.validateModelResolution(topic, profile, clarification);
    } catch (BadRequestException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new BadRequestException("AI 学习范围识别失败，请补充明确的领域、软件和版本后重试");
    }
  }

  public AiDtos.AiJobResponse cancelJob(User user, String id) {
    AiJob job = jobRepository.findByIdAndUser(id, user)
        .orElseThrow(() -> new NotFoundException("AI job not found"));
    AiJobStatus status = job.getStatus();
    if (status != AiJobStatus.PENDING && status != AiJobStatus.RUNNING && status != AiJobStatus.NEEDS_INPUT) {
      throw new BadRequestException("AI job is not cancellable in status " + status);
    }
    job.markCancelled(CANCELLED_MESSAGE);
    jobRepository.save(job);
    return response(job);
  }

  /**
   * One-shot chat completion for downstream features (e.g. video summaries).
   *
   * <p>Uses the caller-supplied provider/model plus the user's stored API key and
   * returns the raw model text. Failures always surface as a {@link BadRequestException};
   * no placeholder or fabricated result is ever returned.
   */
  public String completeChat(
      User user,
      String provider,
      String model,
      String customApiBaseUrl,
      String customApiModel,
      String prompt) {
    String normalizedProvider = normalizeProvider(provider);
    String resolvedModel = modelOrDefault(normalizedProvider, model, customApiModel);
    try {
      return callModel(user, normalizedProvider, resolvedModel, customApiBaseUrl, prompt);
    } catch (Exception exception) {
      if (exception instanceof BadRequestException badRequest) {
        throw badRequest;
      }
      log.warn("one-shot chat completion failed ({})", exception.getClass().getSimpleName());
      throw new BadRequestException("AI 模型调用失败，请稍后重试");
    }
  }

  private void dispatchJob(Long userId, String jobId, String jobType) {
    String requestId = OperationAudit.currentRequestId();
    jobDispatcher.dispatch(jobId, () -> {
      long started = System.nanoTime();
      String status = "FAILED";
      Map<String, Object> data = new LinkedHashMap<>();
      data.put("jobId", jobId);
      data.put("jobType", jobType);
      try {
        AiJob outcome = processJob(jobId);
        if (outcome != null) {
          if (outcome.getPhase() != null) data.put("phase", outcome.getPhase().name());
          // Cancellation is persisted as FAILED, but the audit distinguishes the user's action.
          status = outcome.getStatus() == AiJobStatus.FAILED && CANCELLED_MESSAGE.equals(outcome.getErrorMessage())
              ? "CANCELLED" : outcome.getStatus().name();
        }
      } finally {
        OperationAudit.background(requestId, userId, "AI_JOB", status, data,
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
      }
    });
  }

  private AiJob processJob(String jobId) {
    AiJob job = jobRepository.findWithUserById(jobId).orElseThrow(() -> new NotFoundException("AI job not found"));
    if (job.getStatus() != AiJobStatus.PENDING) {
      return job;
    }
    AiJobPhase initialPhase = "learning_path".equals(job.getType())
        ? AiJobPhase.SCOPE_DEFINITION
        : AiJobPhase.QUIZ_GENERATION;
    try {
      job.markRunning(initialPhase, 15, "learning_path".equals(job.getType())
          ? "正在识别学习主题与范围。"
          : "正在生成测验。");
    } catch (IllegalStateException cancelledConcurrently) {
      // 任务在启动瞬间被取消，丢弃本次执行。
      return job;
    }
    jobRepository.save(job);

    try {
      Map<String, Object> input = parseInput(job.getInputJson());
      Object result = switch (job.getType()) {
        case "learning_path" -> processLearningPath(job, input);
        case "quiz" -> createQuizResult(
            job.getUser(),
            job.getProvider(),
            job.getModel(),
            stringInput(input, "customApiBaseUrl"),
            job.getPrompt(),
            stringInput(input, "nodeTitle"),
            stringInput(input, "nodeDescription"),
            scopeProfileFromInput(input));
        default -> throw new BadRequestException("Unsupported AI job type: " + job.getType());
      };
      AiJob latest = jobRepository.findWithUserById(jobId).orElse(null);
      if (latest == null || latest.getStatus() != AiJobStatus.RUNNING) {
        // 任务在模型调用期间被取消或已终态，丢弃迟到结果，避免覆盖取消状态。
        log.info("AI job {} is no longer running; discarding late result", jobId);
        return latest;
      }
      latest.markSucceeded(objectMapper.writeValueAsString(result));
      jobRepository.save(latest);
      if ("quiz".equals(latest.getType())) {
        registerQuizBatch(latest, jobId);
      }
      return latest;
    } catch (Exception exception) {
      log.warn("AI job {} failed during {} ({})", jobId, job.getType(), exception.getClass().getSimpleName());
      AiJob latest = jobRepository.findWithUserById(jobId).orElse(job);
      if (latest.getStatus() == AiJobStatus.PENDING || latest.getStatus() == AiJobStatus.RUNNING) {
        latest.markFailed(safeJobErrorMessage(exception));
        jobRepository.save(latest);
      }
      return latest;
    }
  }

  private void registerQuizBatch(AiJob latest, String jobId) {
    Map<String, Object> resultInput = parseInput(latest.getInputJson());
    try {
      List<Map<String, Object>> quiz = parseArray(latest.getResultJson());
      quizQuestionRegistry.register(
          latest.getUser(),
          stringInput(resultInput, "nodeTitle"),
          integerInput(resultInput, "batchRound"),
          quiz);
    } catch (Exception registerError) {
      log.warn("quiz question registration failed for job {} ({})", jobId, registerError.getClass().getSimpleName());
    }
  }

  private Object processLearningPath(AiJob job, Map<String, Object> input) throws Exception {
    String topic = stringInput(input, "topic");
    Map<String, Object> goal = goalFromInput(input);
    String mbtiType = stringInput(input, "mbtiType");
    AiDtos.ScopeProfile scopeProfile = scopeProfileFromInput(input);
    if (scopeProfileResolver.requiresModel(scopeProfile)) {
      ScopeProfileResolver.Resolution resolution = resolveScopeWithModel(
          job.getUser(),
          job.getProvider(),
          job.getModel(),
          stringInput(input, "customApiBaseUrl"),
          goal == null ? topic : topic + "（已选路线 " + goal.get("route") + "）",
          null);
      scopeProfile = resolution.profile();
      input.put("scopeProfile", scopeProfile);
      String resolvedPrompt = pathPrompt(topic, mbtiType, scopeProfile, goal);
      job.applyScopeResolution(resolvedPrompt, toJson(input), toJson(scopeProfile));
      if (resolution.needsInput()) {
        job.markNeedsInputFromRunning(
            toJson(resolution.clarification()),
            "需要确认一个会改变学习路径的关键范围。");
        jobRepository.save(job);
        return Map.of();
      }
      jobRepository.save(job);
    }
    job.updateProgress(AiJobPhase.PATH_SKELETON, 25, "范围已锁定，正在生成可展示的路径骨架。", null);
    jobRepository.save(job);
    AiContext context = new AiContext(
        job.getUser(),
        job.getProvider(),
        job.getModel(),
        stringInput(input, "customApiBaseUrl"),
        stringInput(input, "customApiModel"));
    Map<String, Object> skeleton = createLearningPathSkeleton(
        job.getUser(),
        job.getProvider(),
        job.getModel(),
        stringInput(input, "customApiBaseUrl"),
        job.getPrompt(),
        topic,
        scopeProfile, goal);
    job.updateProgress(
        AiJobPhase.RESOURCE_ENRICHMENT,
        65,
        "路径骨架已生成，正在补全可验证资源。",
        toJson(skeleton));
    jobRepository.save(job);
    Map<String, Boolean> relevanceCache = new ConcurrentHashMap<>();
    AtomicInteger relevanceBudget = new AtomicInteger(0);
    return validateLearningPath(
        skeleton, topic, mbtiType, scopeProfile, context, relevanceCache, relevanceBudget);
  }

  private String safeJobErrorMessage(Exception exception) {
    if (exception instanceof BadRequestException) {
      return exception.getMessage();
    }
    return "AI 生成失败，请稍后重试。";
  }

  private String toJson(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception exception) {
      throw new BadRequestException("Unable to serialize AI job input");
    }
  }

  private Map<String, Object> parseInput(String inputJson) {
    if (inputJson == null || inputJson.isBlank()) {
      return Map.of();
    }
    try {
      return objectMapper.readValue(inputJson, new TypeReference<>() {});
    } catch (Exception exception) {
      return Map.of();
    }
  }

  private <T> T readJson(String json, Class<T> type) {
    if (json == null || json.isBlank()) {
      return null;
    }
    try {
      return objectMapper.readValue(json, type);
    } catch (Exception exception) {
      return null;
    }
  }

  private String stringInput(Map<String, Object> input, String key) {
    Object value = input.get(key);
    return value == null ? "" : String.valueOf(value);
  }

  private int integerInput(Map<String, Object> input, String key) {
    Object value = input.get(key);
    if (value instanceof Number number) {
      return number.intValue();
    }
    if (value != null) {
      try {
        return Integer.parseInt(String.valueOf(value));
      } catch (NumberFormatException ignored) {
        return 0;
      }
    }
    return 0;
  }

  private Map<String, Object> createLearningPathSkeleton(
      User user,
      String provider,
      String model,
      String customApiBaseUrl,
      String prompt,
      String topic,
      AiDtos.ScopeProfile scopeProfile, Map<String, Object> goal) throws Exception {
    Exception lastError = null;
    for (int attempt = 0; attempt < 2; attempt++) {
      try {
        String retryPrompt = attempt == 0 ? prompt : prompt + "\n上一次输出不符合要求。请纠正格式和内容，只返回严格 JSON；路径标题、路径描述和每个节点描述必须包含中文；确保每个节点对应一个真实章节、知识点或明确学习单元；课程或教材范围不能只按大章生成节点，大章下的核心小节、公式、方法、题型或技能点要继续拆成独立节点；不要把多个并列知识点塞进同一个节点描述里；不要为了凑数量添加导入、总结、复盘、综合练习等填充节点；节点不重复、不空泛、不偏题，学习顺序从基础到应用递进；每个节点的 resources 必须为空数组。不要输出分析过程或隐藏推理。";
        if (attempt > 0) {
          retryPrompt += "\n再次核对原主题指定的课程和学段。共有知识点必须按指定课程讲解，不能替换成另一学段的课程。";
        }
        if (goal != null && attempt > 0) {
          retryPrompt = prompt + "\n上次未通过校验。请按照上面的格式重写，仅保留达成目标所需的任务。"
              + "核对前置依赖编号、验收标准、学习层级和学科范围，每项描述至少 12 个字。";
        }
        Map<String, Object> result = parseObject(callModel(user, provider, model, customApiBaseUrl, retryPrompt));
        if (goal == null) {
          return validateLearningPathSkeleton(result, topic, scopeProfile);
        }
        if (result == null) {
          throw new BadRequestException("模型未返回目标路径");
        }
        Map<String, Object> path = new LinkedHashMap<>(GoalPrompts.validatePath(result, goal));
        path.put("goal", goal);
        validateLearningPathQuality(path, topic, scopeProfile);
        return path;
      } catch (Exception exception) {
        if (isConfigurationError(exception)) {
          throw exception;
        }
        lastError = exception;
      }
    }
    String detail = lastError == null || lastError.getMessage() == null ? "" : " 具体原因：" + lastError.getMessage();
    throw new BadRequestException("AI 学习路径骨架生成失败：模型输出校验未通过，请稍后重试。" + detail);
  }

  private Object createQuizResult(
      User user,
      String provider,
      String model,
      String customApiBaseUrl,
      String prompt,
      String nodeTitle,
      String nodeDescription,
      AiDtos.ScopeProfile scopeProfile)
      throws Exception {
    Exception lastError = null;
    for (int attempt = 0; attempt < 3; attempt++) {
      try {
        String retryPrompt = attempt == 0 ? prompt : prompt
            + "\n上一次输出不符合要求。请纠正为严格 JSON 数组，确保 3 道题各有 4 个互不重复的非空选项且只有一个无争议答案。不要强制公式、数值、矩阵、代码、化学式、物理单位、DNA/基因型或外语内容包含中文。每道题必须返回 knowledgePoint、中文 explanation、contentType 和中文 professionalContext，并直接考察知识点「"
            + nodeTitle + "」，不要混入相邻章节或其他主题。题干必须自洽且无歧义，涉及级数中心、积分区域、函数条件等必要前提时必须明确写出，不能依赖未说明的默认约定。题干中所有限定语和谓语必须描述同一个答题对象，正确选项的类型必须符合题目所问类型；不能把整体的分类错误套到整体的组成成分上。输出前把四个选项逐一代入题干检查，确保只有正确选项能形成语法完整、科学正确且不自相矛盾的陈述。";
        if (lastError != null && lastError.getMessage() != null
            && lastError.getMessage().contains("AI 质量审查未通过")) {
          retryPrompt += "\n上次输出未通过独立 AI 质量审查（" + lastError.getMessage()
              + "）。请根据安全原因重写相关题目；重新核对当前领域事实、必要前提、唯一答案、干扰项合理性、解析一致性和锁定范围。不要猜测或复用原题。";
        }
        if (lastError != null && lastError.getMessage() != null && lastError.getMessage().contains("已出题重复")) {
          retryPrompt += "\n上次输出与已出题重复：" + lastError.getMessage()
              + "。请重写这些题目，换成同一知识点的新考察角度或新干扰项组合，不得重复原题。";
        }
        if (lastError != null && lastError.getMessage() != null && lastError.getMessage().contains("锁定范围")) {
          retryPrompt += "\n上次输出与锁定范围不一致：" + lastError.getMessage()
              + "。请围绕锁定的软件/工具/语言重写题目，不得出同领域替代品内容。";
        }
        List<Map<String, Object>> quiz = validateQuiz(
            parseArray(callModel(user, provider, model, customApiBaseUrl, retryPrompt)),
            nodeTitle,
            nodeDescription);
        validateQuizWithModel(
            user,
            provider,
            model,
            customApiBaseUrl,
            nodeTitle,
            nodeDescription,
            scopeProfile,
            quiz);
        List<String> conflicts = quizQuestionRegistry.conflicts(user, quiz);
        if (!conflicts.isEmpty()) {
          String detail = String.join("；", conflicts.stream().limit(3).toList());
          throw new BadRequestException("本批题目与已出题重复：" + detail);
        }
        return quiz;
      } catch (Exception exception) {
        if (isConfigurationError(exception)) {
          throw exception;
        }
        lastError = exception;
      }
    }
    String detail = lastError == null || lastError.getMessage() == null ? "" : " 具体原因：" + lastError.getMessage();
    throw new BadRequestException("AI 测验生成失败：模型输出未通过格式或主题校验，请稍后重试。" + detail);
  }

  private void validateQuizWithModel(
      User user,
      String provider,
      String model,
      String customApiBaseUrl,
      String nodeTitle,
      String nodeDescription,
      AiDtos.ScopeProfile scopeProfile,
      List<Map<String, Object>> quiz) throws Exception {
    String reviewPrompt = promptFactory.quizReviewPrompt(
        nodeTitle,
        nodeDescription,
        scopeProfile,
        objectMapper.writeValueAsString(quiz));
    Map<String, Object> review = parseObject(
        callModel(user, provider, model, customApiBaseUrl, reviewPrompt));
    List<String> reviewViolations = FactAssertionValidator.violations(review, quiz.size());
    if (!reviewViolations.isEmpty()) {
      throw new BadRequestException(
          "AI 质量审查未通过：" + String.join("；", reviewViolations.stream().limit(6).toList()));
    }
  }

  private String callModel(User user, String provider, String model, String customApiBaseUrl, String prompt) throws Exception {
    return callModel(user, provider, model, customApiBaseUrl, prompt, null);
  }

  private String callModel(User user, String provider, String model, String customApiBaseUrl,
                           String prompt, StudyImage image) throws Exception {
    String apiKey = authService.resolveUserApiKey(user, provider, customApiBaseUrl);
    if (apiKey.isBlank()) {
      throw new BadRequestException("未配置可用的 AI API Key，请先在设置页保存后再试。");
    }

    Object content = image == null ? prompt : image.userContent(provider, prompt);
    if ("gemini".equals(provider)) {
      URI uri = URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
      Object parts = image == null ? List.of(Map.of("text", prompt)) : content;
      Map<String, Object> body = Map.of("contents", List.of(Map.of("parts", parts)));
      HttpRequest request = jsonRequest(uri, "", Map.of("x-goog-api-key", apiKey), body);
      return extractGemini(send(request));
    }

    if ("anthropic".equals(provider)) {
      URI uri = URI.create("https://api.anthropic.com/v1/messages");
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("model", model);
      boolean currentClaude = "claude-fable-5-2".equals(model) || model.endsWith("-5-5");
      body.put("max_tokens", currentClaude ? 8192 : 4096);
      if (currentClaude) {
        body.put("output_config", Map.of("effort", "medium"));
      }
      body.put("system", "你是中文学习路径助手。必须只返回严格 JSON，不得编造链接或使用通用兜底内容。");
      body.put("messages", List.of(Map.of("role", "user", "content", content)));
      HttpRequest request = jsonRequest(uri, "", Map.of(
          "x-api-key", apiKey,
          "anthropic-version", "2023-06-01"), body);
      return extractAnthropic(send(request));
    }

    String url = switch (provider) {
      case "deepseek" -> "https://api.deepseek.com/v1/chat/completions";
      case "zhipu" -> "https://open.bigmodel.cn/api/paas/v4/chat/completions";
      case "moonshot" -> "https://api.moonshot.cn/v1/chat/completions";
      case "doubao" -> "https://ark.cn-beijing.volces.com/api/v3/chat/completions";
      default -> "https://api.openai.com/v1/chat/completions";
    };
    if ("custom".equals(provider)) {
      if (customApiBaseUrl == null || customApiBaseUrl.isBlank()) {
        throw new BadRequestException("自定义兼容接口必须填写 Base URL");
      }
      url = validateCustomApiBaseUrl(customApiBaseUrl);
      if (!url.endsWith("/chat/completions")) {
        url += "/chat/completions";
      }
    }

    Map<String, Object> body = chatCompletionsBody(provider, model, content);
    return extractOpenAi(send(jsonRequest(URI.create(url), apiKey, body)));
  }

  private Map<String, Object> chatCompletionsBody(String provider, String model, Object prompt) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("model", model);
    body.put("messages", List.of(
        Map.of("role", "system", "content", "你是中文学习路径助手。必须只返回严格 JSON，不得编造链接或使用通用兜底内容。"),
        Map.of("role", "user", "content", prompt)));
    if ("openai".equals(provider) && model.startsWith("gpt-6")) {
      body.put("reasoning_effort", "low");
    } else if (!"openai".equals(provider) && !"moonshot".equals(provider)) {
      body.put("temperature", 0.7);
    }
    return body;
  }

  private HttpRequest jsonRequest(URI uri, String apiKey, Object body) throws Exception {
    return jsonRequest(uri, apiKey, Map.of(), body);
  }

  private HttpRequest jsonRequest(URI uri, String apiKey, Map<String, String> headers, Object body) throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
        .timeout(AI_REQUEST_TIMEOUT)
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
    headers.forEach(builder::header);
    if (apiKey != null && !apiKey.isBlank()) {
      builder.header("Authorization", "Bearer " + apiKey);
    }
    return builder.build();
  }

  private JsonNode send(HttpRequest request) throws Exception {
    Duration timeout = request.timeout().orElse(AI_REQUEST_TIMEOUT);
    CompletableFuture<HttpResponse<String>> future =
        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    HttpResponse<String> response;
    try {
      response = future.get(Math.max(1, timeout.toMillis()), TimeUnit.MILLISECONDS);
    } catch (TimeoutException exception) {
      future.cancel(true);
      throw new BadRequestException("AI 服务请求超时（" + timeout.toSeconds() + " 秒）");
    } catch (ExecutionException exception) {
      Throwable cause = exception.getCause();
      if (cause instanceof Exception checked) {
        throw checked;
      }
      throw new RuntimeException(cause);
    } catch (InterruptedException exception) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw exception;
    }
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new BadRequestException("AI provider error: HTTP " + response.statusCode());
    }
    return objectMapper.readTree(response.body());
  }

  private String extractOpenAi(JsonNode node) {
    return node.path("choices").path(0).path("message").path("content").asText("");
  }

  private String extractGemini(JsonNode node) {
    StringBuilder text = new StringBuilder();
    for (JsonNode part : node.path("candidates").path(0).path("content").path("parts")) {
      if (!part.path("thought").asBoolean(false)) {
        text.append(part.path("text").asText(""));
      }
    }
    return text.toString();
  }

  private String extractAnthropic(JsonNode node) {
    StringBuilder text = new StringBuilder();
    for (JsonNode block : node.path("content")) {
      if ("text".equals(block.path("type").asText())) {
        text.append(block.path("text").asText(""));
      }
    }
    return text.toString();
  }

  private Map<String, Object> parseObject(String text) throws Exception {
    if (text == null || text.isBlank()) {
      return null;
    }
    int start = text.indexOf('{');
    int end = text.lastIndexOf('}');
    if (start < 0 || end <= start) {
      return null;
    }
    return objectMapper.readValue(text.substring(start, end + 1), new TypeReference<>() {});
  }

  private Map<String, Object> validateLearningPathSkeleton(
      Map<String, Object> path, String topic, AiDtos.ScopeProfile scopeProfile) {
    if (path == null || !containsChinese(path.get("title")) || !containsChinese(path.get("description"))) {
      throw new BadRequestException("学习路径骨架必须包含中文标题和描述");
    }
    Object rawNodes = path.get("nodes");
    if (!(rawNodes instanceof List<?> nodes) || nodes.isEmpty()) {
      throw new BadRequestException("学习路径骨架至少需要包含 1 个知识点节点");
    }
    List<Map<String, Object>> normalizedNodes = new ArrayList<>();
    int order = 1;
    for (Object rawNode : nodes) {
      if (!(rawNode instanceof Map<?, ?> node)) {
        throw new BadRequestException("学习路径骨架节点格式无效");
      }
      String title = stringValue(node.get("title"));
      String description = stringValue(node.get("description"));
      if (title.isBlank() || !containsChinese(description)) {
        throw new BadRequestException("学习路径骨架节点标题不能为空，且节点描述必须使用中文");
      }
      Map<String, Object> normalizedNode = new LinkedHashMap<>();
      normalizedNode.put("id", stringValue(node.get("id")).isBlank() ? "node-" + order : stringValue(node.get("id")));
      normalizedNode.put("order", order);
      normalizedNode.put("title", title);
      normalizedNode.put("description", description);
      normalizedNode.put("resources", List.of());
      normalizedNode.put("resourceWarning", "资源正在补全，可先查看路径骨架。");
      normalizedNodes.add(normalizedNode);
      order += 1;
    }
    Map<String, Object> normalizedPath = new LinkedHashMap<>();
    normalizedPath.put("title", stringValue(path.get("title")));
    normalizedPath.put("description", stringValue(path.get("description")));
    normalizedPath.put("nodes", normalizedNodes);
    validateLearningPathQuality(normalizedPath, topic, scopeProfile);
    return normalizedPath;
  }

  private Map<String, Object> validateLearningPath(Map<String, Object> path) {
    return validateLearningPath(path, path == null ? "" : stringValue(path.get("title")), null);
  }

  private Map<String, Object> validateLearningPath(Map<String, Object> path, String topic) {
    return validateLearningPath(path, topic, null);
  }

  private Map<String, Object> validateLearningPath(Map<String, Object> path, String topic, String mbtiType) {
    return validateLearningPath(path, topic, mbtiType, null);
  }

  private Map<String, Object> validateLearningPath(
      Map<String, Object> path,
      String topic,
      String mbtiType,
      AiDtos.ScopeProfile scopeProfile) {
    return validateLearningPath(path, topic, mbtiType, scopeProfile, null, null, null);
  }

  private Map<String, Object> validateLearningPath(
      Map<String, Object> path,
      String topic,
      String mbtiType,
      AiDtos.ScopeProfile scopeProfile,
      AiContext context,
      Map<String, Boolean> relevanceCache,
      AtomicInteger relevanceBudget) {
    if (path == null || !containsChinese(path.get("title")) || !containsChinese(path.get("description"))) {
      throw new BadRequestException("学习路径必须包含中文标题和描述");
    }
    Object rawNodes = path.get("nodes");
    if (!(rawNodes instanceof List<?> nodes) || nodes.isEmpty()) {
      throw new BadRequestException("学习路径至少需要包含 1 个知识点节点");
    }
    List<Map<String, Object>> validatedNodes = new java.util.ArrayList<>();
    Set<String> seenUrls = new HashSet<>();
    for (Object rawNode : nodes) {
      if (!(rawNode instanceof Map<?, ?> node)) {
        throw new BadRequestException("学习路径节点格式无效");
      }
      String title = stringValue(node.get("title"));
      String description = stringValue(node.get("description"));
      if (title.isBlank() || !containsChinese(description)) {
        throw new BadRequestException("学习路径节点标题不能为空，且节点描述必须使用中文");
      }
      Object rawResources = node.get("resources");
      if (!(rawResources instanceof List<?> resources)) {
        throw new BadRequestException("学习路径节点缺少资源");
      }
      List<Map<String, Object>> validatedResources = new java.util.ArrayList<>();
      int filteredByScope = 0;
      int filteredByDuplicateUrl = 0;
      Map<String, Object> recommendation =
          recommendNodeResource(
              topic, title, description, mbtiType, scopeProfile, context,
              relevanceCache, relevanceBudget, seenUrls);
      if (recommendation != null) {
        seenUrls.add(ResourceUrlNormalizer.normalize(stringValue(recommendation.get("url"))));
        validatedResources.add(recommendation);
      } else {
        for (Object rawResource : resources) {
          if (!(rawResource instanceof Map<?, ?> resource)) {
            continue;
          }
          String type = stringValue(resource.get("type"));
          String resourceTitle = stringValue(resource.get("title"));
          String resourceDescription = stringValue(resource.get("description"));
          String url = stringValue(resource.get("url"));
          if (!Set.of("video", "course", "article").contains(type)
              || !containsChinese(resourceTitle) || !containsChinese(resourceDescription)) {
            continue;
          }
          if (!isResourceRelevantCandidate(
              topic, title, description, scopeProfile, resourceTitle, resourceDescription,
              url, "ai-generated", context, relevanceCache, relevanceBudget)) {
            filteredByScope += 1;
            continue;
          }
          if ("video".equals(type)) {
            // Only server-verified search results enter the shared library.
            continue;
          }
          if (!resourceMatchService.isStrongResourceMatch(topic, title, resourceTitle, resourceDescription)) {
            continue;
          }
          try {
            ResourceVerificationService.Verification verification =
                resourceVerificationService.verifyAiResource(topic + " " + title, type, resourceTitle, resourceDescription, url);
            String finalUrl = verification.uri().toString();
            if (!seenUrls.add(ResourceUrlNormalizer.normalize(finalUrl))) {
              filteredByDuplicateUrl += 1;
              continue;
            }
            Map<String, Object> normalized = new LinkedHashMap<>();
            normalized.put("type", type);
            normalized.put("title", resourceTitle);
            normalized.put("description", resourceDescription);
            normalized.put("url", finalUrl);
            validatedResources.add(normalized);
          } catch (BadRequestException ignored) {
            // Drop invalid links without making an otherwise useful learning path unavailable.
          }
        }
      }
      Map<String, Object> normalizedNode = new LinkedHashMap<>();
      node.forEach((key, value) -> normalizedNode.put(String.valueOf(key), value));
      if (validatedResources.isEmpty()) {
        normalizedNode.put("resourceWarning", "暂未匹配到合适的资料。可以先看讲解与例题，或在资源库中换个关键词搜索。");
      } else {
        normalizedNode.remove("resourceWarning");
      }
      if (filteredByScope > 0 || filteredByDuplicateUrl > 0) {
        StringBuilder warning = new StringBuilder();
        if (filteredByScope > 0) {
          warning.append("已过滤 ").append(filteredByScope).append(" 个与锁定范围不一致的资源。");
        }
        if (filteredByDuplicateUrl > 0) {
          warning.append("已去重 ").append(filteredByDuplicateUrl).append(" 个跨节点重复 URL 的资源。");
        }
        Object existing = normalizedNode.get("resourceWarning");
        normalizedNode.put(
            "resourceWarning",
            existing == null ? warning.toString() : existing + " " + warning);
      }
      normalizedNode.put("resources", validatedResources);
      validatedNodes.add(normalizedNode);
    }
    Map<String, Object> normalizedPath = new LinkedHashMap<>(path);
    normalizedPath.put("nodes", validatedNodes);
    validateLearningPathQuality(normalizedPath, topic, scopeProfile);
    return normalizedPath;
  }

  private void validateLearningPathQuality(Map<String, Object> path, String topic) {
    validateLearningPathQuality(path, topic, null);
  }

  private void validateLearningPathQuality(Map<String, Object> path, String topic, AiDtos.ScopeProfile scopeProfile) {
    Object rawNodes = path.get("nodes");
    if (!(rawNodes instanceof List<?> nodes)) {
      return;
    }

    MathCourseScope course = resolvedMathCourse(topic, scopeProfile);
    if (course != null && course.conflictsWith(stringValue(path.get("title")), stringValue(path.get("description")))) {
      throw new BadRequestException("学习路径学段与请求中的课程不符，应为" + course.label());
    }
    Set<String> seenTitles = new HashSet<>();
    for (Object rawNode : nodes) {
      if (!(rawNode instanceof Map<?, ?> node)) {
        continue;
      }
      String title = stringValue(node.get("title"));
      String description = stringValue(node.get("description"));
      if (course != null && course.conflictsWith(title, description)) {
        throw new BadRequestException("知识点学段与请求中的课程不符，应为" + course.label());
      }
      String normalizedTitle = normalizeTitle(title);
      if (!normalizedTitle.isBlank() && !seenTitles.add(normalizedTitle)) {
        throw new BadRequestException("学习路径节点存在重复或近似重复标题：" + title);
      }
      if (description.length() < 12) {
        throw new BadRequestException("学习路径节点描述过短，无法判断学习目标：" + title);
      }
    }
  }

  private String normalizeTitle(String title) {
    return stringValue(title)
        .replaceAll("[#第阶段步骤节点\\s:：、，。,.!！?？()（）\\[\\]【】《》<>-]", "")
        .toLowerCase(Locale.ROOT);
  }

  private MathCourseScope resolvedMathCourse(String topic, AiDtos.ScopeProfile scopeProfile) {
    String resolved = scopeProfile == null ? null
        : stringValue(scopeProfile.domain()) + " " + stringValue(scopeProfile.scope());
    return MathCourseScope.explicitIn(topic, resolved);
  }

  private Map<String, Object> recommendNodeResource(
      String topic,
      String nodeTitle,
      String nodeDescription,
      String mbtiType,
      AiDtos.ScopeProfile scopeProfile,
      AiContext context,
      Map<String, Boolean> relevanceCache,
      AtomicInteger relevanceBudget,
      Set<String> seenUrls) {
    MathCourseScope course = resolvedMathCourse(topic, scopeProfile);
    String nodeQuery = stringValue(nodeTitle).replaceAll("\\s+", " ").trim();
    if (nodeQuery.isBlank()) {
      return null;
    }
    if (course != null && MathCourseScope.explicitIn(nodeQuery) == null) {
      nodeQuery = course.label() + " " + nodeQuery;
    }
    // Keep long free-form goals out of third-party searches. The full goal stays in the relevance check.
    String subject = stringValue(topic).trim();
    String scopedQuery = subject.isBlank() || subject.length() > 32 || nodeQuery.contains(subject)
        ? nodeQuery : subject + " " + nodeQuery;
    int limit = Math.max(1, properties.getResources().getResourceRelevanceMaxCandidatesPerNode());
    Set<String> checked = new HashSet<>();
    // Keep the node-only retry for prerequisites whose names differ from the parent topic.
    // Do not repeat searches solely for MBTI, which only affects ranking.
    record SearchAttempt(String query, boolean documents) {}
    List<SearchAttempt> attempts = new ArrayList<>();
    attempts.add(new SearchAttempt(scopedQuery, true));
    attempts.add(new SearchAttempt(scopedQuery, false));
    if (!scopedQuery.equalsIgnoreCase(nodeQuery)) {
      attempts.add(new SearchAttempt(nodeQuery, false));
    }
    for (SearchAttempt attempt : attempts) {
      if (checked.size() >= limit || Thread.currentThread().isInterrupted()) {
        break;
      }
      if (context != null && properties.getResources().isResourceRelevanceAiEnabled()
          && relevanceBudget != null
          && relevanceBudget.get() >= properties.getResources().getResourceRelevanceBudgetPerJob()) {
        break;
      }
      List<ResourceDtos.ResourceResponse> candidates;
      try {
        candidates = attempt.documents()
            ? resourceService.searchTextForRecommendation(attempt.query(), mbtiType, Math.min(2, limit))
            : resourceService.searchVerifiedVideosForRecommendation(attempt.query(), mbtiType, 5);
      } catch (RuntimeException unavailable) {
        log.warn("Node resource search unavailable for {}", attempt.documents() ? "documents" : "videos");
        continue;
      }
      for (ResourceDtos.ResourceResponse candidate : candidates) {
        if (checked.size() >= limit) {
          break;
        }
        String url = ResourceUrlNormalizer.normalize(candidate.url());
        if (url.isBlank() || seenUrls.contains(url) || !checked.add(url)) {
          continue;
        }
        if (!isResourceRelevant(topic, nodeTitle, nodeDescription, scopeProfile, candidate, context,
            relevanceCache, relevanceBudget)) {
          continue;
        }
        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("id", candidate.id());
        if (context != null && candidate.id() == null && "video".equalsIgnoreCase(candidate.type())) {
          normalized.put("ticket", resourceTickets.issue(context.user(), candidate));
        }
        normalized.put("type", candidate.type());
        normalized.put("title", candidate.title());
        normalized.put("description", candidate.description());
        normalized.put("url", candidate.url());
        normalized.put("platform", candidate.platform());
        normalized.put("source", candidate.source());
        normalized.put("verified", candidate.verified());
        normalized.put("durationSeconds", candidate.durationSeconds());
        return normalized;
      }
    }
    return null;
  }

  private boolean isResourceRelevant(
      String topic,
      String nodeTitle,
      String nodeDescription,
      AiDtos.ScopeProfile scopeProfile,
      ResourceDtos.ResourceResponse video,
      AiContext context,
      Map<String, Boolean> relevanceCache,
      AtomicInteger relevanceBudget) {
    return isResourceRelevantCandidate(
        topic, nodeTitle, nodeDescription, scopeProfile, video.title(), video.description(),
        video.url(), video.platform(), context, relevanceCache, relevanceBudget);
  }

  private boolean isResourceRelevantCandidate(
      String topic,
      String nodeTitle,
      String nodeDescription,
      AiDtos.ScopeProfile scopeProfile,
      String resourceTitle,
      String resourceDescription,
      String resourceUrl,
      String platform,
      AiContext context,
      Map<String, Boolean> relevanceCache,
      AtomicInteger relevanceBudget) {
    MathCourseScope course = resolvedMathCourse(topic, scopeProfile);
    if (course != null && course.conflictsWith(resourceTitle, resourceDescription)) {
      return false;
    }
    if (context == null || !properties.getResources().isResourceRelevanceAiEnabled()) {
      return resourceMatchService.isStrongResourceMatch(topic, nodeTitle, resourceTitle, resourceDescription);
    }
    Map<String, Boolean> cache = relevanceCache == null ? new ConcurrentHashMap<>() : relevanceCache;
    AtomicInteger budget = relevanceBudget == null ? new AtomicInteger(0) : relevanceBudget;
    return resourceRelevanceService.isRelevant(
        topic,
        nodeTitle,
        nodeDescription,
        resourceScopeContext(scopeProfile),
        resourceTitle,
        resourceDescription,
        resourceUrl,
        platform,
        prompt -> callModel(
            context.user(),
            context.provider(),
            context.model(),
            context.customApiBaseUrl(),
            prompt),
        cache,
        budget,
        properties.getResources().getResourceRelevanceBudgetPerJob());
  }

  private ResourceRelevanceService.ScopeContext resourceScopeContext(AiDtos.ScopeProfile scopeProfile) {
    if (scopeProfile == null) {
      return ResourceRelevanceService.ScopeContext.empty();
    }
    return new ResourceRelevanceService.ScopeContext(
        scopeProfile.domain(), scopeProfile.software(), scopeProfile.version(), scopeProfile.scope());
  }

  private List<Map<String, Object>> validateQuiz(List<Map<String, Object>> quiz) {
    return validateQuiz(quiz, "", "");
  }

  private List<Map<String, Object>> validateQuiz(List<Map<String, Object>> quiz, String nodeTitle) {
    return validateQuiz(quiz, nodeTitle, "");
  }

  private List<Map<String, Object>> validateQuiz(
      List<Map<String, Object>> quiz,
      String nodeTitle,
      String nodeDescription) {
    if (quiz == null || quiz.size() != 3) {
      throw new BadRequestException("测验必须包含 3 道题");
    }
    for (Map<String, Object> question : quiz) {
      String questionText = stringValue(question.get("question"));
      if (!(question.get("question") instanceof String) || !hasMeaningfulQuizContent(questionText)) {
        throw new BadRequestException("测验题干必须包含有意义的文字、数字、公式或专业表达");
      }
      Object options = question.get("options");
      if (!(options instanceof List<?> list) || list.size() != 4
          || list.stream().anyMatch(option -> !(option instanceof String text) || text.isBlank())) {
        throw new BadRequestException("每道测验题必须包含 4 个非空选项");
      }
      Set<String> normalizedOptions = new HashSet<>();
      for (Object option : list) {
        normalizedOptions.add(normalizeQuizOption(stringValue(option)));
      }
      if (normalizedOptions.size() != 4) {
        throw new BadRequestException("每道测验题的 4 个选项必须互不重复");
      }
      for (Object option : list) {
        String optionText = stringValue(option);
        if (!hasMeaningfulQuizContent(optionText)) {
          throw new BadRequestException("测验选项必须包含有意义的文字、数字或专业表达");
        }
        if (isDodgeOption(normalizeQuizOption(optionText))) {
          throw new BadRequestException("测验选项不得使用“以上都对/以上都不对/无法确定/不知道”等逃避型选项，请重写题目而不是强行指定答案");
        }
      }
      for (int i = 0; i < list.size(); i++) {
        for (int j = i + 1; j < list.size(); j++) {
          if (isNearDuplicateOption(normalizeQuizOption(stringValue(list.get(i))), normalizeQuizOption(stringValue(list.get(j))))) {
            throw new BadRequestException("测验选项过于相似，无法保证只有一个无争议答案，请重写题目");
          }
        }
      }
      Object answer = question.get("answer");
      if (!(answer instanceof Integer index) || index < 0 || index > 3) {
        throw new BadRequestException("测验答案索引必须在 0 到 3 之间");
      }
    }
    return quiz;
  }

  private AiDtos.ScopeProfile scopeProfileFromInput(Map<String, Object> input) {
    Object raw = input == null ? null : input.get("scopeProfile");
    if (raw instanceof Map<?, ?> map) {
      try {
        return objectMapper.convertValue(map, AiDtos.ScopeProfile.class);
      } catch (Exception exception) {
        log.warn("scopeProfile 解析失败，范围锁定将失效 ({})", exception.getClass().getSimpleName());
        return null;
      }
    }
    return null;
  }

  private boolean hasMeaningfulQuizContent(String value) {
    if (value == null || value.isBlank()) {
      return false;
    }
    return Pattern.compile("[\\p{L}\\p{N}]").matcher(value).find()
        || Pattern.compile("[=<>≤≥≈≠+*/^√∫∑∏∞∂∇→←↔∈∉⊂⊆∪∩%#@{}\\[\\]()]").matcher(value).find();
  }

  private String normalizeQuizOption(String value) {
    return stringValue(value).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
  }

  /** 逃避型选项：无法构成有争议价值的唯一答案，必须重写题目而不是强行指定。 */
  private boolean isDodgeOption(String normalized) {
    if (normalized.startsWith("以上")) {
      return true;
    }
    return Set.of(
        "无法确定", "无法判断", "不确定", "不知道", "都正确", "都错误",
        "全部正确", "全部错误", "都有可能", "说不清").contains(normalized);
  }

  /**
   * 近似重复选项检测：仅对中文选项启用，避免误伤公式、代码、DNA/基因型等专业表达。
   * 中文选项互相包含或几乎一致时，无法保证只有一个无争议答案。
   */
  private boolean isNearDuplicateOption(String a, String b) {
    if (a.isEmpty() || b.isEmpty() || a.equals(b)) {
      return !a.isEmpty() && !b.isEmpty();
    }
    boolean bothChinese = a.matches(".*[\\u4e00-\\u9fff].*") && b.matches(".*[\\u4e00-\\u9fff].*");
    if (!bothChinese) {
      return false;
    }
    String shorter = a.length() <= b.length() ? a : b;
    String longer = shorter == a ? b : a;
    if (shorter.length() >= 4 && longer.contains(shorter)) {
      return true;
    }
    return a.length() >= 6 && b.length() >= 6 && levenshteinRatio(a, b) >= 0.95;
  }

  private double levenshteinRatio(String a, String b) {
    int[] previous = new int[b.length() + 1];
    int[] current = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) {
      previous[j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      current[0] = i;
      for (int j = 1; j <= b.length(); j++) {
        int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
        current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), substitution);
      }
      int[] swap = previous;
      previous = current;
      current = swap;
    }
    int maxLength = Math.max(a.length(), b.length());
    return maxLength == 0 ? 1.0 : 1.0 - ((double) previous[b.length()] / maxLength);
  }

  private String stringValue(Object value) {
    return value == null ? "" : String.valueOf(value).trim();
  }

  private boolean containsChinese(Object value) {
    return value != null && String.valueOf(value).matches(".*[\\u4e00-\\u9fff].*");
  }

  private boolean isConfigurationError(Exception exception) {
    if (!(exception instanceof BadRequestException) || exception.getMessage() == null) {
      return false;
    }
    return exception.getMessage().contains("API Key")
        || exception.getMessage().contains("供应商")
        || exception.getMessage().contains("自定义兼容接口");
  }

  private List<Map<String, Object>> parseArray(String text) throws Exception {
    if (text == null || text.isBlank()) {
      return null;
    }
    int start = text.indexOf('[');
    int end = text.lastIndexOf(']');
    if (start < 0 || end <= start) {
      return null;
    }
    return objectMapper.readValue(text.substring(start, end + 1), new TypeReference<>() {});
  }

  private AiDtos.AiJobResponse response(AiJob job) {
    // markSucceeded 同时保存完整结果和 partialResult。测验只公开题干及选项。
    if ("quiz".equals(job.getType())) {
      JsonNode quiz = readJson(job.getResultJson(), JsonNode.class);
      List<Map<String, Object>> questions = new ArrayList<>();
      if (quiz != null && quiz.isArray()) {
        for (JsonNode question : quiz) {
          List<String> options = new ArrayList<>();
          question.path("options").forEach(option -> options.add(option.asText("")));
          questions.add(Map.of("question", question.path("question").asText(""), "options", options));
        }
      }
      return AiDtos.AiJobResponse.from(job, quiz == null ? null : questions, null, null, null);
    }
    Object result = null;
    if (job.getResultJson() != null && !job.getResultJson().isBlank()) {
      try {
        result = objectMapper.readValue(job.getResultJson(), Object.class);
      } catch (Exception ignored) {
        result = job.getResultJson();
      }
    }
    Object partialResult = readJson(job.getPartialResultJson(), Object.class);
    Object clarification = readJson(job.getClarificationJson(), Object.class);
    AiDtos.ScopeProfile scopeProfile = readJson(job.getScopeProfileJson(), AiDtos.ScopeProfile.class);
    return AiDtos.AiJobResponse.from(job, result, partialResult, clarification, scopeProfile);
  }

  private String normalizeProvider(String provider) {
    String value = provider == null || provider.isBlank() ? properties.getAi().getDefaultProvider() : provider;
    value = value.toLowerCase(Locale.ROOT);
    if (value.startsWith("openai")) return "openai";
    if (value.startsWith("deepseek")) return "deepseek";
    if (value.startsWith("glm") || value.startsWith("zhipu")) return "zhipu";
    if (value.startsWith("kimi") || value.startsWith("moonshot")) return "moonshot";
    if (value.startsWith("doubao") || value.startsWith("volcengine")) return "doubao";
    if (value.startsWith("gemini")) return "gemini";
    if (value.startsWith("claude") || value.startsWith("anthropic")) return "anthropic";
    if (value.startsWith("custom")) return "custom";
    throw new BadRequestException("不支持的 AI 供应商：" + value);
  }

  private String modelOrDefault(String provider, String selectedModel, String customModel) {
    if ("custom".equals(provider)) {
      if (customModel == null || customModel.isBlank()) {
        throw new BadRequestException("自定义兼容接口必须填写模型名称");
      }
      return customModel;
    }
    if (selectedModel != null && !selectedModel.isBlank()) {
      String mapped = mapFrontendModelId(provider, selectedModel);
      if (mapped != null) {
        return mapped;
      }
      throw new BadRequestException("不支持的 AI 模型：" + selectedModel);
    }
    return switch (provider) {
      case "deepseek" -> "deepseek-flash";
      case "zhipu" -> "glm-5.4";
      case "moonshot" -> "kimi-k3.1-pro";
      case "doubao" -> "doubao-seed-2-1-pro-260915";
      case "gemini" -> "gemini-4-hydrogen";
      case "anthropic" -> "claude-sonnet-5-5";
      case "openai" -> "gpt-6-luna";
      default -> throw new BadRequestException("不支持的 AI 供应商：" + provider);
    };
  }

  private String mapFrontendModelId(String provider, String selectedModel) {
    return switch (selectedModel) {
      case "openai-gpt-62-astra" -> "openai".equals(provider) ? "gpt-6.2-astra" : null;
      case "openai-gpt-62-sol" -> "openai".equals(provider) ? "gpt-6.2-sol" : null;
      case "openai-gpt-61-terra" -> "openai".equals(provider) ? "gpt-6.1-terra" : null;
      case "openai-gpt-6-luna" -> "openai".equals(provider) ? "gpt-6-luna" : null;
      case "openai-gpt-56-sol" -> "openai".equals(provider) ? "gpt-5.6-sol" : null;
      case "openai-gpt-56-terra" -> "openai".equals(provider) ? "gpt-5.6-terra" : null;
      case "openai-gpt-56-luna" -> "openai".equals(provider) ? "gpt-5.6-luna" : null;
      case "openai-gpt-55" -> "openai".equals(provider) ? "gpt-5.5" : null;
      case "openai-gpt-54-mini" -> "openai".equals(provider) ? "gpt-5.4-mini" : null;
      case "deepseek-v4-flash" -> "deepseek".equals(provider) ? "deepseek-flash" : null;
      case "deepseek-v4-pro" -> "deepseek".equals(provider) ? "deepseek-v4-pro" : null;
      case "glm-54" -> "zhipu".equals(provider) ? "glm-5.4" : null;
      case "glm-53-flash" -> "zhipu".equals(provider) ? "glm-5.3-flash" : null;
      case "glm-52" -> "zhipu".equals(provider) ? "glm-5.2" : null;
      case "kimi-k3-1-pro" -> "moonshot".equals(provider) ? "kimi-k3.1-pro" : null;
      case "kimi-k3-1-pro-highspeed" -> "moonshot".equals(provider) ? "kimi-k3.1-pro-highspeed" : null;
      case "kimi-k3" -> "moonshot".equals(provider) ? "kimi-k3" : null;
      case "doubao-seed-21-pro" -> "doubao".equals(provider) ? "doubao-seed-2-1-pro-260915" : null;
      case "doubao-seed-21-lite", "doubao-seed-20-lite" -> "doubao".equals(provider) ? "doubao-seed-2-1-lite-260915" : null;
      case "doubao-seed-21-turbo" -> "doubao".equals(provider) ? "doubao-seed-2-1-turbo-260628" : null;
      case "doubao-seed-evolving", "doubao-seed-20-code" -> "doubao".equals(provider) ? "doubao-seed-evolving" : null;
      case "doubao-seed-20-pro" -> "doubao".equals(provider) ? "doubao-seed-2-0-pro-260215" : null;
      case "doubao-seed-20-mini" -> "doubao".equals(provider) ? "doubao-seed-2-0-mini-260428" : null;
      case "gemini-4-carbon", "gemini-4-neon", "gemini-4-hydrogen" -> "gemini".equals(provider) ? selectedModel : null;
      case "gemini-38-flash" -> "gemini".equals(provider) ? "gemini-3.8-flash" : null;
      case "gemini-36-flash", "gemini-35-flash" -> "gemini".equals(provider) ? "gemini-3.6-flash" : null;
      case "gemini-35-flash-lite" -> "gemini".equals(provider) ? "gemini-3.5-flash-lite" : null;
      case "gemini-31-pro-preview" -> "gemini".equals(provider) ? "gemini-3.1-pro-preview" : null;
      case "claude-fable-5-2", "claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5" ->
          "anthropic".equals(provider) ? selectedModel : null;
      case "claude-fable-5" -> "anthropic".equals(provider) ? "claude-fable-5" : null;
      case "claude-sonnet-5" -> "anthropic".equals(provider) ? "claude-sonnet-5" : null;
      case "claude-opus-48" -> "anthropic".equals(provider) ? "claude-opus-4-8" : null;
      case "claude-sonnet-46" -> "anthropic".equals(provider) ? "claude-sonnet-4-6" : null;
      case "claude-haiku-45" -> "anthropic".equals(provider) ? "claude-haiku-4-5" : null;
      default -> null;
    };
  }

  private String validateCustomApiBaseUrl(String customApiBaseUrl) {
    URI uri;
    try {
      uri = URI.create(customApiBaseUrl.trim().replaceAll("/$", ""));
    } catch (IllegalArgumentException exception) {
      throw new BadRequestException("自定义兼容接口 Base URL 格式无效");
    }
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
      throw new BadRequestException("自定义兼容接口 Base URL 必须使用 HTTPS");
    }
    if (uri.getUserInfo() != null) {
      throw new BadRequestException("自定义兼容接口 Base URL 不允许包含用户信息");
    }
    // A-4：自定义 Base URL 不允许指向本机/私网/云元数据服务，防止 SSRF（含 DNS 解析校验）
    rejectPrivateBaseUrlHost(uri.getHost());
    return uri.toString();
  }

  private void rejectPrivateBaseUrlHost(String host) {
    String normalized = host.toLowerCase(Locale.ROOT);
    if (normalized.equals("localhost") || normalized.endsWith(".localhost")
        || normalized.endsWith(".local") || normalized.equals("metadata.google.internal")
        || normalized.equals("metadata")) {
      throw new BadRequestException("自定义兼容接口 Base URL 不允许指向本机或内部服务");
    }
    try {
      for (InetAddress address : InetAddress.getAllByName(host)) {
        if (SecureResourceHttpClient.isPrivateAddress(address)) {
          throw new BadRequestException("自定义兼容接口 Base URL 不允许指向私网或内部地址");
        }
      }
    } catch (UnknownHostException exception) {
      throw new BadRequestException("自定义兼容接口 Base URL 无法解析主机");
    }
  }



}
