package com.teamspace;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface MembershipRepository extends JpaRepository<OrganizationMember,UUID> {
 boolean existsByOrganizationIdAndUserId(UUID organizationId,UUID userId);
 List<OrganizationMember> findByUserId(UUID userId);
}
