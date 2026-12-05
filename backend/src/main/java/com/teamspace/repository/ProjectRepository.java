package com.teamspace;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface ProjectRepository extends JpaRepository<Project,UUID> {
 List<Project> findAllByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
 Optional<Project> findByIdAndOrganizationId(UUID id,UUID organizationId);
}
