package com.knowledgepath.api.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.user.User;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resolve the learner, task and grading instructions from one owned, saved path. */
@Service
public class AssessmentContext {
  private final LearningPathRepository paths;
  private final ObjectMapper mapper;

  public AssessmentContext(LearningPathRepository paths, ObjectMapper mapper) {
    this.paths = paths;
    this.mapper = mapper;
  }

  @Transactional(readOnly = true)
  public LearningPath find(User user, Long pathId, Long nodeId) {
    if (pathId == null || nodeId == null) throw new BadRequestException("请选择已保存的学习节点");
    LearningPath path = paths.findByIdAndUser(pathId, user)
        .orElseThrow(() -> new NotFoundException("学习路径不存在"));
    LearningNode node = node(path, nodeId);
    if (!"unlocked".equals(node.getStatus()) && !"completed".equals(node.getStatus())) {
      throw new BadRequestException("请先完成前置任务");
    }
    return path;
  }

  private LearningNode node(LearningPath path, Long id) {
    return path.getNodes().stream().filter(n -> n.getId().equals(id)).findFirst()
        .orElseThrow(() -> new NotFoundException("学习节点不存在"));
  }

  Map<?, ?> task(LearningPath path, LearningNode node) {
    if (path.getGoalJson() != null) return parse(node.getTaskJson());
    return Map.of("deliverable", "围绕“" + node.getTitle() + "”写一段讲解，并用新例子说明如何应用。",
        "criteria", List.of("用自己的话准确解释核心概念", "举出一个新例子并说明判断依据"));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> review(User user, Map<String, Object> request) {
    if (!(request.get("submission") instanceof String work) || work.isBlank() || work.length() > 6000) {
      throw new BadRequestException("请提交不超过 6000 字的成果");
    }
    Long nodeId = id(request.get("nodeId"));
    LearningPath path = find(user, id(request.get("pathId")), nodeId);
    LearningNode node = node(path, nodeId);
    if (!"unlocked".equals(node.getStatus())) throw new BadRequestException("任务已经完成");
    Map<?, ?> task = task(path, node);
    Map<String, Object> input = new LinkedHashMap<>();
    input.put("nodeId", nodeId);
    input.put("topic", path.getTopic());
    input.put("title", node.getTitle());
    input.put("description", node.getDescription());
    if (path.getScopeProfileJson() != null) input.put("scopeProfile", parse(path.getScopeProfileJson()));
    input.put("level", task.get("level"));
    input.put("deliverable", task.get("deliverable"));
    input.put("criteria", task.get("criteria"));
    input.put("submission", work.strip());
    return input;
  }

  private Long id(Object value) {
    if (value instanceof Integer || value instanceof Long) return ((Number) value).longValue();
    throw new BadRequestException("学习路径或节点编号无效");
  }

  private Map<?, ?> parse(String value) {
    try {
      return mapper.readValue(value, Map.class);
    } catch (Exception invalid) {
      throw new BadRequestException("学习任务记录不完整");
    }
  }
}
