package com.knowledgepath.api.resource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.resource.ResourceDtos.ResourceResponse;
import com.knowledgepath.api.resource.ResourceDtos.SourceMetadata;
import com.knowledgepath.api.security.CryptoService;
import com.knowledgepath.api.user.User;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Account-bound references for search results and resources in saved learning paths. */
@Component
public class ResourceTickets {
  private static final int MAX_BYTES = 8192;
  // Base64 of the payload with CryptoService's 12-byte IV and 16-byte authentication tag.
  private static final int MAX_TICKET_LENGTH = 4 * ((MAX_BYTES + 28 + 2) / 3);
  private final CryptoService crypto;
  private final ObjectMapper mapper;

  public ResourceTickets(CryptoService crypto, ObjectMapper mapper) {
    this.crypto = crypto;
    this.mapper = mapper;
  }

  // A result without a usable link can still be displayed, but can't be saved or summarized.
  public String issue(User user, ResourceResponse resource) {
    if (user == null || user.getId() == null || !usable(resource)) return null;
    String json = snapshot(resource);
    return json == null ? null : crypto.encrypt(json, context(user));
  }

  public ResourceResponse resolve(User user, String ticket) {
    if (user == null || user.getId() == null || ticket == null || ticket.isBlank()
        || ticket.length() > MAX_TICKET_LENGTH) {
      throw invalid();
    }
    try {
      return restore(crypto.decrypt(ticket, context(user)));
    } catch (IllegalArgumentException | IllegalStateException malformed) {
      throw invalid();
    }
  }

  private String context(User user) {
    return "knowledge-path/resource/v1/" + user.getId();
  }

  // Keep only display and verification metadata. Search tags, evidence, user preferences
  // and feedback statistics do not belong in a saved copy or its credential.
  String snapshot(ResourceResponse resource) {
    SourceMetadata source = resource.source();
    SourceMetadata metadata = source == null ? null : new SourceMetadata(
        source.provider(), source.sourceType(), null, source.contentTrusted(),
        source.transcriptVerified(), source.summaryStatus());
    try {
      for (int length : new int[] {800, 160, 0}) {
        ResourceResponse safe = new ResourceResponse(
            resource.id(), resource.type(), clip(resource.title(), 300), clip(resource.description(), length),
            resource.url(), clip(resource.platform(), 80), null, resource.qualityScore(),
            0, null, 0, 0, 0, resource.verified(), resource.directVideo(), null,
            resource.viewCount(), resource.durationSeconds(), 0, metadata);
        byte[] json = mapper.writeValueAsBytes(safe);
        if (json.length <= MAX_BYTES) return new String(json, StandardCharsets.UTF_8);
      }
      return null;
    } catch (JsonProcessingException invalidResource) {
      throw invalid();
    }
  }

  ResourceResponse restore(String json) {
    if (json == null || json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw invalid();
    try {
      ResourceResponse resource = mapper.readValue(json, ResourceResponse.class);
      if (!usable(resource)) throw invalid();
      return resource;
    } catch (JsonProcessingException malformed) {
      throw invalid();
    }
  }

  private boolean usable(ResourceResponse resource) {
    if (resource == null || resource.title() == null || resource.title().isBlank()
        || resource.url() == null || resource.url().length() > 4096) return false;
    try {
      URI uri = URI.create(resource.url());
      return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
    } catch (IllegalArgumentException invalidUrl) {
      return false;
    }
  }

  private String clip(String value, int limit) {
    if (value == null || value.length() <= limit) return value;
    if (limit > 0 && Character.isHighSurrogate(value.charAt(limit - 1))) limit--;
    return value.substring(0, limit);
  }

  private BadRequestException invalid() {
    return new BadRequestException("资源凭证无效，请重新搜索后再试");
  }
}
