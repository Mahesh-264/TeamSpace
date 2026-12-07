export type Org = { id: string; name: string; slug?: string; role: string };
export type Project = { id: string; name: string; description: string; status: string };
export type Task = {
  id: string;
  projectId?: string;
  projectName?: string;
  issueKey?: string;
  title: string;
  description: string;
  status: string;
  priority: string;
  dueDate: string;
  assigneeId?: string | null;
  assigneeName?: string | null;
  assigneeEmail?: string | null;
  reporterId?: string | null;
  reporterName?: string | null;
  reporterEmail?: string | null;
  createdAt?: string;
  updatedAt?: string;
};
export type NotificationItem = {
  id: string;
  type: string;
  title: string;
  body: string;
  link?: string | null;
  entityId?: string | null;
  read: boolean;
  createdAt: string;
  readAt?: string | null;
};
export type User = { id: string; name: string; email: string };
export type Member = {
  userId: string;
  name: string;
  email: string;
  role: string;
  joinedAt: string;
};
export type OrgDetails = {
  id: string;
  name: string;
  slug: string;
  createdAt: string;
  currentUserRole: string;
  memberCount: number;
};
export type Invitation = {
  id: string;
  email: string;
  role: string;
  status: "PENDING" | "ACCEPTED" | "REVOKED" | "EXPIRED";
  invitedByName: string;
  createdAt: string;
  expiresAt: string;
  acceptedAt?: string | null;
  revokedAt?: string | null;
  lastSentAt?: string | null;
  deliveryStatus?: "SENT" | "NOT_CONFIGURED" | "FAILED";
  deliveryMessage?: string;
};
export type InvitationPreview = {
  organizationName: string;
  email: string;
  role: string;
  status: string;
  expiresAt: string;
  valid: boolean;
  userExists?: boolean;
};

export function extractError(err: any, fallback: string): string {
  return err?.response?.data?.message || err?.response?.data?.error || fallback;
}

export function formatDate(value?: string | null): string {
  if (!value) return "—";
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return value;
  return d.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" });
}
