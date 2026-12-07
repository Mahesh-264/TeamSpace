package com.teamspace;
import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity @Table(name="app_user")
class AppUser {
 @Id UUID id; @Column(nullable=false,length=120) String name;
 @Column(nullable=false,unique=true) String email;
 @Column(name="password_hash",nullable=false) String passwordHash;
 @Column(name="created_at",nullable=false) Instant createdAt;
 protected AppUser(){}
 AppUser(String n,String e,String p){id=UUID.randomUUID();name=n;email=e.toLowerCase().trim();passwordHash=p;createdAt=Instant.now();}
 UUID getId(){return id;} String getName(){return name;} String getEmail(){return email;} String getPasswordHash(){return passwordHash;}
 void rename(String n){name=n.trim();} void changePassword(String hash){passwordHash=hash;}
}
@Entity @Table(name="organization")
class Organization {
 @Id UUID id; @Column(nullable=false,length=160) String name;
 @Column(nullable=false,unique=true,length=180) String slug;
 @Column(name="created_at",nullable=false) Instant createdAt;
 protected Organization(){}
 Organization(String n,String s){id=UUID.randomUUID();name=n;slug=s;createdAt=Instant.now();}
 UUID getId(){return id;} String getName(){return name;} String getSlug(){return slug;} Instant getCreatedAt(){return createdAt;}
 void rename(String n){name=n;}
}
@Entity @Table(name="organization_member")
class OrganizationMember {
 @Id UUID id; @Column(name="organization_id",nullable=false) UUID organizationId;
 @Column(name="user_id",nullable=false) UUID userId; @Column(nullable=false,length=30) String role;
 @Column(name="joined_at",nullable=false) Instant joinedAt;
 protected OrganizationMember(){}
 OrganizationMember(UUID o,UUID u,String r){id=UUID.randomUUID();organizationId=o;userId=u;role=r;joinedAt=Instant.now();}
 UUID getOrganizationId(){return organizationId;} UUID getUserId(){return userId;} String getRole(){return role;}
 Instant getJoinedAt(){return joinedAt;}
 void changeRole(String next){role=next;}
}
@Entity @Table(name="project")
class Project {
 @Id UUID id; @Column(name="organization_id",nullable=false) UUID organizationId;
 @Column(nullable=false,length=160) String name; @Column(length=2000) String description;
 @Column(nullable=false,length=30) String status; @Column(name="created_by",nullable=false) UUID createdBy;
 @Column(name="project_key",length=16) String projectKey;
 @Column(name="next_issue_number",nullable=false) int nextIssueNumber=1;
 @Column(name="created_at",nullable=false) Instant createdAt; @Column(name="updated_at",nullable=false) Instant updatedAt;
 protected Project(){}
 Project(UUID o,String n,String d,UUID u){id=UUID.randomUUID();organizationId=o;name=n;description=d;createdBy=u;status="ACTIVE";projectKey=deriveKey(n);nextIssueNumber=1;createdAt=Instant.now();updatedAt=createdAt;}
 void update(String n,String d,String s){if(n!=null)name=n;if(d!=null)description=d;if(s!=null)status=s;updatedAt=Instant.now();}
 String allocateIssueKey(){String k=(projectKey==null||projectKey.isBlank())?"PRJ":projectKey;int num=Math.max(1,nextIssueNumber);nextIssueNumber=num+1;return k+"-"+num;}
 private static String deriveKey(String name){String cleaned=(name==null?"":name).replaceAll("[^A-Za-z0-9]","").toUpperCase(java.util.Locale.ROOT);if(cleaned.isEmpty())return "PRJ";return cleaned.length()>4?cleaned.substring(0,4):cleaned;}
 UUID getId(){return id;} UUID getOrganizationId(){return organizationId;} String getName(){return name;} String getDescription(){return description;} String getStatus(){return status;} String getProjectKey(){return projectKey;} Instant getCreatedAt(){return createdAt;}
}
@Entity @Table(name="task")
class Task {
 @Id UUID id; @Column(name="organization_id",nullable=false) UUID organizationId;
 @Column(name="project_id",nullable=false) UUID projectId; @Column(nullable=false,length=200) String title;
 @Column(length=3000) String description; @Column(nullable=false,length=30) String status;
 @Column(nullable=false,length=30) String priority; @Column(name="due_date") LocalDate dueDate;
 @Column(name="assignee_id") UUID assigneeId; @Column(name="created_by",nullable=false) UUID createdBy;
 @Column(name="issue_key",length=32) String issueKey;
 @Column(name="issue_type",nullable=false,length=20) String issueType="TASK";
 @Column(name="parent_id") UUID parentId;
 @Column(name="sprint_id") UUID sprintId;
 @Column(name="story_points") Integer storyPoints;
 @Column(nullable=false) int position=0;
 @Column(name="created_at",nullable=false) Instant createdAt; @Column(name="updated_at",nullable=false) Instant updatedAt;
 protected Task(){}
 Task(UUID o,UUID p,String t,String d,String pr,LocalDate due,UUID u){id=UUID.randomUUID();organizationId=o;projectId=p;title=t;description=d;priority=pr==null?"MEDIUM":pr;dueDate=due;createdBy=u;status="TODO";issueType="TASK";createdAt=Instant.now();updatedAt=createdAt;}
 void update(String t,String d,String s,String p,LocalDate due){if(t!=null)title=t;if(d!=null)description=d;if(s!=null)status=s;if(p!=null)priority=p;if(due!=null)dueDate=due;updatedAt=Instant.now();}
 UUID getId(){return id;} UUID getProjectId(){return projectId;} String getTitle(){return title;} String getDescription(){return description;} String getStatus(){return status;} String getPriority(){return priority;} LocalDate getDueDate(){return dueDate;}
 UUID getOrganizationId(){return organizationId;} UUID getAssigneeId(){return assigneeId;} UUID getCreatedBy(){return createdBy;}
 String getIssueKey(){return issueKey;} String getIssueType(){return issueType;} UUID getParentId(){return parentId;} UUID getSprintId(){return sprintId;} Integer getStoryPoints(){return storyPoints;} int getPosition(){return position;}
 Instant getCreatedAt(){return createdAt;} Instant getUpdatedAt(){return updatedAt;}
 void assign(UUID user){assigneeId=user;updatedAt=Instant.now();}
 void setIssueKey(String k){issueKey=k;}
 void setIssueType(String type){if(type!=null){issueType=type;updatedAt=Instant.now();}}
 void setParentId(UUID parent){parentId=parent;updatedAt=Instant.now();}
 void setSprintId(UUID sprint){sprintId=sprint;updatedAt=Instant.now();}
 void setStoryPoints(Integer pts){storyPoints=pts;updatedAt=Instant.now();}
 void setPosition(int pos){position=pos;updatedAt=Instant.now();}
}
