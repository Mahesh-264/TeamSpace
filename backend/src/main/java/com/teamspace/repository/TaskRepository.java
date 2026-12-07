package com.teamspace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface TaskRepository extends JpaRepository<Task,UUID> {
 List<Task> findAllByProjectIdAndOrganizationIdOrderByCreatedAtDesc(UUID projectId,UUID organizationId);
 List<Task> findAllByOrganizationIdOrderByUpdatedAtDesc(UUID organizationId);
 List<Task> findAllByOrganizationIdAndAssigneeIdOrderByDueDateAsc(UUID organizationId,UUID assigneeId);
 @Query("select t from Task t where t.organizationId = :organizationId and (t.assigneeId = :userId or t.createdBy = :userId) order by t.dueDate asc nulls last, t.updatedAt desc")
 List<Task> findMyWork(@Param("organizationId") UUID organizationId,@Param("userId") UUID userId);
 List<Task> findAllByOrganizationIdAndParentIdOrderByCreatedAtAsc(UUID organizationId,UUID parentId);
 List<Task> findAllByOrganizationIdAndSprintId(UUID organizationId,UUID sprintId);
 Optional<Task> findByIdAndOrganizationId(UUID id,UUID organizationId);
 @Modifying(clearAutomatically = true, flushAutomatically = true)
 @Query("update Task t set t.assigneeId = null where t.organizationId = :organizationId and t.assigneeId = :userId")
 int clearAssignee(@Param("organizationId") UUID organizationId,@Param("userId") UUID userId);
 @Modifying(clearAutomatically = true, flushAutomatically = true)
 @Query("update Task t set t.sprintId = null where t.organizationId = :organizationId and t.sprintId = :sprintId")
 int clearSprint(@Param("organizationId") UUID organizationId,@Param("sprintId") UUID sprintId);
 @Modifying(clearAutomatically = true, flushAutomatically = true)
 @Query("update Task t set t.parentId = null where t.organizationId = :organizationId and t.parentId = :parentId")
 int clearParent(@Param("organizationId") UUID organizationId,@Param("parentId") UUID parentId);
}
