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
 private final TaskRepository tasks;private final ProjectRepository projects;
 TaskService(TaskRepository t,ProjectRepository p){tasks=t;projects=p;}
 List<Task> list(UUID p,UUID o){requireProject(p,o);return tasks.findAllByProjectIdAndOrganizationIdOrderByCreatedAtDesc(p,o);}
 Task create(UUID p,UUID o,UUID u,String t,String d,String pr,LocalDate due){requireProject(p,o);priority(pr);return tasks.save(new Task(o,p,t,d,pr,due,u));}
 @Transactional Task update(UUID id,UUID o,String t,String d,String s,String p,LocalDate due){Task x=tasks.findByIdAndOrganizationId(id,o).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found"));if(s!=null&&!List.of("TODO","IN_PROGRESS","IN_REVIEW","DONE").contains(s))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid task status");priority(p);x.update(t,d,s,p,due);return x;}
 void delete(UUID id,UUID o){tasks.delete(tasks.findByIdAndOrganizationId(id,o).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found")));}
 private void requireProject(UUID p,UUID o){if(projects.findByIdAndOrganizationId(p,o).isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found");}
 private void priority(String p){if(p!=null&&!List.of("LOW","MEDIUM","HIGH","URGENT").contains(p))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid priority");}
}
