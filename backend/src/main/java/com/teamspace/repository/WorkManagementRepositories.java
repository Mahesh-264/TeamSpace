package com.teamspace;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SprintRepository extends JpaRepository<Sprint, UUID> {
  List<Sprint> findAllByOrganizationIdAndProjectIdOrderByCreatedAtDesc(UUID organizationId, UUID projectId);
  Optional<Sprint> findByIdAndOrganizationId(UUID id, UUID organizationId);
  boolean existsByOrganizationIdAndProjectIdAndStatus(UUID organizationId, UUID projectId, String status);
}

interface TaskCommentRepository extends JpaRepository<TaskComment, UUID> {
  List<TaskComment> findAllByOrganizationIdAndTaskIdOrderByCreatedAtAsc(UUID organizationId, UUID taskId);
  Optional<TaskComment> findByIdAndOrganizationId(UUID id, UUID organizationId);
  long countByOrganizationIdAndTaskId(UUID organizationId, UUID taskId);
}

interface ActivityLogRepository extends JpaRepository<ActivityLog, UUID> {
  List<ActivityLog> findTop100ByOrganizationIdAndTaskIdOrderByCreatedAtDesc(UUID organizationId, UUID taskId);
  List<ActivityLog> findTop100ByOrganizationIdAndProjectIdOrderByCreatedAtDesc(UUID organizationId, UUID projectId);
}

interface TaskAttachmentRepository extends JpaRepository<TaskAttachment, UUID> {
  List<TaskAttachment> findAllByOrganizationIdAndTaskIdOrderByCreatedAtDesc(UUID organizationId, UUID taskId);
  Optional<TaskAttachment> findByIdAndOrganizationId(UUID id, UUID organizationId);
  long countByOrganizationIdAndTaskId(UUID organizationId, UUID taskId);
}

