import { FormEvent, useEffect, useMemo, useState } from "react";
import { Crown, Info, LogOut, MailPlus, RefreshCw, Search, Shield, Trash2, Users, X, Ban } from "lucide-react";
import { api } from "../api";
import { Invitation, Member, OrgDetails, User, extractError, formatDate } from "../types";
import { Modal, PageHeading, RoleBadge, Stat } from "../components/Ui";

const ALL_ROLES = ["OWNER", "ADMIN", "PROJECT_MANAGER", "MEMBER", "VIEWER"] as const;
const ASSIGNABLE_BY_OWNER = ["ADMIN", "PROJECT_MANAGER", "MEMBER", "VIEWER"] as const;
const ASSIGNABLE_BY_ADMIN = ["PROJECT_MANAGER", "MEMBER", "VIEWER"] as const;

const ROLE_DESCRIPTIONS: Record<string, string> = {
  OWNER: "Full workspace control, ownership transfer, and can manage all roles including admins.",
  ADMIN: "Manage workspace settings, invitations, projects, and non-admin members.",
  PROJECT_MANAGER: "Create/edit projects and manage work items across the organization.",
  MEMBER: "Create, update, and collaborate on tasks and work items.",
  VIEWER: "Read-only access to projects, boards, and member directory.",
};

export function TeamPage({
  user,
  currentRole,
  onLeftOrganization,
}: {
  user: User;
  currentRole: string;
  onLeftOrganization: () => Promise<void>;
}) {
  const [members, setMembers] = useState<Member[]>([]);
  const [invitations, setInvitations] = useState<Invitation[]>([]);
  const [orgDetails, setOrgDetails] = useState<OrgDetails | null>(null);
  const [query, setQuery] = useState("");
  const [roleFilter, setRoleFilter] = useState("");
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [notice, setNotice] = useState("");
  const [showRolesGuide, setShowRolesGuide] = useState(false);

  const [inviteOpen, setInviteOpen] = useState(false);
  const [inviteEmail, setInviteEmail] = useState("");
  const [inviteRole, setInviteRole] = useState("MEMBER");
  const [removeTarget, setRemoveTarget] = useState<Member | null>(null);
  const [transferTarget, setTransferTarget] = useState<Member | null>(null);
  const [confirmLeave, setConfirmLeave] = useState(false);

  const effectiveRole = orgDetails?.currentUserRole || currentRole;
  const isOwner = effectiveRole === "OWNER";
  const isAdmin = effectiveRole === "ADMIN";
  const canManageAny = isOwner || isAdmin;

  async function load() {
    setLoading(true);
    try {
      const [mRes, oRes] = await Promise.all([
        api.get("/api/organizations/members"),
        api.get("/api/organizations/current"),
      ]);
      setMembers(mRes.data);
      setOrgDetails(oRes.data);
      const role = oRes.data?.currentUserRole || currentRole;
      if (role === "OWNER" || role === "ADMIN") {
        const invRes = await api.get("/api/organizations/invitations");
        setInvitations(invRes.data);
      } else {
        setInvitations([]);
      }
      setError("");
    } catch (err: any) {
      setError(extractError(err, "Could not load organization members."));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    load();
  }, []);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return members.filter((m) => {
      if (roleFilter && m.role !== roleFilter) return false;
      if (!q) return true;
      return m.name.toLowerCase().includes(q) || m.email.toLowerCase().includes(q);
    });
  }, [members, query, roleFilter]);

  const counts = useMemo(() => {
    const admins = members.filter((m) => m.role === "OWNER" || m.role === "ADMIN").length;
    const builders = members.filter((m) => m.role === "PROJECT_MANAGER" || m.role === "MEMBER").length;
    const pendingInvites = invitations.filter((i) => i.status === "PENDING").length;
    return { total: members.length, admins, builders, pendingInvites };
  }, [members, invitations]);

  function canEditRole(target: Member): boolean {
    if (target.role === "OWNER" || target.userId === user.id) return false;
    if (isOwner) return true;
    if (isAdmin) return target.role !== "ADMIN";
    return false;
  }

  function canRemoveMember(target: Member): boolean {
    if (target.role === "OWNER" || target.userId === user.id) return false;
    if (isOwner) return true;
    if (isAdmin) return target.role !== "ADMIN";
    return false;
  }

  async function sendInvite(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusyId("invite");
    setError("");
    setSuccess("");
    setNotice("");
    try {
      const r = await api.post("/api/organizations/invitations", { email: inviteEmail, role: inviteRole });
      setInviteOpen(false);
      setInviteEmail("");
      setInviteRole("MEMBER");
      if (r.data.deliveryStatus === "SENT") {
        setSuccess(`Invitation sent via email to ${r.data.email}.`);
      } else if (r.data.deliveryStatus === "NOT_CONFIGURED") {
        setNotice(`Invitation created for ${r.data.email}, but SMTP delivery is disabled (MAIL_ENABLED=false) so no email was sent.`);
      } else {
        setError(r.data.deliveryMessage || `Invitation created for ${r.data.email}, but email delivery failed.`);
      }
      await load();
    } catch (err: any) {
      setError(extractError(err, "Could not create invitation."));
    } finally {
      setBusyId(null);
    }
  }

  async function resendInvite(inv: Invitation) {
    setBusyId(inv.id);
    setError("");
    setSuccess("");
    setNotice("");
    try {
      const r = await api.post(`/api/organizations/invitations/${inv.id}/resend`);
      if (r.data.deliveryStatus === "SENT") {
        setSuccess(`Resent invitation email to ${inv.email}.`);
      } else if (r.data.deliveryStatus === "NOT_CONFIGURED") {
        setNotice(`Refreshed invitation token for ${inv.email}, but SMTP delivery is disabled (MAIL_ENABLED=false) so no email was sent.`);
      } else {
        setError(r.data.deliveryMessage || `Invitation refreshed for ${inv.email}, but email delivery failed.`);
      }
      await load();
    } catch (err: any) {
      setError(extractError(err, "Could not resend invitation."));
    } finally {
      setBusyId(null);
    }
  }

  async function revokeInvite(inv: Invitation) {
    setBusyId(inv.id);
    setError("");
    setSuccess("");
    setNotice("");
    try {
      await api.delete(`/api/organizations/invitations/${inv.id}`);
      setSuccess(`Revoked invitation for ${inv.email}.`);
      await load();
    } catch (err: any) {
      setError(extractError(err, "Could not revoke invitation."));
    } finally {
      setBusyId(null);
    }
  }

  async function updateRole(target: Member, nextRole: string) {
    setBusyId(target.userId);
    setError("");
    setSuccess("");
    try {
      await api.patch(`/api/organizations/members/${target.userId}/role`, { role: nextRole });
      setSuccess(`Updated ${target.name}'s role to ${nextRole.replace(/_/g, " ")}.`);
      await load();
    } catch (err: any) {
      setError(extractError(err, "Member role update failed."));
    } finally {
      setBusyId(null);
    }
  }

  async function confirmRemoveMember() {
    if (!removeTarget) return;
    setBusyId(removeTarget.userId);
    setError("");
    setSuccess("");
    try {
      await api.delete(`/api/organizations/members/${removeTarget.userId}`);
      setSuccess(`Removed ${removeTarget.name} from the organization.`);
      setRemoveTarget(null);
      await load();
    } catch (err: any) {
      setError(extractError(err, "Member removal failed."));
    } finally {
      setBusyId(null);
    }
  }

  async function confirmTransferOwnership() {
    if (!transferTarget) return;
    setBusyId(transferTarget.userId);
    setError("");
    setSuccess("");
    try {
      await api.post("/api/organizations/transfer-ownership", { targetUserId: transferTarget.userId });
      setSuccess(`Transferred organization ownership to ${transferTarget.name}.`);
      setTransferTarget(null);
      await onLeftOrganization();
      await load();
    } catch (err: any) {
      setError(extractError(err, "Ownership transfer failed."));
    } finally {
      setBusyId(null);
    }
  }

  async function leaveOrganization() {
    setBusyId(user.id);
    setError("");
    try {
      await api.delete("/api/organizations/members/me");
      setConfirmLeave(false);
      await onLeftOrganization();
    } catch (err: any) {
      setError(extractError(err, "Could not leave this organization."));
    } finally {
      setBusyId(null);
    }
  }

  const assignableRoles = isOwner ? ASSIGNABLE_BY_OWNER : ASSIGNABLE_BY_ADMIN;

  return (
    <>
      <PageHeading
        title="Team members"
        subtitle={
          orgDetails
            ? `People and roles in ${orgDetails.name} · Your role: ${effectiveRole.replace(/_/g, " ")}`
            : "People and roles in the selected organization."
        }
        action={
          <div className="actions">
            <button type="button" className="secondary" onClick={() => setShowRolesGuide((v) => !v)}>
              <Info size={15} /> {showRolesGuide ? "Hide role guide" : "Role permissions"}
            </button>
            {!isOwner && (
              <button type="button" className="secondary" onClick={() => setConfirmLeave(true)}>
                <LogOut size={15} /> Leave workspace
              </button>
            )}
            {canManageAny && (
              <button type="button" className="primary" onClick={() => setInviteOpen(true)}>
                <MailPlus size={15} /> Invite member
              </button>
            )}
          </div>
        }
      />

      {error && (
        <div className="error" role="alert">
          <span>{error}</span>
          <button type="button" className="icon" onClick={() => setError("")} aria-label="Dismiss error">
            <X size={14} />
          </button>
        </div>
      )}
      {notice && (
        <div className="error" style={{ background: "#fff8e6", borderColor: "#f3d89b", color: "#8a5a00" }} role="status">
          <span>{notice}</span>
          <button type="button" className="icon" onClick={() => setNotice("")} aria-label="Dismiss notice">
            <X size={14} />
          </button>
        </div>
      )}
      {success && <div className="success" role="status">{success}</div>}

      <div className="stats">
        <Stat title="Total members" value={counts.total} note="Active workspace access" />
        <Stat title="Owners & Admins" value={counts.admins} note="Workspace governance" />
        <Stat title="PMs & Members" value={counts.builders} note="Project & task contributors" />
        <Stat
          title="Pending invitations"
          value={canManageAny ? counts.pendingInvites : "—"}
          note={canManageAny ? "Awaiting acceptance" : "Managed by admins"}
        />
      </div>

      {showRolesGuide && (
        <div className="panel" style={{ marginBottom: 16, minHeight: "auto", padding: 18 }}>
          <div style={{ display: "flex", alignItems: "center", gap: 8, marginBottom: 10 }}>
            <Shield size={16} />
            <strong style={{ fontSize: 13 }}>Organization Role Permissions</strong>
          </div>
          <div style={{ display: "grid", gap: 8 }}>
            {ALL_ROLES.map((r) => (
              <div key={r} style={{ display: "flex", alignItems: "center", gap: 10, fontSize: 11 }}>
                <RoleBadge role={r} />
                <span style={{ color: "var(--muted)" }}>{ROLE_DESCRIPTIONS[r]}</span>
              </div>
            ))}
          </div>
        </div>
      )}

      <div className="panel">
        <div className="panelhead" style={{ gap: 12, flexWrap: "wrap" }}>
          <div>
            <h2>Member directory</h2>
            <p>
              Showing {filtered.length} of {members.length} member{members.length === 1 ? "" : "s"}
            </p>
          </div>
          <div className="actions" style={{ flexWrap: "wrap" }}>
            <label className="search" aria-label="Search members">
              <Search size={14} />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search name or email…"
                style={{ border: 0, background: "transparent", outline: "none", fontSize: 11, color: "var(--text)" }}
              />
            </label>
            <select
              aria-label="Filter by role"
              value={roleFilter}
              onChange={(e) => setRoleFilter(e.target.value)}
              className="control-select"
            >
              <option value="">All roles</option>
              {ALL_ROLES.map((r) => (
                <option key={r} value={r}>
                  {r.replace(/_/g, " ")}
                </option>
              ))}
            </select>
          </div>
        </div>

        {loading ? (
          <div className="empty"><p>Loading members…</p></div>
        ) : filtered.length === 0 ? (
          <div className="empty">
            <Users size={24} style={{ marginBottom: 8, opacity: 0.6 }} />
            <h2>{members.length === 0 ? "No members yet" : "No matching members"}</h2>
            <p>
              {members.length === 0
                ? "Members in this organization will appear here."
                : "Try clearing your search or role filter."}
            </p>
          </div>
        ) : (
          <div className="projectlist">
            {filtered.map((m) => {
              const isSelf = m.userId === user.id;
              const editable = canEditRole(m);
              const removable = canRemoveMember(m);
              const busy = busyId === m.userId;

              return (
                <div className="projectrow" key={m.userId} style={{ cursor: "default" }}>
                  <span className="avatar">{m.name?.[0]?.toUpperCase() || "?"}</span>
                  <span className="projectinfo">
                    <b>
                      {m.name} {isSelf && <span style={{ color: "var(--accent)", fontWeight: 600 }}>(You)</span>}
                    </b>
                    <small>
                      {m.email} · Joined {formatDate(m.joinedAt)}
                    </small>
                  </span>

                  <RoleBadge role={m.role} />

                  {canManageAny && editable && (
                    <select
                      aria-label={`Role for ${m.name}`}
                      value={m.role}
                      disabled={busy}
                      onChange={(e) => updateRole(m, e.target.value)}
                      className="control-select"
                    >
                      {assignableRoles.map((r) => (
                        <option key={r} value={r}>
                          {r.replace(/_/g, " ")}
                        </option>
                      ))}
                    </select>
                  )}

                  {isOwner && !isSelf && m.role !== "OWNER" && (
                    <button
                      type="button"
                      className="secondary"
                      disabled={busy}
                      onClick={() => setTransferTarget(m)}
                      title="Transfer organization ownership"
                    >
                      <Crown size={14} /> Make owner
                    </button>
                  )}

                  {removable && (
                    <button
                      type="button"
                      className="secondary"
                      disabled={busy}
                      onClick={() => setRemoveTarget(m)}
                    >
                      <Trash2 size={14} /> Remove
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

      {canManageAny && (
        <div className="panel" style={{ marginTop: 18 }}>
          <div className="panelhead">
            <div>
              <h2>Invitations</h2>
              <p>Pending, accepted, expired, and revoked invitations for this organization</p>
            </div>
            <button type="button" className="secondary" onClick={() => setInviteOpen(true)}>
              <MailPlus size={14} /> Send invite
            </button>
          </div>
          {invitations.length === 0 ? (
            <div className="empty">
              <h2>No invitations sent</h2>
              <p>Invite teammates by email so they can join this organization with their assigned role.</p>
            </div>
          ) : (
            <div className="projectlist">
              {invitations.map((inv) => {
                const busy = busyId === inv.id;
                const canResend = (inv.status === "PENDING" || inv.status === "EXPIRED") && (isOwner || inv.role !== "ADMIN");
                const canRevoke = inv.status === "PENDING" && (isOwner || inv.role !== "ADMIN");
                return (
                  <div className="projectrow" key={inv.id} style={{ cursor: "default", flexWrap: "wrap" }}>
                    <span className="projectinfo">
                      <b>{inv.email}</b>
                      <small>
                        Invited by {inv.invitedByName} · Expires {formatDate(inv.expiresAt)}
                        {inv.lastSentAt ? ` · Sent ${formatDate(inv.lastSentAt)}` : ""}
                      </small>
                    </span>
                    <RoleBadge role={inv.role} />
                    <span className="pill pill-viewer">{inv.status}</span>
                    {canResend && (
                      <button type="button" className="secondary" disabled={busy} onClick={() => resendInvite(inv)}>
                        <RefreshCw size={13} /> Resend
                      </button>
                    )}
                    {canRevoke && (
                      <button type="button" className="secondary" disabled={busy} onClick={() => revokeInvite(inv)}>
                        <Ban size={13} /> Revoke
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {inviteOpen && (
        <Modal title="Invite team member" close={() => setInviteOpen(false)} submit={sendInvite}>
          <label>
            Email address
            <input
              type="email"
              required
              maxLength={255}
              value={inviteEmail}
              onChange={(e) => setInviteEmail(e.target.value)}
              placeholder="teammate@company.com"
            />
          </label>
          <label>
            Role
            <select value={inviteRole} onChange={(e) => setInviteRole(e.target.value)}>
              {assignableRoles.map((r) => (
                <option key={r} value={r}>
                  {r.replace(/_/g, " ")}
                </option>
              ))}
            </select>
          </label>
          <button className="primary full" disabled={busyId === "invite"}>
            {busyId === "invite" ? "Sending…" : "Send invitation"}
          </button>
        </Modal>
      )}

      {removeTarget && (
        <div className="backdrop" onClick={() => setRemoveTarget(null)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modalhead">
              <h2>Remove member?</h2>
              <button type="button" className="icon" onClick={() => setRemoveTarget(null)} aria-label="Close">
                <X size={17} />
              </button>
            </div>
            <p style={{ fontSize: 12, color: "var(--muted)", margin: 0 }}>
              Remove <strong>{removeTarget.name}</strong> ({removeTarget.email}) from this organization? Their
              assigned tasks in this workspace will be unassigned immediately.
            </p>
            <div className="actions" style={{ justifyContent: "flex-end" }}>
              <button type="button" className="secondary" onClick={() => setRemoveTarget(null)}>
                Cancel
              </button>
              <button
                type="button"
                className="primary"
                disabled={busyId === removeTarget.userId}
                onClick={confirmRemoveMember}
              >
                Remove member
              </button>
            </div>
          </div>
        </div>
      )}

      {transferTarget && (
        <div className="backdrop" onClick={() => setTransferTarget(null)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modalhead">
              <h2>Transfer ownership?</h2>
              <button type="button" className="icon" onClick={() => setTransferTarget(null)} aria-label="Close">
                <X size={17} />
              </button>
            </div>
            <p style={{ fontSize: 12, color: "var(--muted)", margin: 0 }}>
              Transfer workspace ownership to <strong>{transferTarget.name}</strong>? Your role will become{" "}
              <strong>ADMIN</strong> and {transferTarget.name} will become the sole <strong>OWNER</strong>.
            </p>
            <div className="actions" style={{ justifyContent: "flex-end" }}>
              <button type="button" className="secondary" onClick={() => setTransferTarget(null)}>
                Cancel
              </button>
              <button
                type="button"
                className="primary"
                disabled={busyId === transferTarget.userId}
                onClick={confirmTransferOwnership}
              >
                Transfer ownership
              </button>
            </div>
          </div>
        </div>
      )}

      {confirmLeave && (
        <div className="backdrop" onClick={() => setConfirmLeave(false)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modalhead">
              <h2>Leave organization?</h2>
              <button type="button" className="icon" onClick={() => setConfirmLeave(false)} aria-label="Close">
                <X size={17} />
              </button>
            </div>
            <p style={{ fontSize: 12, color: "var(--muted)", margin: 0 }}>
              Leave <strong>{orgDetails?.name || "this workspace"}</strong>? You will lose access to its projects
              and any tasks assigned to you here will be unassigned.
            </p>
            <div className="actions" style={{ justifyContent: "flex-end" }}>
              <button type="button" className="secondary" onClick={() => setConfirmLeave(false)}>
                Cancel
              </button>
              <button
                type="button"
                className="primary"
                disabled={busyId === user.id}
                onClick={leaveOrganization}
              >
                Leave workspace
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
