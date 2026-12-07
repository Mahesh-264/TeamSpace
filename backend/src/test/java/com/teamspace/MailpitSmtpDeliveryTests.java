package com.teamspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "teamspace.mail.enabled=true",
    "spring.mail.host=localhost",
    "spring.mail.port=1025",
    "teamspace.mail.from=no-reply@teamspace.local",
    "teamspace.app-base-url=http://localhost:5174"
})
class MailpitSmtpDeliveryTests {

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  @Test
  void sendsRealSmtpEmailToMailpitAndAcceptsViaRegisterAndAccept() throws Exception {
    String ownerEmail = "smtp-owner-" + UUID.randomUUID() + "@teamspace.test";
    MvcResult reg = mvc.perform(post("/api/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of(
                "name", "Mail Owner",
                "email", ownerEmail,
                "password", "StrongPassword123!",
                "organizationName", "Mailpit Studio"
            ))))
        .andExpect(status().isCreated())
        .andReturn();
    JsonNode regJson = json.readTree(reg.getResponse().getContentAsString());
    String ownerToken = regJson.get("token").asText();
    String orgId = regJson.get("organizations").get(0).get("id").asText();

    String inviteeEmail = "smtp-invitee-" + UUID.randomUUID() + "@teamspace.test";
    mvc.perform(post("/api/organizations/invitations")
            .header("Authorization", "Bearer " + ownerToken)
            .header("X-Organization-Id", orgId)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", inviteeEmail, "role", "MEMBER"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.deliveryStatus").value("SENT"))
        .andExpect(jsonPath("$.lastSentAt").isNotEmpty());

    // Fetch captured email from Mailpit REST API
    HttpClient http = HttpClient.newHttpClient();
    HttpResponse<String> listRes = http.send(
        HttpRequest.newBuilder(URI.create("http://localhost:8025/api/v1/messages?limit=10")).GET().build(),
        HttpResponse.BodyHandlers.ofString()
    );
    assertThat(listRes.statusCode()).isEqualTo(200);
    JsonNode messages = json.readTree(listRes.body()).get("messages");
    String messageId = null;
    for (JsonNode msg : messages) {
      for (JsonNode to : msg.get("To")) {
        if (inviteeEmail.equalsIgnoreCase(to.get("Address").asText())) {
          messageId = msg.get("ID").asText();
          break;
        }
      }
      if (messageId != null) break;
    }
    assertThat(messageId).as("Email to " + inviteeEmail + " should exist in Mailpit").isNotNull();

    HttpResponse<String> msgRes = http.send(
        HttpRequest.newBuilder(URI.create("http://localhost:8025/api/v1/message/" + messageId)).GET().build(),
        HttpResponse.BodyHandlers.ofString()
    );
    assertThat(msgRes.statusCode()).isEqualTo(200);
    String textBody = json.readTree(msgRes.body()).get("Text").asText();
    Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(textBody);
    assertThat(m.find()).as("Invitation token link should appear in email body").isTrue();
    String extractedToken = m.group(1);

    // Register & accept using the emailed token
    MvcResult accepted = mvc.perform(post("/api/invitations/register-and-accept")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of(
                "token", extractedToken,
                "name", "Invited Teammate",
                "password", "StrongPassword123!"
            ))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.user.email").value(inviteeEmail))
        .andExpect(jsonPath("$.organizations[0].id").value(orgId))
        .andExpect(jsonPath("$.organizations[0].role").value("MEMBER"))
        .andReturn();

    String teammateJwt = json.readTree(accepted.getResponse().getContentAsString()).get("token").asText();
    mvc.perform(get("/api/organizations/current")
            .header("Authorization", "Bearer " + teammateJwt)
            .header("X-Organization-Id", orgId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Mailpit Studio"))
        .andExpect(jsonPath("$.currentUserRole").value("MEMBER"));
  }
}

