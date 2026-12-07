-- Additive tenant-safety constraints; existing rows are validated before activation.
CREATE UNIQUE INDEX IF NOT EXISTS uq_project_id_organization ON project(id, organization_id);
CREATE INDEX IF NOT EXISTS idx_task_org_assignee_due ON task(organization_id, assignee_id, due_date);
CREATE INDEX IF NOT EXISTS idx_membership_user_org ON organization_member(user_id, organization_id);

ALTER TABLE task
  ADD CONSTRAINT fk_task_project_same_organization
  FOREIGN KEY (project_id, organization_id)
  REFERENCES project(id, organization_id) NOT VALID;
ALTER TABLE task VALIDATE CONSTRAINT fk_task_project_same_organization;

ALTER TABLE organization_member
  ADD CONSTRAINT ck_organization_member_role
  CHECK (role IN ('OWNER','ADMIN','PROJECT_MANAGER','MEMBER','VIEWER')) NOT VALID;
ALTER TABLE organization_member VALIDATE CONSTRAINT ck_organization_member_role;

ALTER TABLE task
  ADD CONSTRAINT ck_task_status
  CHECK (status IN ('BACKLOG','TODO','IN_PROGRESS','IN_REVIEW','BLOCKED','DONE','CANCELLED')) NOT VALID;
ALTER TABLE task VALIDATE CONSTRAINT ck_task_status;

ALTER TABLE task
  ADD CONSTRAINT ck_task_priority
  CHECK (priority IN ('LOWEST','LOW','MEDIUM','HIGH','HIGHEST','CRITICAL','URGENT')) NOT VALID;
ALTER TABLE task VALIDATE CONSTRAINT ck_task_priority;
