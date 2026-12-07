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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TaskAssignmentAndNotificationTests {

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired UserRepository users;
  @Autowired MembershipRepository memberships;
  @Autowired ProjectRepository projects;
  @Autowired PasswordEncoder encoder;

  private record AuthUser(UUID userId, String token, UUID orgId) {}

  private AuthUser register(String name, String orgName) throws Exception {
    String email = "assign-" + UUID.randomUUID() + "@teamspace.test";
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

  private String login(AppUser user) throws Exception {
    MvcResult res = mvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", user.getEmail(), "password", "StrongPassword123!"))))
        .andExpect(status().isOk())
        .andReturn();
    return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
  }

  @Test
  void assignsReassignsUnassignsAndDeliversNotificationsAndUpdatesMyTasks() throws Exception {
    AuthUser owner = register("Reporter Owner", "Assign Studio");
    AuthUser outsider = register("Outsider User", "Other Studio");

    AppUser dev1 = users.save(new AppUser("Dev One", "dev1-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    AppUser dev2 = users.save(new AppUser("Dev Two", "dev2-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    AppUser viewer = users.save(new AppUser("Viewer User", "viewer-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    memberships.save(new OrganizationMember(owner.orgId(), dev1.getId(), "MEMBER"));
    memberships.save(new OrganizationMember(owner.orgId(), dev2.getId(), "MEMBER"));
    memberships.save(new OrganizationMember(owner.orgId(), viewer.getId(), "VIEWER"));

    String dev1Token = login(dev1);
    String dev2Token = login(dev2);
    String viewerToken = login(viewer);

    Project proj = projects.save(new Project(owner.orgId(), "Launch Portal", "Launch checklist", owner.userId()));

    // Reject cross-org assignee
    mvc.perform(post("/api/projects/{projectId}/tasks", proj.getId())
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("title", "Bad task", "assigneeId", outsider.userId()))))
        .andExpect(status().isBadRequest());

    // Create task assigned to dev1 -> displays assignee & reporter names + triggers notification
    MvcResult created = mvc.perform(post("/api/projects/{projectId}/tasks", proj.getId())
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of(
                "title", "Implement search picker",
                "priority", "HIGH",
                "assigneeId", dev1.getId()
            ))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.assigneeId").value(dev1.getId().toString()))
        .andExpect(jsonPath("$.assigneeName").value("Dev One"))
        .andExpect(jsonPath("$.reporterName").value("Reporter Owner"))
        .andExpect(jsonPath("$.projectName").value("Launch Portal"))
        .andReturn();

    String taskId = json.readTree(created.getResponse().getContentAsString()).get("id").asText();

    // Viewer cannot reassign
    mvc.perform(patch("/api/tasks/{id}/assignee", taskId)
            .header("Authorization", "Bearer " + viewerToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("assigneeId", dev2.getId()))))
        .andExpect(status().isForbidden());

    // Dev1 sees task in My Tasks and has 1 unread notification
    mvc.perform(get("/api/my-tasks")
            .header("Authorization", "Bearer " + dev1Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].title").value("Implement search picker"))
        .andExpect(jsonPath("$[0].projectName").value("Launch Portal"));

    MvcResult notifRes = mvc.perform(get("/api/notifications")
            .header("Authorization", "Bearer " + dev1Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.unreadCount").value(1))
        .andExpect(jsonPath("$.items[0].type").value("TASK_ASSIGNED"))
        .andReturn();
    String notifId = json.readTree(notifRes.getResponse().getContentAsString()).get("items").get(0).get("id").asText();

    // Dev2 cannot mark Dev1's notification read
    mvc.perform(patch("/api/notifications/{id}/read", notifId)
            .header("Authorization", "Bearer " + dev2Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isNotFound());

    // Dev1 marks notification read
    mvc.perform(patch("/api/notifications/{id}/read", notifId)
            .header("Authorization", "Bearer " + dev1Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.read").value(true));

    // Reassign to Dev2 -> Dev1 My Tasks empties, Dev2 My Tasks gets it + notification
    mvc.perform(patch("/api/tasks/{id}/assignee", taskId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("assigneeId", dev2.getId()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assigneeId").value(dev2.getId().toString()))
        .andExpect(jsonPath("$.assigneeName").value("Dev Two"));

    mvc.perform(get("/api/my-tasks")
            .header("Authorization", "Bearer " + dev1Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    mvc.perform(get("/api/my-tasks")
            .header("Authorization", "Bearer " + dev2Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));

    mvc.perform(get("/api/notifications")
            .header("Authorization", "Bearer " + dev2Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.unreadCount").value(1));

    // Unassign via clearAssignee
    mvc.perform(patch("/api/tasks/{id}", taskId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clearAssignee\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.assigneeId").isEmpty());

    mvc.perform(get("/api/my-tasks")
            .header("Authorization", "Bearer " + dev2Token)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
  }
}

