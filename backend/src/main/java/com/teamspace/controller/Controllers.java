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
@RestController @RequestMapping("/api/projects")
class ProjectController {
 private final ProjectService service;private final TenantService tenant;
 ProjectController(ProjectService s,TenantService t){service=s;tenant=t;}
 record Create(@NotBlank @Size(max=160)String name,@Size(max=2000)String description){}
 record Update(@Size(max=160)String name,@Size(max=2000)String description,String status){}
 @GetMapping List<Map<String,Object>> list(Authentication a,@RequestHeader("X-Organization-Id")String h){return service.list(tenant.require((UUID)a.getPrincipal(),h)).stream().map(this::view).toList();}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) Map<String,Object> create(Authentication a,@RequestHeader("X-Organization-Id")String h,@Valid @RequestBody Create r){UUID u=(UUID)a.getPrincipal();return view(service.create(tenant.require(u,h),u,r.name(),r.description()));}
 @GetMapping("/{id}") Map<String,Object> get(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id){return view(service.get(id,tenant.require((UUID)a.getPrincipal(),h)));}
 @PatchMapping("/{id}") Map<String,Object> update(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id,@RequestBody Update r){return view(service.update(id,tenant.require((UUID)a.getPrincipal(),h),r.name(),r.description(),r.status()));}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id){service.delete(id,tenant.require((UUID)a.getPrincipal(),h));}
 Map<String,Object> view(Project p){return Map.of("id",p.getId(),"name",p.getName(),"description",p.getDescription()==null?"":p.getDescription(),"status",p.getStatus(),"createdAt",p.getCreatedAt());}
}
@RestController
class TaskController {
 private final TaskService service;private final TenantService tenant;
 TaskController(TaskService s,TenantService t){service=s;tenant=t;}
 record Create(@NotBlank @Size(max=200)String title,@Size(max=3000)String description,String priority,LocalDate dueDate){}
 record Update(@Size(max=200)String title,@Size(max=3000)String description,String status,String priority,LocalDate dueDate){}
 @GetMapping("/api/projects/{projectId}/tasks") List<Map<String,Object>> list(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID projectId){return service.list(projectId,tenant.require((UUID)a.getPrincipal(),h)).stream().map(this::view).toList();}
 @PostMapping("/api/projects/{projectId}/tasks") @ResponseStatus(HttpStatus.CREATED) Map<String,Object> create(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID projectId,@Valid @RequestBody Create r){UUID u=(UUID)a.getPrincipal();return view(service.create(projectId,tenant.require(u,h),u,r.title(),r.description(),r.priority(),r.dueDate()));}
 @PatchMapping("/api/tasks/{id}") Map<String,Object> update(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id,@RequestBody Update r){return view(service.update(id,tenant.require((UUID)a.getPrincipal(),h),r.title(),r.description(),r.status(),r.priority(),r.dueDate()));}
 @DeleteMapping("/api/tasks/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Authentication a,@RequestHeader("X-Organization-Id")String h,@PathVariable UUID id){service.delete(id,tenant.require((UUID)a.getPrincipal(),h));}
 Map<String,Object> view(Task t){return Map.of("id",t.getId(),"projectId",t.getProjectId(),"title",t.getTitle(),"description",t.getDescription()==null?"":t.getDescription(),"status",t.getStatus(),"priority",t.getPriority(),"dueDate",t.getDueDate()==null?"":t.getDueDate().toString());}
}
