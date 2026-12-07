package com.teamspace;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvitationRepository extends JpaRepository<OrganizationInvitation, UUID> {
  Optional<OrganizationInvitation> findByTokenHash(String tokenHash);
  Optional<OrganizationInvitation> findByIdAndOrganizationId(UUID id, UUID organizationId);
  List<OrganizationInvitation> findAllByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
  Optional<OrganizationInvitation> findFirstByOrganizationIdAndEmailIgnoreCaseAndStatus(UUID organizationId, String email, String status);
}

