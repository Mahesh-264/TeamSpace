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
}
@Entity @Table(name="organization")
class Organization {
 @Id UUID id; @Column(nullable=false,length=160) String name;
 @Column(nullable=false,unique=true,length=180) String slug;
 @Column(name="created_at",nullable=false) Instant createdAt;
 protected Organization(){}
 Organization(String n,String s){id=UUID.randomUUID();name=n;slug=s;createdAt=Instant.now();}
 UUID getId(){return id;} String getName(){return name;} String getSlug(){return slug;}
}
@Entity @Table(name="organization_member")
class OrganizationMember {
 @Id UUID id; @Column(name="organization_id",nullable=false) UUID organizationId;
 @Column(name="user_id",nullable=false) UUID userId; @Column(nullable=false,length=30) String role;
 @Column(name="joined_at",nullable=false) Instant joinedAt;
 protected OrganizationMember(){}
 OrganizationMember(UUID o,UUID u,String r){id=UUID.randomUUID();organizationId=o;userId=u;role=r;joinedAt=Instant.now();}
 UUID getOrganizationId(){return organizationId;} UUID getUserId(){return userId;} String getRole(){return role;}
}
@Entity @Table(name="project")
class Project {
 @Id UUID id; @Column(name="organization_id",nullable=false) UUID organizationId;
 @Column(nullable=false,length=160) String name; @Column(length=2000) String description;
 @Column(nullable=false,length=30) String status; @Column(name="created_by",nullable=false) UUID createdBy;
 @Column(name="created_at",nullable=false) Instant createdAt; @Column(name="updated_at",nullable=false) Instant updatedAt;
 protected Project(){}
 Project(UUID o,String n,String d,UUID u){id=UUID.randomUUID();organizationId=o;name=n;description=d;createdBy=u;status="ACTIVE";createdAt=Instant.now();updatedAt=createdAt;}
 void update(String n,String d,String s){if(n!=null)name=n;if(d!=null)description=d;if(s!=null)status=s;updatedAt=Instant.now();}
 UUID getId(){return id;} String getName(){return name;} String getDescription(){return description;} String getStatus(){return status;} Instant getCreatedAt(){return createdAt;}
}
@Entity @Table(name="task")
class Task {
 @Id UUID id; @Column(name="organization_id",nullable=false) UUID organizationId;
 @Column(name="project_id",nullable=false) UUID projectId; @Column(nullable=false,length=200) String title;
 @Column(length=3000) String description; @Column(nullable=false,length=30) String status;
 @Column(nullable=false,length=30) String priority; @Column(name="due_date") LocalDate dueDate;
 @Column(name="assignee_id") UUID assigneeId; @Column(name="created_by",nullable=false) UUID createdBy;
 @Column(name="created_at",nullable=false) Instant createdAt; @Column(name="updated_at",nullable=false) Instant updatedAt;
 protected Task(){}
 Task(UUID o,UUID p,String t,String d,String pr,LocalDate due,UUID u){id=UUID.randomUUID();organizationId=o;projectId=p;title=t;description=d;priority=pr==null?"MEDIUM":pr;dueDate=due;createdBy=u;status="TODO";createdAt=Instant.now();updatedAt=createdAt;}
 void update(String t,String d,String s,String p,LocalDate due){if(t!=null)title=t;if(d!=null)description=d;if(s!=null)status=s;if(p!=null)priority=p;if(due!=null)dueDate=due;updatedAt=Instant.now();}
 UUID getId(){return id;} UUID getProjectId(){return projectId;} String getTitle(){return title;} String getDescription(){return description;} String getStatus(){return status;} String getPriority(){return priority;} LocalDate getDueDate(){return dueDate;}
}
