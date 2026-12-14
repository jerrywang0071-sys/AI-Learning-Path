package com.knowledgepath.api.resource;

import java.util.List;

public interface ResourceProvider {
  String id();

  int priority();

  boolean isEnabled();

  List<ResourceCandidate> search(ResourceQuery query);

  record ResourceQuery(String topic, int limit, Scope scope) {
    public ResourceQuery {
      topic = topic == null ? "" : topic.trim();
      limit = Math.max(1, Math.min(limit, 20));
      scope = scope == null ? Scope.ALL : scope;
    }
  }

  enum Scope {
    ALL,
    TEXT,
    VIDEO
  }
}
