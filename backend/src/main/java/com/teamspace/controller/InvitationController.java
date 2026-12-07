package com.teamspace;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
class InvitationController {

  private final InvitationService service;
  private final TenantService tenant;

  InvitationController(InvitationService service, TenantService tenant) {
    this.service = service;
    this.tenant = tenant;
  }

  record CreateInvitation(@NotBlank @Email @Size(max = 255) String email, @NotBlank String role) {}
  record AcceptToken(@NotBlank String token) {}
  record RegisterAndAccept(@NotBlank String token, @NotBlank @Size(max = 120) String name, @NotBlank @Size(min = 12, max = 100) String password) {}

  @GetMapping("/api/organizations/invitations")
  List<Map<String, Object>> list(Authentication a, @RequestHeader("X-Organization-Id") String h) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN"));
    return service.list(o);
  }

  @PostMapping("/api/organizations/invitations")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> create(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @Valid @RequestBody CreateInvitation req) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN"));
    return service.create(o, u, req.email(), req.role());
  }

  @PostMapping("/api/organizations/invitations/{id}/resend")
  Map<String, Object> resend(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID id) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN"));
    return service.resend(o, u, id);
  }

  @DeleteMapping("/api/organizations/invitations/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void revoke(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID id) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN"));
    service.revoke(o, u, id);
  }

  @GetMapping("/api/invitations/preview")
  Map<String, Object> preview(@RequestParam String token) {
    return service.preview(token);
  }

  @PostMapping("/api/invitations/accept")
  Map<String, Object> accept(Authentication a, @Valid @RequestBody AcceptToken req) {
    return service.accept((UUID) a.getPrincipal(), req.token());
  }

  @PostMapping("/api/invitations/register-and-accept")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> registerAndAccept(@Valid @RequestBody RegisterAndAccept req) {
    return service.registerAndAccept(req.token(), req.name(), req.password());
  }
}

