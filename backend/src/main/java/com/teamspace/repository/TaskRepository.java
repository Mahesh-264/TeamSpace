package com.teamspace;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface TaskRepository extends JpaRepository<Task,UUID> {
 List<Task> findAllByProjectIdAndOrganizationIdOrderByCreatedAtDesc(UUID projectId,UUID organizationId);
 Optional<Task> findByIdAndOrganizationId(UUID id,UUID organizationId);
}
