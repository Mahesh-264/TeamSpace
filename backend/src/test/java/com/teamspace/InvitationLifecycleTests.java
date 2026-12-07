package com.teamspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InvitationLifecycleTests {

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired InvitationRepository invitations;
  @Autowired MembershipRepository memberships;
  @Autowired UserRepository users;
  @Autowired PasswordEncoder encoder;

  private record AuthUser(UUID userId, String token, UUID orgId) {}

  private AuthUser register(String name, String orgName) throws Exception {
    String email = "owner-" + UUID.randomUUID() + "@teamspace.test";
    MvcResult res = mvc.perform(post("/api/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of(
                "name", name,
                "email", email,
                "password", "StrongPassword123!",
                "organizationName", orgName
            ))))
        .andExpect(status().isCreated())
        .andReturn();
    JsonNode node = json.readTree(res.getResponse().getContentAsString());
    return new AuthUser(
        UUID.fromString(node.get("user").get("id").asText()),
        node.get("token").asText(),
        UUID.fromString(node.get("organizations").get(0).get("id").asText())
    );
  }

  private String login(String email) throws Exception {
    MvcResult res = mvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", "StrongPassword123!"))))
        .andExpect(status().isOk())
        .andReturn();
    return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
  }

  @Test
  void preventsDuplicateInvitationsAndEnforcesPermissions() throws Exception {
    AuthUser owner = register("Owner A", "Workspace A");
    AuthUser orgB = register("Owner B", "Workspace B");
    AppUser admin = users.save(new AppUser("Admin A", "admin-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    AppUser member = users.save(new AppUser("Member A", "member-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    memberships.save(new OrganizationMember(owner.orgId(), admin.getId(), "ADMIN"));
    memberships.save(new OrganizationMember(owner.orgId(), member.getId(), "MEMBER"));

    String adminToken = login(admin.getEmail());
    String memberToken = login(member.getEmail());
    String inviteeEmail = "invitee-" + UUID.randomUUID() + "@teamspace.test";

    // Member cannot invite
    mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + memberToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", inviteeEmail, "role", "MEMBER"))))
        .andExpect(status().isForbidden());

    // Admin cannot invite ADMIN
    mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + adminToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", inviteeEmail, "role", "ADMIN"))))
        .andExpect(status().isForbidden());

    // Cannot invite existing member
    mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", member.getEmail(), "role", "MEMBER"))))
        .andExpect(status().isConflict());

    // Admin invites MEMBER (with MAIL_ENABLED=false reports NOT_CONFIGURED honestly)
    MvcResult created = mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + adminToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", inviteeEmail, "role", "MEMBER"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.deliveryStatus").value("NOT_CONFIGURED"))
        .andExpect(jsonPath("$.token").doesNotExist())
        .andReturn();

    UUID invitationId = UUID.fromString(json.readTree(created.getResponse().getContentAsString()).get("id").asText());

    // Duplicate pending invitation blocked
    mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", inviteeEmail.toUpperCase(), "role", "VIEWER"))))
        .andExpect(status().isConflict());

    // Tenant isolation: Org B owner cannot revoke Org A invitation
    mvc.perform(delete("/api/organizations/invitations/{id}", invitationId)
            .header("Authorization", "Bearer " + orgB.token())
            .header("X-Organization-Id", orgB.orgId().toString()))
        .andExpect(status().isNotFound());

    // Owner revokes invitation
    mvc.perform(delete("/api/organizations/invitations/{id}", invitationId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isNoContent());

    // Can re-invite same email after revocation
    mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", inviteeEmail, "role", "PROJECT_MANAGER"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.role").value("PROJECT_MANAGER"));
  }

  @Test
  void hashesTokensEnforcesExpiryRevocationEmailMatchAndAcceptance() throws Exception {
    AuthUser owner = register("Owner Token", "Token Workspace");
    String rawToken = InvitationService.generateRawToken();
    String tokenHash = InvitationService.sha256Hex(rawToken);
    String inviteeEmail = "joiner-" + UUID.randomUUID() + "@teamspace.test";

    OrganizationInvitation inv = invitations.save(new OrganizationInvitation(
        owner.orgId(),
        inviteeEmail,
        "PROJECT_MANAGER",
        tokenHash,
        owner.userId(),
        Instant.now().plus(24, ChronoUnit.HOURS)
    ));
    assertThat(inv.getTokenHash()).hasSize(64).isNotEqualTo(rawToken);

    // Public preview works with raw token
    mvc.perform(get("/api/invitations/preview").param("token", rawToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organizationName").value("Token Workspace"))
        .andExpect(jsonPath("$.email").value(inviteeEmail))
        .andExpect(jsonPath("$.role").value("PROJECT_MANAGER"))
        .andExpect(jsonPath("$.valid").value(true));

    // Wrong user email cannot accept
    AppUser wrongUser = users.save(new AppUser("Wrong User", "wrong-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    String wrongToken = login(wrongUser.getEmail());
    mvc.perform(post("/api/invitations/accept")
            .header("Authorization", "Bearer " + wrongToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token", rawToken))))
        .andExpect(status().isForbidden());

    // Matching existing user can accept
    AppUser matchingUser = users.save(new AppUser("Matching User", inviteeEmail, encoder.encode("StrongPassword123!")));
    String matchingJwt = login(matchingUser.getEmail());
    mvc.perform(post("/api/invitations/accept")
            .header("Authorization", "Bearer " + matchingJwt)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token", rawToken))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organization.id").value(owner.orgId().toString()))
        .andExpect(jsonPath("$.organization.role").value("PROJECT_MANAGER"));

    assertThat(memberships.findByOrganizationIdAndUserId(owner.orgId(), matchingUser.getId())).isPresent();

    // Cannot accept already-accepted invitation again
    mvc.perform(post("/api/invitations/accept")
            .header("Authorization", "Bearer " + matchingJwt)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token", rawToken))))
        .andExpect(status().isConflict());

    // Expired invitation rejected with 410 GONE
    String expiredRaw = InvitationService.generateRawToken();
    invitations.save(new OrganizationInvitation(
        owner.orgId(),
        "expired-" + UUID.randomUUID() + "@teamspace.test",
        "MEMBER",
        InvitationService.sha256Hex(expiredRaw),
        owner.userId(),
        Instant.now().minus(1, ChronoUnit.HOURS)
    ));
    mvc.perform(get("/api/invitations/preview").param("token", expiredRaw))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.valid").value(false))
        .andExpect(jsonPath("$.status").value("EXPIRED"));
    mvc.perform(post("/api/invitations/register-and-accept")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("token", expiredRaw, "name", "Late User", "password", "StrongPassword123!"))))
        .andExpect(status().isGone());
  }
}

