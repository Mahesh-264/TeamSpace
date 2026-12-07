package com.teamspace;

import com.teamspace.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class InvitationService {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final Set<String> INVITABLE_ROLES = Set.of("ADMIN", "PROJECT_MANAGER", "MEMBER", "VIEWER");

  private final InvitationRepository invitations;
  private final OrganizationRepository organizations;
  private final MembershipRepository memberships;
  private final UserRepository users;
  private final PasswordEncoder encoder;
  private final JwtService jwt;
  private final EmailService emailService;
  private final long expirationHours;

  InvitationService(
      InvitationRepository invitations,
      OrganizationRepository organizations,
      MembershipRepository memberships,
      UserRepository users,
      PasswordEncoder encoder,
      JwtService jwt,
      EmailService emailService,
      @Value("${teamspace.invitation.expiration-hours:72}") long expirationHours) {
    this.invitations = invitations;
    this.organizations = organizations;
    this.memberships = memberships;
    this.users = users;
    this.encoder = encoder;
    this.jwt = jwt;
    this.emailService = emailService;
    this.expirationHours = Math.max(1, expirationHours);
  }

  @Transactional
  Map<String, Object> create(UUID orgId, UUID actorId, String emailRaw, String role) {
    String email = emailRaw.trim().toLowerCase(Locale.ROOT);
    if (!INVITABLE_ROLES.contains(role)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported organization role");
    }

    OrganizationMember actor = memberships.findByOrganizationIdAndUserId(orgId, actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member of this organization"));
    if (!Set.of("OWNER", "ADMIN").contains(actor.getRole())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only organization owners and admins can invite members");
    }
    if ("ADMIN".equals(role) && !"OWNER".equals(actor.getRole())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the organization owner can invite an admin");
    }

    users.findByEmailIgnoreCase(email).ifPresent(existingUser -> {
      if (memberships.existsByOrganizationIdAndUserId(orgId, existingUser.getId())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "This user is already a member of the organization");
      }
    });

    invitations.findFirstByOrganizationIdAndEmailIgnoreCaseAndStatus(orgId, email, "PENDING")
        .ifPresent(existing -> {
          if (!existing.isExpired()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A pending invitation already exists for this email");
          }
          existing.markExpired();
          invitations.saveAndFlush(existing);
        });

    String rawToken = generateRawToken();
    String tokenHash = sha256Hex(rawToken);
    Instant expiresAt = Instant.now().plus(Duration.ofHours(expirationHours));
    OrganizationInvitation invitation = invitations.save(
        new OrganizationInvitation(orgId, email, role, tokenHash, actorId, expiresAt)
    );

    Organization org = organizations.findById(orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
    AppUser actorUser = users.findById(actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

    EmailService.DeliveryResult delivery = emailService.sendInvitationEmail(
        email, org.getName(), role, actorUser.getName(), rawToken, expiresAt
    );
    if ("SENT".equals(delivery.status())) {
      invitation.markSent();
    }

    Map<String, Object> result = toView(invitation, actorUser.getName());
    result.put("deliveryStatus", delivery.status());
    result.put("deliveryMessage", delivery.message());
    return result;
  }

  @Transactional
  List<Map<String, Object>> list(UUID orgId) {
    List<OrganizationInvitation> list = invitations.findAllByOrganizationIdOrderByCreatedAtDesc(orgId);
    Set<UUID> inviterIds = new HashSet<>();
    for (OrganizationInvitation inv : list) {
      if ("PENDING".equals(inv.getStatus()) && inv.isExpired()) {
        inv.markExpired();
      }
      inviterIds.add(inv.getInvitedBy());
    }
    Map<UUID, String> inviterNames = new HashMap<>();
    users.findAllById(inviterIds).forEach(u -> inviterNames.put(u.getId(), u.getName()));

    return list.stream()
        .map(inv -> toView(inv, inviterNames.getOrDefault(inv.getInvitedBy(), "Team member")))
        .toList();
  }

  @Transactional
  Map<String, Object> resend(UUID orgId, UUID actorId, UUID invitationId) {
    OrganizationMember actor = memberships.findByOrganizationIdAndUserId(orgId, actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member of this organization"));
    if (!Set.of("OWNER", "ADMIN").contains(actor.getRole())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only organization owners and admins can resend invitations");
    }

    OrganizationInvitation inv = invitations.findByIdAndOrganizationId(invitationId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found"));
    if ("ADMIN".equals(inv.getRole()) && !"OWNER".equals(actor.getRole())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the organization owner can manage admin invitations");
    }
    if (!Set.of("PENDING", "EXPIRED").contains(inv.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending or expired invitations can be resent");
    }

    users.findByEmailIgnoreCase(inv.getEmail()).ifPresent(existingUser -> {
      if (memberships.existsByOrganizationIdAndUserId(orgId, existingUser.getId())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "This user is already a member of the organization");
      }
    });

    String rawToken = generateRawToken();
    Instant expiresAt = Instant.now().plus(Duration.ofHours(expirationHours));
    inv.rotateToken(sha256Hex(rawToken), expiresAt);

    Organization org = organizations.findById(orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
    AppUser actorUser = users.findById(actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

    EmailService.DeliveryResult delivery = emailService.sendInvitationEmail(
        inv.getEmail(), org.getName(), inv.getRole(), actorUser.getName(), rawToken, expiresAt
    );
    if ("SENT".equals(delivery.status())) {
      inv.markSent();
    }

    String inviterName = users.findById(inv.getInvitedBy()).map(AppUser::getName).orElse(actorUser.getName());
    Map<String, Object> result = toView(inv, inviterName);
    result.put("deliveryStatus", delivery.status());
    result.put("deliveryMessage", delivery.message());
    return result;
  }

  @Transactional
  void revoke(UUID orgId, UUID actorId, UUID invitationId) {
    OrganizationMember actor = memberships.findByOrganizationIdAndUserId(orgId, actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member of this organization"));
    if (!Set.of("OWNER", "ADMIN").contains(actor.getRole())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only organization owners and admins can revoke invitations");
    }

    OrganizationInvitation inv = invitations.findByIdAndOrganizationId(invitationId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found"));
    if ("ADMIN".equals(inv.getRole()) && !"OWNER".equals(actor.getRole())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the organization owner can revoke admin invitations");
    }
    if ("PENDING".equals(inv.getStatus()) && inv.isExpired()) {
      inv.markExpired();
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Invitation has already expired");
    }
    if (!"PENDING".equals(inv.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending invitations can be revoked");
    }
    inv.markRevoked();
  }

  @Transactional
  Map<String, Object> preview(String rawToken) {
    OrganizationInvitation inv = findByRawToken(rawToken);
    if ("PENDING".equals(inv.getStatus()) && inv.isExpired()) {
      inv.markExpired();
    }
    Organization org = organizations.findById(inv.getOrganizationId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
    boolean valid = "PENDING".equals(inv.getStatus()) && !inv.isExpired();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("organizationName", org.getName());
    out.put("email", inv.getEmail());
    out.put("role", inv.getRole());
    out.put("status", inv.getStatus());
    out.put("expiresAt", inv.getExpiresAt());
    out.put("valid", valid);
    if (valid) {
      out.put("userExists", users.existsByEmailIgnoreCase(inv.getEmail()));
    }
    return out;
  }

  @Transactional
  Map<String, Object> accept(UUID userId, String rawToken) {
    OrganizationInvitation inv = findValidPendingInvitation(rawToken);
    AppUser user = users.findById(userId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    if (!user.getEmail().equalsIgnoreCase(inv.getEmail())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This invitation was issued for a different email address");
    }
    if (!memberships.existsByOrganizationIdAndUserId(inv.getOrganizationId(), userId)) {
      memberships.save(new OrganizationMember(inv.getOrganizationId(), userId, inv.getRole()));
    }
    inv.markAccepted(userId);
    Organization org = organizations.findById(inv.getOrganizationId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
    return Map.of("organization", Map.of("id", org.getId(), "name", org.getName(), "slug", org.getSlug(), "role", inv.getRole()));
  }

  @Transactional
  Map<String, Object> registerAndAccept(String rawToken, String name, String password) {
    OrganizationInvitation inv = findValidPendingInvitation(rawToken);
    if (users.existsByEmailIgnoreCase(inv.getEmail())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists. Please sign in to accept.");
    }
    if (password.length() < 12) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 12 characters");
    }
    AppUser user = users.save(new AppUser(name.trim(), inv.getEmail(), encoder.encode(password)));
    memberships.save(new OrganizationMember(inv.getOrganizationId(), user.getId(), inv.getRole()));
    inv.markAccepted(user.getId());
    Organization org = organizations.findById(inv.getOrganizationId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
    return Map.of(
        "token", jwt.generate(user.getId()),
        "user", Map.of("id", user.getId(), "name", user.getName(), "email", user.getEmail()),
        "organizations", List.of(Map.of("id", org.getId(), "name", org.getName(), "slug", org.getSlug(), "role", inv.getRole()))
    );
  }

  private OrganizationInvitation findByRawToken(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invitation token is required");
    }
    return invitations.findByTokenHash(sha256Hex(rawToken.trim()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found"));
  }

  private OrganizationInvitation findValidPendingInvitation(String rawToken) {
    OrganizationInvitation inv = findByRawToken(rawToken);
    if ("PENDING".equals(inv.getStatus()) && inv.isExpired()) {
      inv.markExpired();
      invitations.saveAndFlush(inv);
      throw new ResponseStatusException(HttpStatus.GONE, "This invitation has expired");
    }
    if ("EXPIRED".equals(inv.getStatus())) {
      throw new ResponseStatusException(HttpStatus.GONE, "This invitation has expired");
    }
    if ("REVOKED".equals(inv.getStatus())) {
      throw new ResponseStatusException(HttpStatus.GONE, "This invitation has been revoked");
    }
    if ("ACCEPTED".equals(inv.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "This invitation has already been accepted");
    }
    return inv;
  }

  static String generateRawToken() {
    byte[] buf = new byte[32];
    RANDOM.nextBytes(buf);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
  }

  static String sha256Hex(String raw) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder(digest.length * 2);
      for (byte b : digest) {
        sb.append(Character.forDigit((b >> 4) & 0xF, 16));
        sb.append(Character.forDigit(b & 0xF, 16));
      }
      return sb.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }

  private Map<String, Object> toView(OrganizationInvitation inv, String invitedByName) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", inv.getId());
    m.put("email", inv.getEmail());
    m.put("role", inv.getRole());
    m.put("status", inv.getStatus());
    m.put("invitedByName", invitedByName);
    m.put("createdAt", inv.getCreatedAt());
    m.put("expiresAt", inv.getExpiresAt());
    m.put("acceptedAt", inv.getAcceptedAt());
    m.put("revokedAt", inv.getRevokedAt());
    m.put("lastSentAt", inv.getLastSentAt());
    return m;
  }
}

