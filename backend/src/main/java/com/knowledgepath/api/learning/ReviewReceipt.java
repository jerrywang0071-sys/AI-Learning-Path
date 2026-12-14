package com.knowledgepath.api.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.knowledgepath.api.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** Bind a successful model review to one learner, task and rubric across the separate progress PUT. */
@Component
public class ReviewReceipt {
  private final ObjectWriter writer;
  private final SecretKeySpec key;

  public ReviewReceipt(AppProperties properties, ObjectMapper mapper) throws Exception {
    writer = mapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    Mac derive = Mac.getInstance("HmacSHA256");
    derive.init(new SecretKeySpec(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    key = new SecretKeySpec(derive.doFinal("knowledge-path/review/v2".getBytes(StandardCharsets.UTF_8)), "HmacSHA256");
  }

  public String issue(Long user, Object node, Map<?, ?> task, Map<?, ?> review) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      byte[] input = writer.writeValueAsBytes(List.of(user, node, task.get("deliverable"), task.get("criteria"),
          review.get("passed"), review.get("checks"), review.get("next")));
      return HexFormat.of().formatHex(mac.doFinal(input));
    } catch (Exception error) {
      throw new IllegalStateException("无法确认本次评阅", error);
    }
  }

  boolean valid(Long user, Long node, Map<?, ?> task, Map<String, Object> study) {
    if (!(study.get("review") instanceof Map<?, ?> review)
        || !(review.get("receipt") instanceof String receipt) || receipt.length() != 64
        || review.get("checks") == null || review.get("next") == null || !Boolean.TRUE.equals(review.get("passed"))) {
      return false;
    }
    return MessageDigest.isEqual(receipt.getBytes(StandardCharsets.UTF_8),
        issue(user, node, task, review).getBytes(StandardCharsets.UTF_8));
  }
}
