package com.teamspace;

import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
class WorkManagementService {

  private static final long MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024;

  private final SprintRepository sprints;
  private final TaskCommentRepository comments;
  private final ActivityLogRepository activities;
  private final TaskAttachmentRepository attachments;
  private final TaskRepository tasks;
  private final ProjectRepository projects;
  private final UserRepository users;
  private final MembershipRepository memberships;
  private final NotificationService notifications;

  WorkManagementService(
      SprintRepository sprints,
      TaskCommentRepository comments,
      ActivityLogRepository activities,
      TaskAttachmentRepository attachments,
      TaskRepository tasks,
      ProjectRepository projects,
      UserRepository users,
      MembershipRepository memberships,
      NotificationService notifications) {
    this.sprints = sprints;
    this.comments = comments;
    this.activities = activities;
    this.attachments = attachments;
    this.tasks = tasks;
    this.projects = projects;
    this.users = users;
    this.memberships = memberships;
    this.notifications = notifications;
  }

  void recordActivity(UUID orgId, UUID projectId, UUID taskId, UUID actorId, String action, String details) {
    activities.save(new ActivityLog(orgId, projectId, taskId, actorId, action, details));
  }

  // --- Sprints ---

  List<Map<String, Object>> listSprints(UUID projectId, UUID orgId) {
    requireProject(projectId, orgId);
    List<Sprint> list = sprints.findAllByOrganizationIdAndProjectIdOrderByCreatedAtDesc(orgId, projectId);
    List<Task> projectTasks = tasks.findAllByProjectIdAndOrganizationIdOrderByCreatedAtDesc(projectId, orgId);
    Map<UUID, List<Task>> bySprint = new HashMap<>();
    for (Task t : projectTasks) {
      if (t.getSprintId() != null) {
        bySprint.computeIfAbsent(t.getSprintId(), k -> new ArrayList<>()).add(t);
      }
    }
    return list.stream().map(s -> sprintView(s, bySprint.getOrDefault(s.getId(), List.of()))).toList();
  }

  @Transactional
  Map<String, Object> createSprint(UUID projectId, UUID orgId, UUID actorId, String name, String goal, LocalDate startDate, LocalDate endDate) {
    requireProject(projectId, orgId);
    if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sprint end date cannot be before start date");
    }
    Sprint sprint = sprints.save(new Sprint(orgId, projectId, name, goal, startDate, endDate, actorId));
    recordActivity(orgId, projectId, null, actorId, "SPRINT_CREATED", "Created sprint \"" + sprint.getName() + "\"");
    return sprintView(sprint, List.of());
  }

  @Transactional
  Map<String, Object> startSprint(UUID sprintId, UUID orgId, UUID actorId) {
    Sprint sprint = sprints.findByIdAndOrganizationId(sprintId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
    if (!"PLANNED".equals(sprint.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only planned sprints can be started");
    }
    if (sprints.existsByOrganizationIdAndProjectIdAndStatus(orgId, sprint.getProjectId(), "ACTIVE")) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "This project already has an active sprint");
    }
    sprint.start();
    recordActivity(orgId, sprint.getProjectId(), null, actorId, "SPRINT_STARTED", "Started sprint \"" + sprint.getName() + "\"");
    return sprintView(sprint, tasks.findAllByOrganizationIdAndSprintId(orgId, sprint.getId()));
  }

  @Transactional
  Map<String, Object> completeSprint(UUID sprintId, UUID orgId, UUID actorId, UUID moveIncompleteToSprintId) {
    Sprint sprint = sprints.findByIdAndOrganizationId(sprintId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
    if (!"ACTIVE".equals(sprint.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only active sprints can be completed");
    }
    if (moveIncompleteToSprintId != null) {
      if (moveIncompleteToSprintId.equals(sprintId)) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot move incomplete items into the completed sprint");
      }
      Sprint target = sprints.findByIdAndOrganizationId(moveIncompleteToSprintId, orgId)
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Target sprint not found"));
      if (!target.getProjectId().equals(sprint.getProjectId()) || "COMPLETED".equals(target.getStatus())) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target sprint must be an active or planned sprint in the same project");
      }
    }
    sprint.complete();
    List<Task> sprintTasks = tasks.findAllByOrganizationIdAndSprintId(orgId, sprint.getId());
    for (Task t : sprintTasks) {
      if (!"DONE".equals(t.getStatus()) && !"CANCELLED".equals(t.getStatus())) {
        t.setSprintId(moveIncompleteToSprintId);
      }
    }
    recordActivity(orgId, sprint.getProjectId(), null, actorId, "SPRINT_COMPLETED", "Completed sprint \"" + sprint.getName() + "\"");
    return sprintView(sprint, tasks.findAllByOrganizationIdAndSprintId(orgId, sprint.getId()));
  }

  @Transactional
  void deleteSprint(UUID sprintId, UUID orgId, UUID actorId) {
    Sprint sprint = sprints.findByIdAndOrganizationId(sprintId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
    tasks.clearSprint(orgId, sprintId);
    recordActivity(orgId, sprint.getProjectId(), null, actorId, "SPRINT_DELETED", "Deleted sprint \"" + sprint.getName() + "\"");
    sprints.delete(sprint);
  }

  // --- Comments ---

  List<Map<String, Object>> listComments(UUID taskId, UUID orgId) {
    requireTask(taskId, orgId);
    List<TaskComment> list = comments.findAllByOrganizationIdAndTaskIdOrderByCreatedAtAsc(orgId, taskId);
    Map<UUID, AppUser> authorMap = new HashMap<>();
    users.findAllById(list.stream().map(TaskComment::getAuthorId).toList()).forEach(u -> authorMap.put(u.getId(), u));
    return list.stream().map(c -> commentView(c, authorMap.get(c.getAuthorId()))).toList();
  }

  @Transactional
  Map<String, Object> addComment(UUID taskId, UUID orgId, UUID actorId, String body) {
    Task task = requireTask(taskId, orgId);
    TaskComment comment = comments.save(new TaskComment(orgId, taskId, actorId, body));
    AppUser actor = users.findById(actorId).orElse(null);
    String actorName = actor == null ? "A teammate" : actor.getName();
    recordActivity(orgId, task.getProjectId(), task.getId(), actorId, "COMMENT_ADDED", actorName + " commented on \"" + task.getTitle() + "\"");

    Set<UUID> recipients = new HashSet<>();
    if (task.getAssigneeId() != null && !task.getAssigneeId().equals(actorId)) {
      recipients.add(task.getAssigneeId());
    }
    if (!task.getCreatedBy().equals(actorId)) {
      recipients.add(task.getCreatedBy());
    }
    for (UUID target : recipients) {
      notifications.notifyUser(
          orgId,
          target,
          "COMMENT_ADDED",
          "New comment on " + (task.getIssueKey() != null ? task.getIssueKey() : task.getTitle()),
          actorName + " commented: " + (body.length() > 120 ? body.substring(0, 120) + "..." : body),
          "/app/projects/" + task.getProjectId() + "/board",
          task.getId()
      );
    }
    return commentView(comment, actor);
  }

  @Transactional
  void deleteComment(UUID commentId, UUID orgId, UUID actorId) {
    TaskComment comment = comments.findByIdAndOrganizationId(commentId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found"));
    OrganizationMember member = memberships.findByOrganizationIdAndUserId(orgId, actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member of this organization"));
    boolean isPrivileged = Set.of("OWNER", "ADMIN", "PROJECT_MANAGER").contains(member.getRole());
    if (!comment.getAuthorId().equals(actorId) && !isPrivileged) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own comments");
    }
    comments.delete(comment);
  }

  // --- Activity History ---

  List<Map<String, Object>> taskActivity(UUID taskId, UUID orgId) {
    requireTask(taskId, orgId);
    return toActivityViews(activities.findTop100ByOrganizationIdAndTaskIdOrderByCreatedAtDesc(orgId, taskId));
  }

  List<Map<String, Object>> projectActivity(UUID projectId, UUID orgId) {
    requireProject(projectId, orgId);
    return toActivityViews(activities.findTop100ByOrganizationIdAndProjectIdOrderByCreatedAtDesc(orgId, projectId));
  }

  private List<Map<String, Object>> toActivityViews(List<ActivityLog> list) {
    Map<UUID, AppUser> actorMap = new HashMap<>();
    users.findAllById(list.stream().map(ActivityLog::getActorId).toList()).forEach(u -> actorMap.put(u.getId(), u));
    return list.stream().map(a -> {
      AppUser u = actorMap.get(a.getActorId());
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", a.getId());
      m.put("projectId", a.getProjectId());
      m.put("taskId", a.getTaskId());
      m.put("actorId", a.getActorId());
      m.put("actorName", u == null ? "Team member" : u.getName());
      m.put("action", a.getAction());
      m.put("details", a.getDetails());
      m.put("createdAt", a.getCreatedAt());
      return m;
    }).toList();
  }

  // --- Attachments ---

  List<Map<String, Object>> listAttachments(UUID taskId, UUID orgId) {
    requireTask(taskId, orgId);
    List<TaskAttachment> list = attachments.findAllByOrganizationIdAndTaskIdOrderByCreatedAtDesc(orgId, taskId);
    Map<UUID, AppUser> uploaderMap = new HashMap<>();
    users.findAllById(list.stream().map(TaskAttachment::getUploadedBy).toList()).forEach(u -> uploaderMap.put(u.getId(), u));
    return list.stream().map(att -> attachmentView(att, uploaderMap.get(att.getUploadedBy()))).toList();
  }

  @Transactional
  Map<String, Object> uploadAttachment(UUID taskId, UUID orgId, UUID actorId, MultipartFile file) {
    Task task = requireTask(taskId, orgId);
    if (file == null || file.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attachment file cannot be empty");
    }
    if (file.getSize() > MAX_ATTACHMENT_BYTES) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Attachment size exceeds 5 MB limit");
    }
    String fileName = sanitizeFileName(file.getOriginalFilename());
    String contentType = sanitizeContentType(file.getContentType());
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded file");
    }
    TaskAttachment saved = attachments.save(new TaskAttachment(orgId, taskId, actorId, fileName, contentType, bytes));
    AppUser actor = users.findById(actorId).orElse(null);
    recordActivity(orgId, task.getProjectId(), task.getId(), actorId, "ATTACHMENT_ADDED", "Uploaded \"" + fileName + "\"");
    return attachmentView(saved, actor);
  }

  TaskAttachment getAttachmentForDownload(UUID attachmentId, UUID orgId) {
    return attachments.findByIdAndOrganizationId(attachmentId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found"));
  }

  @Transactional
  void deleteAttachment(UUID attachmentId, UUID orgId, UUID actorId) {
    TaskAttachment att = attachments.findByIdAndOrganizationId(attachmentId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found"));
    OrganizationMember member = memberships.findByOrganizationIdAndUserId(orgId, actorId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member of this organization"));
    boolean isPrivileged = Set.of("OWNER", "ADMIN", "PROJECT_MANAGER").contains(member.getRole());
    if (!att.getUploadedBy().equals(actorId) && !isPrivileged) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete attachments you uploaded");
    }
    attachments.delete(att);
  }

  private void requireProject(UUID projectId, UUID orgId) {
    if (projects.findByIdAndOrganizationId(projectId, orgId).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found");
    }
  }

  private Task requireTask(UUID taskId, UUID orgId) {
    return tasks.findByIdAndOrganizationId(taskId, orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found"));
  }

  private static String sanitizeFileName(String raw) {
    if (raw == null || raw.isBlank()) return "attachment";
    String base = raw.replace('\\', '/');
    int idx = base.lastIndexOf('/');
    if (idx >= 0) base = base.substring(idx + 1);
    base = base.replaceAll("[\\r\\n\\t\\p{Cntrl}\"]", "_").trim();
    if (base.isBlank() || ".".equals(base) || "..".equals(base)) return "attachment";
    return base.length() > 255 ? base.substring(0, 255) : base;
  }

  private static String sanitizeContentType(String raw) {
    if (raw == null || raw.isBlank() || raw.contains("html") || raw.contains("svg") || raw.contains("javascript")) {
      return "application/octet-stream";
    }
    return raw.length() > 150 ? raw.substring(0, 150) : raw;
  }

  private Map<String, Object> sprintView(Sprint s, List<Task> sprintTasks) {
    int totalPoints = sprintTasks.stream().map(Task::getStoryPoints).filter(Objects::nonNull).mapToInt(Integer::intValue).sum();
    int doneCount = (int) sprintTasks.stream().filter(t -> "DONE".equals(t.getStatus())).count();
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", s.getId());
    m.put("projectId", s.getProjectId());
    m.put("name", s.getName());
    m.put("goal", s.getGoal() == null ? "" : s.getGoal());
    m.put("status", s.getStatus());
    m.put("startDate", s.getStartDate() == null ? "" : s.getStartDate().toString());
    m.put("endDate", s.getEndDate() == null ? "" : s.getEndDate().toString());
    m.put("createdAt", s.getCreatedAt());
    m.put("completedAt", s.getCompletedAt());
    m.put("taskCount", sprintTasks.size());
    m.put("doneCount", doneCount);
    m.put("totalStoryPoints", totalPoints);
    return m;
  }

  private Map<String, Object> commentView(TaskComment c, AppUser author) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", c.getId());
    m.put("taskId", c.getTaskId());
    m.put("authorId", c.getAuthorId());
    m.put("authorName", author == null ? "Team member" : author.getName());
    m.put("authorEmail", author == null ? "" : author.getEmail());
    m.put("body", c.getBody());
    m.put("createdAt", c.getCreatedAt());
    m.put("updatedAt", c.getUpdatedAt());
    return m;
  }

  private Map<String, Object> attachmentView(TaskAttachment att, AppUser uploader) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", att.getId());
    m.put("taskId", att.getTaskId());
    m.put("fileName", att.getFileName());
    m.put("contentType", att.getContentType());
    m.put("sizeBytes", att.getSizeBytes());
    m.put("uploadedBy", att.getUploadedBy());
    m.put("uploadedByName", uploader == null ? "Team member" : uploader.getName());
    m.put("createdAt", att.getCreatedAt());
    return m;
  }
}

