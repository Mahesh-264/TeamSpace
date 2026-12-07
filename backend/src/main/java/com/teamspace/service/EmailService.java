package com.teamspace;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
class EmailService {

  private static final Logger log = LoggerFactory.getLogger(EmailService.class);
  private static final DateTimeFormatter UTC_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

  record DeliveryResult(String status, String message) {}

  private final JavaMailSender mailSender;
  private final boolean mailEnabled;
  private final String mailFrom;
  private final String appBaseUrl;

  EmailService(
      @Autowired(required = false) JavaMailSender mailSender,
      @Value("${teamspace.mail.enabled:false}") boolean mailEnabled,
      @Value("${teamspace.mail.from:no-reply@teamspace.local}") String mailFrom,
      @Value("${teamspace.app-base-url:http://localhost:5174}") String appBaseUrl) {
    this.mailSender = mailSender;
    this.mailEnabled = mailEnabled;
    this.mailFrom = mailFrom;
    this.appBaseUrl = appBaseUrl;
  }

  DeliveryResult sendInvitationEmail(
      String toEmail,
      String organizationName,
      String role,
      String inviterName,
      String rawToken,
      Instant expiresAt) {
    String base = appBaseUrl.replaceAll("/+$", "");
    String link = base + "/invitations/accept?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);

    if (!mailEnabled || mailSender == null) {
      log.info("SMTP delivery skipped (MAIL_ENABLED=false) for invitation to {} in {}", toEmail, organizationName);
      return new DeliveryResult("NOT_CONFIGURED", "SMTP email delivery is disabled (MAIL_ENABLED=false).");
    }

    try {
      MimeMessage mime = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
      helper.setFrom(mailFrom);
      helper.setTo(toEmail);
      helper.setSubject("You're invited to join " + organizationName + " on TeamSpace");

      String expiryText = UTC_FORMAT.format(expiresAt);
      String roleLabel = role.replace('_', ' ');
      String plainText =
          inviterName + " invited you to join " + organizationName + " on TeamSpace as " + roleLabel + ".\n\n"
              + "Accept your invitation here:\n" + link + "\n\n"
              + "This invitation expires on " + expiryText + ".\n"
              + "If you did not expect this invitation, you can safely ignore this email.";

      String safeOrg = HtmlUtils.htmlEscape(organizationName);
      String safeInviter = HtmlUtils.htmlEscape(inviterName);
      String safeRole = HtmlUtils.htmlEscape(roleLabel);
      String safeLink = HtmlUtils.htmlEscape(link);

      String html =
          "<div style=\"font-family:sans-serif;max-width:560px;margin:auto;padding:24px;border:1px solid #e8eaf1;border-radius:12px;\">"
              + "<h2 style=\"margin:0 0 12px;color:#171b2d;\">Join " + safeOrg + " on TeamSpace</h2>"
              + "<p style=\"color:#4b5563;line-height:1.5;\"><strong>" + safeInviter + "</strong> has invited you to join <strong>"
              + safeOrg + "</strong> as <strong>" + safeRole + "</strong>.</p>"
              + "<p style=\"margin:24px 0;\"><a href=\"" + safeLink
              + "\" style=\"display:inline-block;background:#6259e8;color:#ffffff;text-decoration:none;padding:12px 20px;border-radius:8px;font-weight:600;\">Accept Invitation</a></p>"
              + "<p style=\"color:#6b7280;font-size:12px;\">Or open this link: <a href=\"" + safeLink + "\">" + safeLink + "</a></p>"
              + "<p style=\"color:#6b7280;font-size:12px;\">This invitation expires on " + HtmlUtils.htmlEscape(expiryText) + ".</p>"
              + "</div>";

      helper.setText(plainText, html);
      mailSender.send(mime);
      return new DeliveryResult("SENT", "Invitation email sent.");
    } catch (MailException | MessagingException ex) {
      log.warn("Failed to send invitation email to {}: {}", toEmail, ex.getMessage());
      return new DeliveryResult("FAILED", "SMTP delivery failed: " + ex.getMessage());
    }
  }
}

