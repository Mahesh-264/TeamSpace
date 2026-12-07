package com.teamspace;


import com.teamspace.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

@Service
class TenantService {
 private final MembershipRepository memberships;
 TenantService(MembershipRepository m){memberships=m;}
 UUID require(UUID user,String header){
  if(header==null||header.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"X-Organization-Id is required");
  UUID org;try{org=UUID.fromString(header);}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid organization ID");}
  if(!memberships.existsByOrganizationIdAndUserId(org,user))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization");
  return org;
 }
 void requireRole(UUID user,UUID organization,Set<String> allowed){
  String role=memberships.findByOrganizationIdAndUserId(organization,user).map(OrganizationMember::getRole)
    .orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization"));
  if(!allowed.contains(role))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Your organization role cannot perform this action");
 }
 void requireCanEditWork(UUID user,UUID organization){requireRole(user,organization,Set.of("OWNER","ADMIN","PROJECT_MANAGER","MEMBER"));}
}
@Service
class OrganizationService {
 private static final Map<String,Integer> ROLE_ORDER = Map.of("OWNER",0,"ADMIN",1,"PROJECT_MANAGER",2,"MEMBER",3,"VIEWER",4);
 private final OrganizationRepository organizations; private final MembershipRepository memberships; private final UserRepository users; private final TaskRepository tasks;
 OrganizationService(OrganizationRepository o,MembershipRepository m,UserRepository u,TaskRepository t){organizations=o;memberships=m;users=u;tasks=t;}
 @Transactional Organization create(UUID user,String name){String base=slug(name),candidate=base;int i=2;while(organizations.existsBySlug(candidate))candidate=base+"-"+i++;Organization organization=organizations.save(new Organization(name.trim(),candidate));memberships.save(new OrganizationMember(organization.getId(),user,"OWNER"));return organization;}
 @Transactional Organization rename(UUID id,String name){Organization o=organizations.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Organization not found"));o.rename(name.trim());return o;}
 Map<String,Object> current(UUID organizationId,UUID userId){
  Organization o=organizations.findById(organizationId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Organization not found"));
  OrganizationMember m=memberships.findByOrganizationIdAndUserId(organizationId,userId).orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization"));
  return Map.of("id",o.getId(),"name",o.getName(),"slug",o.getSlug(),"createdAt",o.getCreatedAt(),"currentUserRole",m.getRole(),"memberCount",memberships.countByOrganizationId(organizationId));
 }
 List<Map<String,Object>> members(UUID id,String query,String roleFilter){
  List<OrganizationMember> list=memberships.findByOrganizationId(id);
  Map<UUID,AppUser> userMap=new HashMap<>();
  users.findAllById(list.stream().map(OrganizationMember::getUserId).toList()).forEach(u->userMap.put(u.getId(),u));
  String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
  String rf=roleFilter==null?"":roleFilter.trim().toUpperCase(Locale.ROOT);
  return list.stream()
    .filter(m->rf.isEmpty()||rf.equals(m.getRole()))
    .map(m->{
     AppUser u=userMap.get(m.getUserId());
     if(u==null)throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Member user record missing");
     return Map.<String,Object>of("userId",u.getId(),"name",u.getName(),"email",u.getEmail(),"role",m.getRole(),"joinedAt",m.getJoinedAt());
    })
    .filter(row->q.isEmpty()||row.get("name").toString().toLowerCase(Locale.ROOT).contains(q)||row.get("email").toString().toLowerCase(Locale.ROOT).contains(q))
    .sorted(Comparator.<Map<String,Object>,Integer>comparing(r->ROLE_ORDER.getOrDefault(r.get("role").toString(),99))
      .thenComparing(r->r.get("name").toString().toLowerCase(Locale.ROOT)))
    .toList();
 }
 @Transactional void changeRole(UUID organization,UUID actorUserId,UUID targetUserId,String role){
  if(!Set.of("ADMIN","PROJECT_MANAGER","MEMBER","VIEWER").contains(role))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported organization role");
  OrganizationMember actor=memberships.findByOrganizationIdAndUserId(organization,actorUserId).orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization"));
  OrganizationMember target=memberships.findByOrganizationIdAndUserId(organization,targetUserId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Member not found"));
  if("OWNER".equals(target.getRole()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Organization owner role cannot be changed");
  if(actorUserId.equals(targetUserId))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"You cannot change your own organization role");
  if(!"OWNER".equals(actor.getRole())){
   if("ADMIN".equals(target.getRole()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the organization owner can change an admin's role");
   if("ADMIN".equals(role))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the organization owner can assign the ADMIN role");
  }
  target.changeRole(role);
 }
 @Transactional void remove(UUID organization,UUID actorUserId,UUID targetUserId){
  OrganizationMember actor=memberships.findByOrganizationIdAndUserId(organization,actorUserId).orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization"));
  OrganizationMember target=memberships.findByOrganizationIdAndUserId(organization,targetUserId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Member not found"));
  if("OWNER".equals(target.getRole()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Organization owner cannot be removed");
  if(actorUserId.equals(targetUserId))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Use the leave organization action to remove yourself");
  if(!"OWNER".equals(actor.getRole())&&"ADMIN".equals(target.getRole()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the organization owner can remove an admin");
  tasks.clearAssignee(organization,targetUserId);
  memberships.delete(target);
 }
 @Transactional void leave(UUID organization,UUID actorUserId){
  OrganizationMember m=memberships.findByOrganizationIdAndUserId(organization,actorUserId).orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization"));
  if("OWNER".equals(m.getRole()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Organization owner must transfer ownership before leaving");
  tasks.clearAssignee(organization,actorUserId);
  memberships.delete(m);
 }
 @Transactional void transferOwnership(UUID organization,UUID currentOwnerId,UUID targetUserId){
  OrganizationMember owner=memberships.findByOrganizationIdAndUserId(organization,currentOwnerId).orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a member of this organization"));
  if(!"OWNER".equals(owner.getRole()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the organization owner can transfer ownership");
  if(currentOwnerId.equals(targetUserId))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Target member is already the organization owner");
  OrganizationMember target=memberships.findByOrganizationIdAndUserId(organization,targetUserId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Target member not found"));
  owner.changeRole("ADMIN");
  target.changeRole("OWNER");
 }
 private String slug(String value){String x=Normalizer.normalize(value,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);x=Pattern.compile("[^a-z0-9]+").matcher(x).replaceAll("-").replaceAll("(^-|-$)","");return x.isBlank()?"workspace":x;}
}
@Service
class AuthService {
 private final UserRepository users;private final OrganizationRepository orgs;private final MembershipRepository memberships;private final PasswordEncoder encoder;private final JwtService jwt;
 AuthService(UserRepository u,OrganizationRepository o,MembershipRepository m,PasswordEncoder e,JwtService j){users=u;orgs=o;memberships=m;encoder=e;jwt=j;}
 @Transactional Map<String,Object> register(String name,String email,String password,String orgName){
  String em=email.toLowerCase().trim();if(users.existsByEmailIgnoreCase(em))throw new ResponseStatusException(HttpStatus.CONFLICT,"Email already registered");
  if(password.length()<12)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must be at least 12 characters");
  AppUser user=users.save(new AppUser(name.trim(),em,encoder.encode(password)));
  String base=slug(orgName),candidate=base;int i=2;while(orgs.existsBySlug(candidate))candidate=base+"-"+i++;
  Organization org=orgs.save(new Organization(orgName.trim(),candidate));memberships.save(new OrganizationMember(org.getId(),user.getId(),"OWNER"));
  return response(user,List.of(Map.of("id",org.getId(),"name",org.getName(),"slug",org.getSlug(),"role","OWNER")));
 }
 Map<String,Object> login(String email,String password){
  AppUser u=users.findByEmailIgnoreCase(email.trim()).filter(x->encoder.matches(password,x.getPasswordHash())).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid email or password"));
  List<Map<String,Object>> os=memberships.findByUserId(u.getId()).stream().map(m->{Organization o=orgs.findById(m.getOrganizationId()).orElseThrow();return Map.<String,Object>of("id",o.getId(),"name",o.getName(),"slug",o.getSlug(),"role",m.getRole());}).toList();
  return response(u,os);
 }
 private Map<String,Object> response(AppUser u,List<Map<String,Object>> os){return Map.of("token",jwt.generate(u.getId()),"user",Map.of("id",u.getId(),"name",u.getName(),"email",u.getEmail()),"organizations",os);}
 private String slug(String s){String x=Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);x=Pattern.compile("[^a-z0-9]+").matcher(x).replaceAll("-").replaceAll("(^-|-$)","");return x.isBlank()?"workspace":x;}
}
@Service
class ProfileService {
 private final UserRepository users; private final PasswordEncoder encoder;
 ProfileService(UserRepository u,PasswordEncoder e){users=u;encoder=e;}
 @Transactional AppUser rename(UUID id,String name){AppUser user=users.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"User not found"));user.rename(name);return user;}
 @Transactional void changePassword(UUID id,String current,String next){AppUser user=users.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"User not found"));if(!encoder.matches(current,user.getPasswordHash()))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Current password is incorrect");user.changePassword(encoder.encode(next));}
}
@Service
class ProjectService {
 private final ProjectRepository repo;ProjectService(ProjectRepository r){repo=r;}
 List<Project> list(UUID org){return repo.findAllByOrganizationIdOrderByCreatedAtDesc(org);}
 Project get(UUID id,UUID org){return repo.findByIdAndOrganizationId(id,org).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found"));}
 Project create(UUID org,UUID user,String n,String d){return repo.save(new Project(org,n,d,user));}
 @Transactional Project update(UUID id,UUID org,String n,String d,String s){if(s!=null&&!List.of("ACTIVE","ARCHIVED").contains(s))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid status");Project p=get(id,org);p.update(n,d,s);return p;}
 void delete(UUID id,UUID org){repo.delete(get(id,org));}
}
@Service
class TaskService {
 private static final Set<String> ISSUE_TYPES = Set.of("TASK","BUG","STORY","EPIC","SUBTASK");
 private static final Set<String> TASK_STATUSES = Set.of("BACKLOG","TODO","IN_PROGRESS","IN_REVIEW","BLOCKED","DONE","CANCELLED");
 private final TaskRepository tasks;private final ProjectRepository projects;private final MembershipRepository memberships;
 private final UserRepository users;private final NotificationService notifications;private final SprintRepository sprints;private final ActivityLogRepository activities;
 TaskService(TaskRepository t,ProjectRepository p,MembershipRepository m,UserRepository u,NotificationService n,SprintRepository s,ActivityLogRepository a){
  tasks=t;projects=p;memberships=m;users=u;notifications=n;sprints=s;activities=a;
 }
 List<Task> list(UUID p,UUID o){requireProject(p,o);return tasks.findAllByProjectIdAndOrganizationIdOrderByCreatedAtDesc(p,o);}
 List<Task> assigned(UUID user,UUID organization){return tasks.findMyWork(organization,user);}
 @Transactional Task create(UUID p,UUID o,UUID u,String t,String d,String pr,LocalDate due,UUID assignee,String issueType,UUID parentId,UUID sprintId,Integer storyPoints,String status){
  Project proj=projects.findByIdAndOrganizationId(p,o).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found"));
  priority(pr);
  String type=validateIssueType(issueType==null?"TASK":issueType);
  if(status!=null&&!TASK_STATUSES.contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid task status");
  if(assignee!=null&&!memberships.existsByOrganizationIdAndUserId(o,assignee))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Assignee must be an organization member");
  validateParent(null,parentId,p,o);
  validateSprint(sprintId,p,o);
  validateStoryPoints(storyPoints);
  Task task=new Task(o,p,t,d,pr,due,u);
  task.setIssueKey(proj.allocateIssueKey());
  task.setIssueType(type);
  if(status!=null)task.update(null,null,status,null,null);
  if(parentId!=null)task.setParentId(parentId);
  if(sprintId!=null)task.setSprintId(sprintId);
  if(storyPoints!=null)task.setStoryPoints(storyPoints);
  if(assignee!=null)task.assign(assignee);
  Task saved=tasks.save(task);
  activities.save(new ActivityLog(o,p,saved.getId(),u,"TASK_CREATED","Created "+type.toLowerCase(Locale.ROOT)+" "+saved.getIssueKey()+" \""+saved.getTitle()+"\""));
  notifyAssignment(saved,proj.getName(),u,null,assignee);
  return saved;
 }
 @Transactional Task update(UUID id,UUID o,UUID actorId,String t,String d,String s,String p,LocalDate due,UUID assignee,Boolean clearAssignee,String issueType,UUID parentId,Boolean clearParent,UUID sprintId,Boolean clearSprint,Integer storyPoints,Integer position){
  Task x=tasks.findByIdAndOrganizationId(id,o).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found"));
  if(s!=null&&!TASK_STATUSES.contains(s))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid task status");
  priority(p);
  if(issueType!=null)validateIssueType(issueType);
  if(assignee!=null&&!memberships.existsByOrganizationIdAndUserId(o,assignee))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Assignee must be an organization member");
  if(parentId!=null)validateParent(x.getId(),parentId,x.getProjectId(),o);
  if(sprintId!=null)validateSprint(sprintId,x.getProjectId(),o);
  validateStoryPoints(storyPoints);
  String prevStatus=x.getStatus();
  String prevType=x.getIssueType();
  UUID prevAssignee=x.getAssigneeId();
  UUID prevSprint=x.getSprintId();
  x.update(t,d,s,p,due);
  if(issueType!=null)x.setIssueType(issueType);
  if(Boolean.TRUE.equals(clearParent))x.setParentId(null);
  else if(parentId!=null)x.setParentId(parentId);
  if(Boolean.TRUE.equals(clearSprint))x.setSprintId(null);
  else if(sprintId!=null)x.setSprintId(sprintId);
  if(storyPoints!=null)x.setStoryPoints(storyPoints);
  if(position!=null)x.setPosition(position);
  if(Boolean.TRUE.equals(clearAssignee)){
   x.assign(null);
  }else if(assignee!=null){
   x.assign(assignee);
  }
  if(s!=null&&!s.equals(prevStatus)){
   activities.save(new ActivityLog(o,x.getProjectId(),x.getId(),actorId,"STATUS_CHANGED","Moved from "+prevStatus+" to "+s));
   String issue=x.getIssueKey()==null?x.getTitle():x.getIssueKey();
   Set<UUID> recipients=new HashSet<>();
   if(x.getAssigneeId()!=null&&!x.getAssigneeId().equals(actorId))recipients.add(x.getAssigneeId());
   if(!x.getCreatedBy().equals(actorId))recipients.add(x.getCreatedBy());
   for(UUID recipient:recipients)notifications.notifyUser(o,recipient,"TASK_STATUS_CHANGED","Status changed: "+issue,"Work moved from "+prevStatus.replace('_',' ')+" to "+s.replace('_',' ')+".","/app/projects/"+x.getProjectId()+"/board",x.getId());
  }
  if(issueType!=null&&!issueType.equals(prevType))activities.save(new ActivityLog(o,x.getProjectId(),x.getId(),actorId,"TYPE_CHANGED","Changed type from "+prevType+" to "+issueType));
  if(!Objects.equals(prevSprint,x.getSprintId()))activities.save(new ActivityLog(o,x.getProjectId(),x.getId(),actorId,"SPRINT_CHANGED",x.getSprintId()==null?"Moved to backlog":"Assigned to sprint"));
  if(!Objects.equals(prevAssignee,x.getAssigneeId())){
   String previousName=prevAssignee==null?"Unassigned":users.findById(prevAssignee).map(AppUser::getName).orElse("Former member");
   String nextName=x.getAssigneeId()==null?"Unassigned":users.findById(x.getAssigneeId()).map(AppUser::getName).orElse("Member");
   activities.save(new ActivityLog(o,x.getProjectId(),x.getId(),actorId,"ASSIGNEE_CHANGED","Changed assignee from "+previousName+" to "+nextName));
   String projectName=projects.findByIdAndOrganizationId(x.getProjectId(),o).map(Project::getName).orElse("Project");
   notifyAssignment(x,projectName,actorId,prevAssignee,x.getAssigneeId());
  }
  return x;
 }
 @Transactional Task setAssignee(UUID id,UUID o,UUID actorId,UUID assignee){
  Task x=tasks.findByIdAndOrganizationId(id,o).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found"));
  if(assignee!=null&&!memberships.existsByOrganizationIdAndUserId(o,assignee))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Assignee must be an organization member");
  UUID prevAssignee=x.getAssigneeId();
  x.assign(assignee);
  if(!Objects.equals(prevAssignee,assignee)){
   String previousName=prevAssignee==null?"Unassigned":users.findById(prevAssignee).map(AppUser::getName).orElse("Former member");
   String nextName=assignee==null?"Unassigned":users.findById(assignee).map(AppUser::getName).orElse("Member");
   activities.save(new ActivityLog(o,x.getProjectId(),x.getId(),actorId,"ASSIGNEE_CHANGED","Changed assignee from "+previousName+" to "+nextName));
   String projectName=projects.findByIdAndOrganizationId(x.getProjectId(),o).map(Project::getName).orElse("Project");
   notifyAssignment(x,projectName,actorId,prevAssignee,assignee);
  }
  return x;
 }
 @Transactional void delete(UUID id,UUID o){
  Task x=tasks.findByIdAndOrganizationId(id,o).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found"));
  tasks.clearParent(o,id);
  tasks.delete(x);
 }
 private void notifyAssignment(Task task,String projectName,UUID actorId,UUID prevAssignee,UUID newAssignee){
  if(Objects.equals(newAssignee,prevAssignee))return;
  UUID recipient=newAssignee==null?prevAssignee:newAssignee;
  if(recipient==null||recipient.equals(actorId))return;
  String actorName=users.findById(actorId).map(AppUser::getName).orElse("A teammate");
  notifications.notifyUser(
    task.getOrganizationId(),
    recipient,
    newAssignee == null ? "TASK_UNASSIGNED" : prevAssignee == null ? "TASK_ASSIGNED" : "TASK_REASSIGNED",
    (newAssignee == null ? "Unassigned: " : prevAssignee == null ? "Assigned: " : "Reassigned: ")+task.getTitle(),
    newAssignee == null ? actorName+" removed your assignment from \""+task.getTitle()+"\" in "+projectName+"." : actorName+(prevAssignee == null ? " assigned you to \"" : " reassigned \"")+task.getTitle()+"\" in "+projectName+".",
    "/app/projects/"+task.getProjectId()+"/board",
    task.getId()
  );
 }
 private String validateIssueType(String type){
  if(!ISSUE_TYPES.contains(type))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid issue type");
  return type;
 }
 private void validateParent(UUID selfId,UUID parentId,UUID projectId,UUID orgId){
  if(parentId==null)return;
  if(selfId!=null&&selfId.equals(parentId))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A work item cannot be its own parent");
  Task parent=tasks.findByIdAndOrganizationId(parentId,orgId).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"Parent work item not found in organization"));
  if(!parent.getProjectId().equals(projectId))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Parent work item must belong to the same project");
 }
 private void validateSprint(UUID sprintId,UUID projectId,UUID orgId){
  if(sprintId==null)return;
  Sprint sprint=sprints.findByIdAndOrganizationId(sprintId,orgId).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"Sprint not found in organization"));
  if(!sprint.getProjectId().equals(projectId))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Sprint must belong to the same project");
 }
 private void validateStoryPoints(Integer pts){if(pts!=null&&(pts<0||pts>100))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Story points must be between 0 and 100");}
 private void requireProject(UUID p,UUID o){if(projects.findByIdAndOrganizationId(p,o).isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found");}
 private void priority(String p){if(p!=null&&!List.of("LOWEST","LOW","MEDIUM","HIGH","HIGHEST","CRITICAL","URGENT").contains(p))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid priority");}
}
