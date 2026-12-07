package com.teamspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrganizationMemberManagementTests {

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired UserRepository users;
  @Autowired MembershipRepository memberships;
  @Autowired ProjectRepository projects;
  @Autowired TaskRepository tasks;
  @Autowired PasswordEncoder encoder;

  private record AuthUser(UUID userId, String token, UUID orgId) {}

  private AuthUser registerUser(String name, String orgName) throws Exception {
    String email = "test-" + UUID.randomUUID() + "@teamspace.test";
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

  private AppUser createStandaloneUser(String name) {
    return users.save(new AppUser(name, "member-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
  }

  private String loginToken(AppUser user) throws Exception {
    MvcResult res = mvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", user.getEmail(), "password", "StrongPassword123!"))))
        .andExpect(status().isOk())
        .andReturn();
    return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
  }

  @Test
  void listsAndFiltersMembersAndCurrentOrganization() throws Exception {
    AuthUser owner = registerUser("Owner User", "Alpha Workspace");
    AppUser alice = createStandaloneUser("Alice PM");
    AppUser bob = createStandaloneUser("Bob Viewer");
    memberships.save(new OrganizationMember(owner.orgId(), alice.getId(), "PROJECT_MANAGER"));
    memberships.save(new OrganizationMember(owner.orgId(), bob.getId(), "VIEWER"));

    mvc.perform(get("/api/organizations/current")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Alpha Workspace"))
        .andExpect(jsonPath("$.currentUserRole").value("OWNER"))
        .andExpect(jsonPath("$.memberCount").value(3));

    mvc.perform(get("/api/organizations/members")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3))
        .andExpect(jsonPath("$[0].role").value("OWNER"));

    mvc.perform(get("/api/organizations/members?q=alice")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].name").value("Alice PM"));

    mvc.perform(get("/api/organizations/members?role=VIEWER")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].name").value("Bob Viewer"));
  }

  @Test
  void enforcesRoleHierarchyOnRoleUpdatesAndRemovals() throws Exception {
    AuthUser owner = registerUser("Owner One", "Beta Org");
    AppUser admin1 = createStandaloneUser("Admin One");
    AppUser admin2 = createStandaloneUser("Admin Two");
    AppUser member = createStandaloneUser("Regular Member");
    memberships.save(new OrganizationMember(owner.orgId(), admin1.getId(), "ADMIN"));
    memberships.save(new OrganizationMember(owner.orgId(), admin2.getId(), "ADMIN"));
    memberships.save(new OrganizationMember(owner.orgId(), member.getId(), "MEMBER"));

    String admin1Token = loginToken(admin1);
    String memberToken = loginToken(member);

    // Member cannot change roles
    mvc.perform(patch("/api/organizations/members/{userId}/role", admin2.getId())
            .header("Authorization", "Bearer " + memberToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"VIEWER\"}"))
        .andExpect(status().isForbidden());

    // Admin can change Member to PROJECT_MANAGER
    mvc.perform(patch("/api/organizations/members/{userId}/role", member.getId())
            .header("Authorization", "Bearer " + admin1Token)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"PROJECT_MANAGER\"}"))
        .andExpect(status().isNoContent());

    // Admin cannot promote Member to ADMIN
    mvc.perform(patch("/api/organizations/members/{userId}/role", member.getId())
            .header("Authorization", "Bearer " + admin1Token)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"ADMIN\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").exists());

    // Admin cannot remove another Admin
    mvc.perform(delete("/api/organizations/members/{userId}", admin2.getId())
            .header("Authorization", "Bearer " + admin1Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isForbidden());

    // Owner can promote and remove Admin
    mvc.perform(patch("/api/organizations/members/{userId}/role", member.getId())
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"ADMIN\"}"))
        .andExpect(status().isNoContent());

    mvc.perform(delete("/api/organizations/members/{userId}", admin2.getId())
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isNoContent());
  }

  @Test
  void memberLeaveAndOwnershipTransferAndTenantIsolation() throws Exception {
    AuthUser owner = registerUser("Owner Alpha", "Org Alpha");
    AuthUser otherOwner = registerUser("Owner Beta", "Org Beta");
    AppUser teammate = createStandaloneUser("Teammate");
    memberships.save(new OrganizationMember(owner.orgId(), teammate.getId(), "MEMBER"));
    String teammateToken = loginToken(teammate);

    Project proj = projects.save(new Project(owner.orgId(), "Core", "Desc", owner.userId()));
    Task assignedTask = new Task(owner.orgId(), proj.getId(), "Assigned work", "", "MEDIUM", null, owner.userId());
    assignedTask.assign(teammate.getId());
    tasks.save(assignedTask);

    // Owner cannot leave before transferring ownership
    mvc.perform(delete("/api/organizations/members/me")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isConflict());

    // Teammate cannot access Org Beta
    mvc.perform(get("/api/organizations/members")
            .header("Authorization", "Bearer " + teammateToken)
            .header("X-Organization-Id", otherOwner.orgId().toString()))
        .andExpect(status().isForbidden());

    // Teammate leaves Org Alpha -> clears task assignee
    mvc.perform(delete("/api/organizations/members/me")
            .header("Authorization", "Bearer " + teammateToken)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isNoContent());

    assertThat(tasks.findById(assignedTask.getId()).orElseThrow().getAssigneeId()).isNull();
    assertThat(memberships.existsByOrganizationIdAndUserId(owner.orgId(), teammate.getId())).isFalse();

    // Re-add teammate and transfer ownership
    memberships.save(new OrganizationMember(owner.orgId(), teammate.getId(), "ADMIN"));
    mvc.perform(post("/api/organizations/transfer-ownership")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("targetUserId", teammate.getId()))))
        .andExpect(status().isNoContent());

    assertThat(memberships.findByOrganizationIdAndUserId(owner.orgId(), teammate.getId()).orElseThrow().getRole()).isEqualTo("OWNER");
    assertThat(memberships.findByOrganizationIdAndUserId(owner.orgId(), owner.userId()).orElseThrow().getRole()).isEqualTo("ADMIN");
  }
}

