package com.knowledgepath.api.quiz;

import com.fasterxml.jackson.databind.JsonNode;
import com.knowledgepath.api.common.BadRequestException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class QuizDtos {
  private QuizDtos() {
  }

  public record AttemptRequest(String jobId, List<Integer> answers) {
    // 逐项校验 JSON 类型，禁止小数、字符串被 Jackson 自动转成整数。
    static AttemptRequest parse(JsonNode body) {
      JsonNode answers = body.path("answers");
      String jobId = body.path("jobId").asText("");
      if (!body.isObject() || body.size() != 2 || !body.path("jobId").isTextual()
          || jobId.length() != 36 || !answers.isArray() || answers.size() != 3) {
        throw new BadRequestException("仅接受出题任务编号和三道题的答案");
      }
      List<Integer> choices = new ArrayList<>();
      for (JsonNode answer : answers) {
        if (!answer.isInt() || answer.intValue() < 0 || answer.intValue() > 3) {
          throw new BadRequestException("答案必须是 0 到 3 之间的整数");
        }
        choices.add(answer.intValue());
      }
      return new AttemptRequest(jobId, List.copyOf(choices));
    }
  }

  public record AttemptResponse(Long id, String jobId, String nodeTitle, int score, int total,
      boolean passed, Object questions, Object answers, LocalDateTime createdAt) {
  }
}
