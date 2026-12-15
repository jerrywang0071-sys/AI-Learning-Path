package com.knowledgepath.api.logging;

import static com.knowledgepath.api.logging.AuditFields.fields;
import static java.util.Map.entry;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.user.UserDtos;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

/** Bracket security and MVC so early HTTP rejections are also recorded, once per request. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class OperationAudit extends OncePerRequestFilter {
  private static final Logger OPERATIONS = LoggerFactory.getLogger("operations");
  private static final Logger LOG = LoggerFactory.getLogger(OperationAudit.class);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String ATTRIBUTE = OperationAudit.class.getName();
  private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH", "DELETE");
  private static final Set<String> SPECIAL_READS = Set.of(
      "/api/pet/me", "/api/users/me/app-state", "/api/admin/overview");
  private static final Pattern ID = Pattern.compile(
      "/([0-9]{1,19}|[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})(?=/|$)");
  private static final Map<String, String> ACTIONS = Map.ofEntries(
      entry("POST /api/auth/register", "注册账号"),
      entry("POST /api/auth/login", "登录"),
      entry("POST /api/auth/logout", "注销会话"),
      entry("POST /api/auth/refresh", "刷新会话"),
      entry("GET /api/admin/overview", "查看管理概览"),
      entry("POST /api/users/me/ai-credentials", "保存模型凭据"),
      entry("GET /api/users/me/app-state", "加载账号设置"),
      entry("PUT /api/users/me/app-state", "保存账号设置"),
      entry("PUT /api/users/me/app-state/navigation", "切换对话或学习路径"),
      entry("POST /api/conversations", "新建对话"),
      entry("PUT /api/conversations/{id}", "更新对话"),
      entry("DELETE /api/conversations/{id}", "删除对话"),
      entry("POST /api/conversations/{id}/messages", "追加消息"),
      entry("POST /api/learning-paths", "创建学习路径"),
      entry("PUT /api/learning-paths/{id}", "更新学习节点与进度"),
      entry("POST /api/quizzes/attempts", "提交测验"),
      entry("POST /api/daily-records/pomodoro", "操作番茄钟"),
      entry("POST /api/mbti/results", "保存学习偏好"),
      entry("GET /api/pet/me", "加载并结算宠物状态"),
      entry("PUT /api/pet/state", "请求直接修改宠物状态"),
      entry("POST /api/pet/actions", "操作宠物"),
      entry("POST /api/pet/assets", "上传宠物素材"),
      entry("PUT /api/pet/active-asset", "切换宠物素材"),
      entry("POST /api/ai/guidance", "请求学习指导"),
      entry("POST /api/ai/learning-paths", "请求生成学习路径"),
      entry("POST /api/ai/quizzes", "请求生成测验"),
      entry("POST /api/ai/jobs/{id}/answers", "补充任务信息"),
      entry("POST /api/ai/jobs/{id}/cancel", "取消生成任务"),
      entry("POST /api/resources/import", "导入或更新公共资源"),
      entry("POST /api/resources/refresh", "请求收录公共资源"),
      entry("POST /api/resources/personal", "保存个人收藏"),
      entry("POST /api/resources/{id}/feedback", "提交资源反馈"),
      entry("POST /api/resources/{id}/summary", "生成公共视频摘要"),
      entry("POST /api/resources/summary", "生成临时视频摘要"));

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = path(request);
    return !path.startsWith("/api/") || !(WRITES.contains(request.getMethod())
        || ("GET".equals(readMethod(request)) && SPECIAL_READS.contains(path)));
  }

  private static String readMethod(HttpServletRequest request) {
    return "HEAD".equals(request.getMethod()) ? "GET" : request.getMethod();
  }

  private static String path(HttpServletRequest request) {
    String path = request.getServletPath();
    return path == null || path.isEmpty() ? request.getRequestURI().substring(request.getContextPath().length()) : path;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Call call = new Call();
    request.setAttribute(ATTRIBUTE, call);
    response.setHeader("X-Request-Id", call.requestId);
    boolean returned = false;
    try {
      chain.doFilter(request, response);
      returned = true;
    } finally {
      try {
        call.finish(request, response.getStatus(), returned);
      } catch (RuntimeException ignored) {
        LOG.warn("Operation metadata unavailable for request {}", call.requestId);
      }
    }
  }

  public static void authenticated(HttpServletRequest request, Long userId) {
    if (request.getAttribute(ATTRIBUTE) instanceof Call call) call.userId = userId;
  }

  static Call current() {
    if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
        && attrs.getRequest().getAttribute(ATTRIBUTE) instanceof Call call) return call;
    return null;
  }

  public static String currentRequestId() {
    Call call = current();
    return call == null ? UUID.randomUUID().toString() : call.requestId;
  }

  /** Only a committed ledger entry proves a balance change. Never report a rollback as a debit. */
  public static void reward(String eventKey, int delta, int balance) {
    Call call = current();
    if (call == null || !TransactionSynchronizationManager.isSynchronizationActive()) return;
    if (!eventKey.matches("(node|pomodoro):[0-9]{1,19}|spend:[0-9a-f-]{36}")) return;
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override public void afterCommit() {
        call.rewards.add(fields("eventKey", eventKey, "coinDelta", delta, "balanceAfter", balance));
      }
    });
  }

  public static void background(String requestId, Long userId, String operation, String status,
      Map<String, ?> data, long durationMs) {
    write(fields("time", Instant.now().toString(), "event", "BACKGROUND", "requestId", requestId,
        "userId", userId, "operation", operation, "status", status, "result", data, "durationMs", durationMs));
  }

  private static void write(Map<String, Object> record) {
    try {
      OPERATIONS.info("{}", JSON.writeValueAsString(record));
    } catch (RuntimeException | JsonProcessingException ignored) {
      // A logging failure must neither replay an operation nor copy its contents to other logs.
      LOG.warn("Unable to write operation log for request {}", record.get("requestId"));
    }
  }

  static final class Call {
    private final String requestId = UUID.randomUUID().toString();
    private final Instant time = Instant.now();
    private final long start = System.nanoTime();
    private Long userId;
    private final List<Map<String, Object>> rewards = new ArrayList<>();
    private Map<String, Object> params = Map.of();
    private Map<String, Object> result = Map.of();
    private Boolean businessSuccess;
    private String message;

    void input(Object value, String route) {
      try {
        params = AuditFields.request(value, route);
      } catch (RuntimeException invalid) {
        params = Map.of("body", "UNAVAILABLE");
      }
    }

    void output(HttpServletRequest request, ApiResponse<?> body) {
      businessSuccess = body.success();
      message = AuditFields.message(body.message());
      if (body.data() instanceof UserDtos.TokenResponse token && token.user() != null && body.success()) {
        userId = token.user().id();
      }
      try {
        if (request instanceof MultipartHttpServletRequest multipart && "/api/pet/assets".equals(path(request))) {
          params = AuditFields.upload(multipart);
        }
        result = AuditFields.response(body.data());
      } catch (RuntimeException invalid) {
        result = Map.of("data", "UNAVAILABLE");
      }
    }

    void finish(HttpServletRequest request, int status, boolean returned) {
      String method = readMethod(request);
      // Never copy raw URLs, query strings, or arbitrary path segments into the log.
      var id = ID.matcher(path(request));
      String target = id.find() ? id.group(1) : null;
      String route = id.replaceAll("/{id}");
      Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
      if (pattern instanceof String mapped && mapped.startsWith("/api/") && !mapped.contains("*")) {
        route = mapped;
      } else if (!ACTIONS.containsKey(method + " " + route)) {
        route = "/api/[unmapped]";
        target = null;
      }
      if (!returned && status < 400) status = 500;
      boolean success = returned && status >= 200 && status < 300 && !Boolean.FALSE.equals(businessSuccess);
      HttpStatus http = HttpStatus.resolve(status);
      String reason = http == null ? "UNKNOWN" : http.name();
      if (status < 300 && Boolean.FALSE.equals(businessSuccess)) reason = "BUSINESS_REJECTED";
      if (message != null) reason = message;
      if (!returned) reason = "REQUEST_FAILED";
      var event = fields("time", time.toString(), "event", "HTTP", "requestId", requestId,
          "method", request.getMethod(), "route", route, "operation", ACTIONS.getOrDefault(method + " " + route, "接口调用"),
          "targetId", target, "params", params, "httpStatus", status, "success", success,
          "response", fields("message", reason, "data", returned ? result : Map.of()),
          "durationMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
      if (!rewards.isEmpty()) event.put("rewardEvents", rewards);
      event.put("userId", userId);
      write(event);
    }
  }
}
