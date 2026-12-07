-- Phase 4: Work management (issue types, epics/subtasks, sprints, comments, activity log, attachments)

ALTER TABLE project ADD COLUMN IF NOT EXISTS project_key VARCHAR(16);
ALTER TABLE project ADD COLUMN IF NOT EXISTS next_issue_number INT NOT NULL DEFAULT 1;

UPDATE project
SET project_key = UPPER(COALESCE(NULLIF(LEFT(REGEXP_REPLACE(name, '[^A-Za-z0-9]', '', 'g'), 4), ''), 'PRJ'))
WHERE project_key IS NULL;

CREATE TABLE sprint (
  id UUID PRIMARY KEY,
  organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  project_id UUID NOT NULL,
  name VARCHAR(120) NOT NULL,
  goal VARCHAR(1000),
  status VARCHAR(20) NOT NULL DEFAULT 'PLANNED' CHECK (status IN ('PLANNED','ACTIVE','COMPLETED')),
  start_date DATE,
  end_date DATE,
  created_by UUID NOT NULL REFERENCES app_user(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  completed_at TIMESTAMPTZ,
  CONSTRAINT fk_sprint_project_same_organization FOREIGN KEY (project_id, organization_id) REFERENCES project(id, organization_id) ON DELETE CASCADE
);

CREATE INDEX idx_sprint_org_project ON sprint(organization_id, project_id, created_at DESC);

ALTER TABLE task ADD COLUMN IF NOT EXISTS issue_key VARCHAR(32);
ALTER TABLE task ADD COLUMN IF NOT EXISTS issue_type VARCHAR(20) NOT NULL DEFAULT 'TASK';
ALTER TABLE task ADD COLUMN IF NOT EXISTS parent_id UUID REFERENCES task(id) ON DELETE SET NULL;
ALTER TABLE task ADD COLUMN IF NOT EXISTS sprint_id UUID REFERENCES sprint(id) ON DELETE SET NULL;
ALTER TABLE task ADD COLUMN IF NOT EXISTS story_points INT;
ALTER TABLE task ADD COLUMN IF NOT EXISTS position INT NOT NULL DEFAULT 0;

ALTER TABLE task
  ADD CONSTRAINT ck_task_issue_type
  CHECK (issue_type IN ('TASK','BUG','STORY','EPIC','SUBTASK')) NOT VALID;
ALTER TABLE task VALIDATE CONSTRAINT ck_task_issue_type;

CREATE INDEX IF NOT EXISTS idx_task_org_project_sprint ON task(organization_id, project_id, sprint_id);
CREATE INDEX IF NOT EXISTS idx_task_org_parent ON task(organization_id, parent_id);

CREATE TABLE task_comment (
  id UUID PRIMARY KEY,
  organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  task_id UUID NOT NULL REFERENCES task(id) ON DELETE CASCADE,
  author_id UUID NOT NULL REFERENCES app_user(id),
  body VARCHAR(4000) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_task_comment_org_task ON task_comment(organization_id, task_id, created_at ASC);

CREATE TABLE activity_log (
  id UUID PRIMARY KEY,
  organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  project_id UUID NOT NULL,
  task_id UUID REFERENCES task(id) ON DELETE CASCADE,
  actor_id UUID NOT NULL REFERENCES app_user(id),
  action VARCHAR(50) NOT NULL,
  details VARCHAR(1000) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_activity_org_task ON activity_log(organization_id, task_id, created_at DESC);
CREATE INDEX idx_activity_org_project ON activity_log(organization_id, project_id, created_at DESC);

CREATE TABLE task_attachment (
  id UUID PRIMARY KEY,
  organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  task_id UUID NOT NULL REFERENCES task(id) ON DELETE CASCADE,
  uploaded_by UUID NOT NULL REFERENCES app_user(id),
  file_name VARCHAR(255) NOT NULL,
  content_type VARCHAR(150) NOT NULL,
  size_bytes BIGINT NOT NULL,
  data BYTEA NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_task_attachment_org_task ON task_attachment(organization_id, task_id, created_at DESC);

