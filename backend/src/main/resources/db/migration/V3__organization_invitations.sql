CREATE TABLE organization_invitation (
  id UUID PRIMARY KEY,
  organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  email VARCHAR(255) NOT NULL,
  role VARCHAR(30) NOT NULL CHECK (role IN ('ADMIN','PROJECT_MANAGER','MEMBER','VIEWER')),
  token_hash VARCHAR(64) NOT NULL UNIQUE,
  status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING','ACCEPTED','REVOKED','EXPIRED')),
  invited_by UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  expires_at TIMESTAMPTZ NOT NULL,
  accepted_at TIMESTAMPTZ,
  accepted_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
  revoked_at TIMESTAMPTZ,
  last_sent_at TIMESTAMPTZ
);

CREATE INDEX idx_invitation_org_status ON organization_invitation(organization_id, status, created_at DESC);
CREATE UNIQUE INDEX uq_pending_invitation_org_email
  ON organization_invitation(organization_id, LOWER(email))
  WHERE status = 'PENDING';

