package com.teamspace;



import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;

@RestController @RequestMapping("/api/auth")
class AuthController {
 private final AuthService auth;AuthController(AuthService a){auth=a;}
 record Register(@NotBlank @Size(max=120)String name,@NotBlank @Email String email,@NotBlank @Size(min=12,max=100)String password,@NotBlank @Size(max=160)String organizationName){}
 record Login(@NotBlank @Email String email,@NotBlank String password){}
 @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED) Map<String,Object> register(@Valid @RequestBody Register r){return auth.register(r.name(),r.email(),r.password(),r.organizationName());}
 @PostMapping("/login") Map<String,Object> login(@Valid @RequestBody Login r){return auth.login(r.email(),r.password());}
}
@RestController @RequestMapping("/api")
class AccountController {
 private final UserRepository users;private final MembershipRepository memberships;private final OrganizationRepository orgs;
 AccountController(UserRepository u,MembershipRepository m,OrganizationRepository o){users=u;memberships=m;orgs=o;}
 @GetMapping("/me") Map<String,Object> me(Authentication a){AppUser u=users.findById((UUID)a.getPrincipal()).orElseThrow();return Map.of("id",u.getId(),"name",u.getName(),"email",u.getEmail());}
 @GetMapping("/organizations") List<Map<String,Object>> organizations(Authentication a){return memberships.findByUserId((UUID)a.getPrincipal()).stream().map(m->{Organization o=orgs.findById(m.getOrganizationId()).orElseThrow();return Map.<String,Object>of("id",o.getId(),"name",o.getName(),"slug",o.getSlug(),"role",m.getRole());}).toList();}
}
@RestController @RequestMapping("/api/me")
class ProfileController {
 private final ProfileService profile;
 ProfileController(ProfileService p){profile=p;}
 record Update(@NotBlank @Size(max=120)String name){}
 record PasswordChange(@NotBlank String currentPassword,@NotBlank @Size(min=12,max=100)String newPassword){}
 @PatchMapping Map<String,Object> update(Authentication a,@Valid @RequestBody Update r){AppUser u=profile.rename((UUID)a.getPrincipal(),r.name());return Map.of("id",u.getId(),"name",u.getName(),"email",u.getEmail());}
 @PatchMapping("/password") @ResponseStatus(HttpStatus.NO_CONTENT) void password(Authentication a,@Valid @RequestBody PasswordChange r){profile.changePassword((UUID)a.getPrincipal(),r.currentPassword(),r.newPassword());}
}
@RestController @RequestMapping("/api/organizations")
class OrganizationController {
 private final OrganizationService service; private final TenantService tenant;
 OrganizationController(OrganizationService s,TenantService t){service=s;tenant=t;}
 record Create(@NotBlank @Size(max=160)String name){}
 record Rename(@NotBlank @Size(max=160)String name){}
 record RoleChange(@NotBlank String role){}
 record TransferOwnership(@NotNull UUID targetUserId){}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) Map<String,Object> create(Authentication a,@Valid @RequestBody Create r){UUID u=(UUID)a.getPrincipal();Organization o=service.create(u,r.name());return Map.of("id",o.getId(),"name",o.getName(),"slug",o.getSlug(),"role","OWNER");}
 @GetMapping("/current") Map<String,Object> current(Authentication a,@RequestHeader("X-Organization-Id")String h){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);return service.current(o,u);}
 @GetMapping("/members") List<Map<String,Object>> members(Authentication a,@RequestHeader("X-Organization-Id")String h,@RequestParam(required=false)String q,@RequestParam(required=false)String role){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);return service.members(o,q,role);}
 @PatchMapping Map<String,Object> rename(Authentication a,@RequestHeader("X-Organization-Id")String h,@Valid @RequestBody Rename r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN"));Organization updated=service.rename(o,r.name());return Map.of("id",updated.getId(),"name",updated.getName(),"slug",updated.getSlug());}
 @PatchMapping("/members/{userId}/role") @ResponseStatus(HttpStatus.NO_CONTENT) void role(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID userId,@Valid @RequestBody RoleChange r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN"));service.changeRole(o,u,userId,r.role());}
 @DeleteMapping("/members/me") @ResponseStatus(HttpStatus.NO_CONTENT) void leave(Authentication a,@RequestHeader("X-Organization-Id")String h){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);service.leave(o,u);}
 @DeleteMapping("/members/{userId}") @ResponseStatus(HttpStatus.NO_CONTENT) void remove(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID userId){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN"));service.remove(o,u,userId);}
 @PostMapping("/transfer-ownership") @ResponseStatus(HttpStatus.NO_CONTENT) void transferOwnership(Authentication a,@RequestHeader("X-Organization-Id")String h,@Valid @RequestBody TransferOwnership r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER"));service.transferOwnership(o,u,r.targetUserId());}
}
@RestController @RequestMapping("/api/projects")
class ProjectController {
 private final ProjectService service;private final TenantService tenant;
 ProjectController(ProjectService s,TenantService t){service=s;tenant=t;}
 record Create(@NotBlank @Size(max=160)String name,@Size(max=2000)String description){}
 record Update(@Size(max=160)String name,@Size(max=2000)String description,String status){}
 @GetMapping List<Map<String,Object>> list(Authentication a,@RequestHeader("X-Organization-Id")String h){return service.list(tenant.require((UUID)a.getPrincipal(),h)).stream().map(this::view).toList();}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) Map<String,Object> create(Authentication a,@RequestHeader("X-Organization-Id")String h,@Valid @RequestBody Create r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN","PROJECT_MANAGER"));return view(service.create(o,u,r.name(),r.description()));}
 @GetMapping("/{id}") Map<String,Object> get(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id){return view(service.get(id,tenant.require((UUID)a.getPrincipal(),h)));}
 @PatchMapping("/{id}") Map<String,Object> update(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id,@RequestBody Update r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN","PROJECT_MANAGER"));return view(service.update(id,o,r.name(),r.description(),r.status()));}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN"));service.delete(id,o);}
 Map<String,Object> view(Project p){return Map.of("id",p.getId(),"name",p.getName(),"projectKey",p.getProjectKey()==null?"PRJ":p.getProjectKey(),"description",p.getDescription()==null?"":p.getDescription(),"status",p.getStatus(),"createdAt",p.getCreatedAt());}
}
@RestController
class TaskController {
 private final TaskService service;private final TenantService tenant;private final UserRepository users;private final ProjectRepository projects;
 private final SprintRepository sprints;private final TaskRepository tasks;private final TaskCommentRepository comments;private final TaskAttachmentRepository attachments;
 TaskController(TaskService s,TenantService t,UserRepository u,ProjectRepository p,SprintRepository sp,TaskRepository tr,TaskCommentRepository tc,TaskAttachmentRepository ta){
  service=s;tenant=t;users=u;projects=p;sprints=sp;tasks=tr;comments=tc;attachments=ta;
 }
 record Create(@NotBlank @Size(max=200)String title,@Size(max=3000)String description,String priority,LocalDate dueDate,UUID assigneeId,String issueType,UUID parentId,UUID sprintId,Integer storyPoints,String status){}
 record Update(@Size(max=200)String title,@Size(max=3000)String description,String status,String priority,LocalDate dueDate,UUID assigneeId,Boolean clearAssignee,String issueType,UUID parentId,Boolean clearParent,UUID sprintId,Boolean clearSprint,Integer storyPoints,Integer position){}
 record AssigneeChange(UUID assigneeId){}
 @GetMapping("/api/projects/{projectId}/tasks") List<Map<String,Object>> list(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID projectId){return views(service.list(projectId,tenant.require((UUID)a.getPrincipal(),h)));}
 @GetMapping("/api/my-tasks") List<Map<String,Object>> mine(Authentication a,@RequestHeader("X-Organization-Id")String h){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);return views(service.assigned(u,o));}
 @PostMapping("/api/projects/{projectId}/tasks") @ResponseStatus(HttpStatus.CREATED) Map<String,Object> create(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID projectId,@Valid @RequestBody Create r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireCanEditWork(u,o);return view(service.create(projectId,o,u,r.title(),r.description(),r.priority(),r.dueDate(),r.assigneeId(),r.issueType(),r.parentId(),r.sprintId(),r.storyPoints(),r.status()));}
 @PatchMapping("/api/tasks/{id}") Map<String,Object> update(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id,@RequestBody Update r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireCanEditWork(u,o);return view(service.update(id,o,u,r.title(),r.description(),r.status(),r.priority(),r.dueDate(),r.assigneeId(),r.clearAssignee(),r.issueType(),r.parentId(),r.clearParent(),r.sprintId(),r.clearSprint(),r.storyPoints(),r.position()));}
 @PatchMapping("/api/tasks/{id}/assignee") Map<String,Object> assign(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id,@RequestBody AssigneeChange r){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireCanEditWork(u,o);return view(service.setAssignee(id,o,u,r.assigneeId()));}
 @DeleteMapping("/api/tasks/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id){UUID u=(UUID)a.getPrincipal(),o=tenant.require(u,h);tenant.requireRole(u,o,Set.of("OWNER","ADMIN","PROJECT_MANAGER"));service.delete(id,o);}
 List<Map<String,Object>> views(List<Task> list){
  if(list.isEmpty())return List.of();
  Set<UUID> userIds=new HashSet<>();
  Set<UUID> projectIds=new HashSet<>();
  Set<UUID> sprintIds=new HashSet<>();
  Set<UUID> parentIds=new HashSet<>();
  for(Task t:list){
   if(t.getAssigneeId()!=null)userIds.add(t.getAssigneeId());
   userIds.add(t.getCreatedBy());
   projectIds.add(t.getProjectId());
   if(t.getSprintId()!=null)sprintIds.add(t.getSprintId());
   if(t.getParentId()!=null)parentIds.add(t.getParentId());
  }
  Map<UUID,AppUser> userMap=new HashMap<>();
  users.findAllById(userIds).forEach(u->userMap.put(u.getId(),u));
  Map<UUID,String> projectNames=new HashMap<>();
  projects.findAllById(projectIds).forEach(p->projectNames.put(p.getId(),p.getName()));
  Map<UUID,String> sprintNames=new HashMap<>();
  if(!sprintIds.isEmpty())sprints.findAllById(sprintIds).forEach(s->sprintNames.put(s.getId(),s.getName()));
  Map<UUID,Task> parentMap=new HashMap<>();
  if(!parentIds.isEmpty())tasks.findAllById(parentIds).forEach(pt->parentMap.put(pt.getId(),pt));
  return list.stream().map(t->toMap(t,userMap,projectNames,sprintNames,parentMap)).toList();
 }
 Map<String,Object> view(Task t){return views(List.of(t)).get(0);}
 private Map<String,Object> toMap(Task t,Map<UUID,AppUser> userMap,Map<UUID,String> projectNames,Map<UUID,String> sprintNames,Map<UUID,Task> parentMap){
  AppUser assignee=t.getAssigneeId()==null?null:userMap.get(t.getAssigneeId());
  AppUser reporter=userMap.get(t.getCreatedBy());
  Task parent=t.getParentId()==null?null:parentMap.get(t.getParentId());
  Map<String,Object> m=new LinkedHashMap<>();
  m.put("id",t.getId());m.put("projectId",t.getProjectId());m.put("projectName",projectNames.getOrDefault(t.getProjectId(),"Project"));
  m.put("issueKey",t.getIssueKey());m.put("issueType",t.getIssueType());
  m.put("title",t.getTitle());m.put("description",t.getDescription()==null?"":t.getDescription());
  m.put("status",t.getStatus());m.put("priority",t.getPriority());m.put("dueDate",t.getDueDate()==null?"":t.getDueDate().toString());
  m.put("storyPoints",t.getStoryPoints());m.put("position",t.getPosition());
  m.put("parentId",t.getParentId());
  m.put("parentTitle",parent==null?null:parent.getTitle());
  m.put("parentIssueKey",parent==null?null:parent.getIssueKey());
  m.put("sprintId",t.getSprintId());
  m.put("sprintName",t.getSprintId()==null?null:sprintNames.get(t.getSprintId()));
  m.put("subtaskCount",tasks.findAllByOrganizationIdAndParentIdOrderByCreatedAtAsc(t.getOrganizationId(),t.getId()).size());
  m.put("commentCount",comments.countByOrganizationIdAndTaskId(t.getOrganizationId(),t.getId()));
  m.put("attachmentCount",attachments.countByOrganizationIdAndTaskId(t.getOrganizationId(),t.getId()));
  m.put("assigneeId",t.getAssigneeId());
  m.put("assigneeName",assignee==null?null:assignee.getName());
  m.put("assigneeEmail",assignee==null?null:assignee.getEmail());
  m.put("reporterId",t.getCreatedBy());
  m.put("reporterName",reporter==null?null:reporter.getName());
  m.put("reporterEmail",reporter==null?null:reporter.getEmail());
  m.put("createdAt",t.getCreatedAt());m.put("updatedAt",t.getUpdatedAt());
  return m;
 }
}
