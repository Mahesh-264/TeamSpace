package com.teamspace;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
class NotificationService {
  private final NotificationRepository notifications;

  NotificationService(NotificationRepository notifications) {
    this.notifications = notifications;
  }

  @Transactional
  void notifyUser(UUID organizationId, UUID targetUserId, String type, String title, String body, String link, UUID entityId) {
    if (targetUserId == null) return;
    notifications.save(new Notification(organizationId, targetUserId, type, title, body, link, entityId));
  }

  Map<String, Object> listForUser(UUID organizationId, UUID userId) {
    List<Map<String, Object>> items = notifications
        .findTop50ByOrganizationIdAndUserIdOrderByCreatedAtDesc(organizationId, userId)
        .stream()
        .map(this::toView)
        .toList();
    long unreadCount = notifications.countByOrganizationIdAndUserIdAndReadFalse(organizationId, userId);
    return Map.of("items", items, "unreadCount", unreadCount);
  }

  @Transactional
  Map<String, Object> markRead(UUID organizationId, UUID userId, UUID notificationId) {
    Notification n = notifications.findByIdAndOrganizationIdAndUserId(notificationId, organizationId, userId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
    n.markRead();
    return toView(n);
  }

  @Transactional
  void markAllRead(UUID organizationId, UUID userId) {
    notifications.findAllByOrganizationIdAndUserIdAndReadFalse(organizationId, userId)
        .forEach(Notification::markRead);
  }

  private Map<String, Object> toView(Notification n) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", n.getId());
    m.put("type", n.getType());
    m.put("title", n.getTitle());
    m.put("body", n.getBody());
    m.put("link", n.getLink());
    m.put("entityId", n.getEntityId());
    m.put("read", n.isRead());
    m.put("createdAt", n.getCreatedAt());
    m.put("readAt", n.getReadAt());
    return m;
  }
}

@RestController
@RequestMapping("/api/notifications")
class NotificationController {
  private final NotificationService service;
  private final TenantService tenant;

  NotificationController(NotificationService service, TenantService tenant) {
    this.service = service;
    this.tenant = tenant;
  }

  @GetMapping
  Map<String, Object> list(Authentication a, @RequestHeader("X-Organization-Id") String h) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.listForUser(o, u);
  }

  @PatchMapping("/{id}/read")
  Map<String, Object> markRead(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID id) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.markRead(o, u, id);
  }

  @PostMapping("/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void markAllRead(Authentication a, @RequestHeader("X-Organization-Id") String h) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    service.markAllRead(o, u);
  }
}

