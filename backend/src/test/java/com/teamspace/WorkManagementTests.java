package com.teamspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkManagementTests {

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired UserRepository users;
  @Autowired MembershipRepository memberships;
  @Autowired PasswordEncoder encoder;

  private record AuthUser(UUID userId, String token, UUID orgId) {}

  private AuthUser register(String name, String orgName) throws Exception {
    String email = "work-" + UUID.randomUUID() + "@teamspace.test";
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
  void supportsIssueTypesSprintsCommentsActivityAndSecureAttachments() throws Exception {
    AuthUser owner = register("PM Owner", "Agile Org");
    AuthUser outsider = register("Outsider", "Other Org");
    AppUser dev = users.save(new AppUser("Dev Member", "dev-" + UUID.randomUUID() + "@teamspace.test", encoder.encode("StrongPassword123!")));
    memberships.save(new OrganizationMember(owner.orgId(), dev.getId(), "MEMBER"));
    String devToken = login(dev);

    // Create project
    MvcResult pRes = mvc.perform(post("/api/projects")
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", "Apollo Core", "description", "Main product"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.projectKey").value("APOL"))
        .andReturn();
    String projectId = json.readTree(pRes.getResponse().getContentAsString()).get("id").asText();

    // Create Epic -> Story -> Bug -> Subtask
    MvcResult epicRes = mvc.perform(post("/api/projects/{projectId}/tasks", projectId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("title", "Q1 Platform", "issueType", "EPIC"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.issueKey").value("APOL-1"))
        .andExpect(jsonPath("$.issueType").value("EPIC"))
        .andReturn();
    String epicId = json.readTree(epicRes.getResponse().getContentAsString()).get("id").asText();

    MvcResult storyRes = mvc.perform(post("/api/projects/{projectId}/tasks", projectId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of(
                "title", "Checkout flow",
                "issueType", "STORY",
                "parentId", epicId,
                "storyPoints", 5,
                "assigneeId", dev.getId()
            ))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.issueKey").value("APOL-2"))
        .andExpect(jsonPath("$.parentIssueKey").value("APOL-1"))
        .andExpect(jsonPath("$.storyPoints").value(5))
        .andReturn();
    String storyId = json.readTree(storyRes.getResponse().getContentAsString()).get("id").asText();

    MvcResult subtaskRes = mvc.perform(post("/api/projects/{projectId}/tasks", projectId)
            .header("Authorization", "Bearer " + devToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of(
                "title", "Validate card form",
                "issueType", "SUBTASK",
                "parentId", storyId
            ))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.issueKey").value("APOL-3"))
        .andExpect(jsonPath("$.issueType").value("SUBTASK"))
        .andReturn();
    String subtaskId = json.readTree(subtaskRes.getResponse().getContentAsString()).get("id").asText();

    // Create 2 sprints; start sprint 1; reject starting sprint 2 while sprint 1 is ACTIVE
    MvcResult s1Res = mvc.perform(post("/api/projects/{projectId}/sprints", projectId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", "Sprint 1", "goal", "Ship checkout"))))
        .andExpect(status().isCreated())
        .andReturn();
    String sprint1Id = json.readTree(s1Res.getResponse().getContentAsString()).get("id").asText();

    MvcResult s2Res = mvc.perform(post("/api/projects/{projectId}/sprints", projectId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", "Sprint 2"))))
        .andExpect(status().isCreated())
        .andReturn();
    String sprint2Id = json.readTree(s2Res.getResponse().getContentAsString()).get("id").asText();

    mvc.perform(post("/api/sprints/{id}/start", sprint1Id)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    mvc.perform(post("/api/sprints/{id}/start", sprint2Id)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isConflict());

    // Move story (DONE) and subtask (TODO) into Sprint 1
    mvc.perform(patch("/api/tasks/{id}", storyId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("sprintId", sprint1Id, "status", "DONE"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sprintName").value("Sprint 1"));

    mvc.perform(patch("/api/tasks/{id}", subtaskId)
            .header("Authorization", "Bearer " + devToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("sprintId", sprint1Id))))
        .andExpect(status().isOk());

    // Complete Sprint 1 moving incomplete items to backlog (moveIncompleteToSprintId = null)
    mvc.perform(post("/api/sprints/{id}/complete", sprint1Id)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.taskCount").value(1));

    // Comments
    MvcResult cRes = mvc.perform(post("/api/tasks/{taskId}/comments", storyId)
            .header("Authorization", "Bearer " + devToken)
            .header("X-Organization-Id", owner.orgId().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("body", "Ready for QA verification"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.authorName").value("Dev Member"))
        .andReturn();
    String commentId = json.readTree(cRes.getResponse().getContentAsString()).get("id").asText();

    mvc.perform(get("/api/tasks/{taskId}/comments", storyId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));

    // Attachments (verify HTML content-type sanitized & nosniff & attachment disposition & tenant isolation)
    MockMultipartFile file = new MockMultipartFile("file", "../notes.html", "text/html", "<b>test</b>".getBytes(StandardCharsets.UTF_8));
    MvcResult attRes = mvc.perform(multipart("/api/tasks/{taskId}/attachments", storyId)
            .file(file)
            .header("Authorization", "Bearer " + devToken)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.fileName").value("notes.html"))
        .andExpect(jsonPath("$.contentType").value("application/octet-stream"))
        .andReturn();
    String attId = json.readTree(attRes.getResponse().getContentAsString()).get("id").asText();

    // Cross-org download blocked
    mvc.perform(get("/api/attachments/{id}/download", attId)
            .header("Authorization", "Bearer " + outsider.token())
            .header("X-Organization-Id", outsider.orgId().toString()))
        .andExpect(status().isNotFound());

    // Valid download sets safe headers
    mvc.perform(get("/api/attachments/{id}/download", attId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("Content-Disposition", containsString("attachment")))
        .andExpect(content().string("<b>test</b>"));

    // Activity log captures creation, sprint, status, comment, attachment
    mvc.perform(get("/api/tasks/{taskId}/activity", storyId)
            .header("Authorization", "Bearer " + owner.token())
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));

    // Clean delete comment
    mvc.perform(delete("/api/comments/{id}", commentId)
            .header("Authorization", "Bearer " + devToken)
            .header("X-Organization-Id", owner.orgId().toString()))
        .andExpect(status().isNoContent());
  }
}

