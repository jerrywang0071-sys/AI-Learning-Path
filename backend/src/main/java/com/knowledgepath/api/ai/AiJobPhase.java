package com.knowledgepath.api.ai;

/** Public, system-defined phases. These labels never contain model reasoning. */
public enum AiJobPhase {
  SCOPE_DEFINITION,
  PATH_SKELETON,
  RESOURCE_ENRICHMENT,
  QUIZ_GENERATION,
  COMPLETED
}
