package com.knowledgepath.api.resource;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.logging.OperationAudit;
import com.knowledgepath.api.user.User;
import com.knowledgepath.api.user.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Only an explicit administrator request may publish provider results. */
@Service
public class ResourceRefreshDispatcher {
  private final TaskExecutor executor;
  private final ResourceProviderPipeline pipeline;
  private final ResourceVerificationService verification;
  private final LearningResourceRepository resources;
  private final TransactionTemplate transactions;
  private final EntityManager entities;

  public ResourceRefreshDispatcher(@Qualifier("aiTaskExecutor") TaskExecutor executor,
      ResourceProviderPipeline pipeline, ResourceVerificationService verification,
      LearningResourceRepository resources, TransactionTemplate transactions, EntityManager entities) {
    this.executor = executor;
    this.pipeline = pipeline;
    this.verification = verification;
    this.resources = resources;
    this.transactions = transactions;
    this.entities = entities;
  }

  @PreAuthorize("hasRole('ADMIN') and #adminId == authentication.principal.id")
  public void dispatch(Long adminId, String topic) {
    String requestId = OperationAudit.currentRequestId();
    executor.execute(() -> refresh(requestId, adminId, topic));
  }

  private void refresh(String requestId, Long adminId, String topic) {
    long started = System.nanoTime();
    String status = "FAILED";
    int found = 0;
    int added = 0;
    try {
      var candidates = pipeline.search(topic, 10, ResourceProvider.Scope.VIDEO, Set.of("local-verified"));
      found = candidates.size();
      // Only report additions after the transaction commits. Null indicates revoked permissions.
      Integer committed = publish(adminId, topic, candidates);
      if (committed == null) {
        status = "DENIED";
      } else {
        added = committed;
        status = "SUCCEEDED";
      }
    } finally {
      OperationAudit.background(requestId, adminId, "RESOURCE_REFRESH", status,
          Map.of("candidates", found, "added", added), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
    }
  }

  private Integer publish(Long adminId, String topic, List<ResourceCandidate> candidates) {
    // The worker is asynchronous. Check the current database role again before writing.
    return transactions.execute(status -> {
      User admin = entities.find(User.class, adminId, LockModeType.PESSIMISTIC_WRITE);
      if (admin == null || admin.getRole() != UserRole.ADMIN) return null;
      int added = 0;
      for (ResourceCandidate candidate : candidates) {
        if (candidate.persistedResource() != null || resources.existsByUrl(candidate.url())) continue;
        VerifiedVideoCandidate video = candidate.asVideo();
        ResourceVerificationService.Verification checked;
        try {
          checked = verification.verifyVideoCandidate(topic, video);
        } catch (BadRequestException rejected) {
          continue;
        }
        // Never persist the search phrase, even as a fallback tag.
        String platform = video.platform();
        String tags = "verified-video," + candidate.provider();
        LearningResource resource = new LearningResource(
            "video", video.title(), video.description(), video.url(), platform, tags);
        resource.setQualityScore(video.qualityScore());
        resource.markVerifiedVideo(checked.note(), video.viewCount(), video.durationSeconds());
        resources.save(resource);
        added++;
      }
      return added;
    });
  }
}
