import { FormEvent, useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { ArrowRight, CheckCircle2, MailWarning, Moon, ShieldCheck, Sun } from "lucide-react";
import { api } from "../api";
import { InvitationPreview, User, extractError, formatDate } from "../types";
import { Brand, RoleBadge } from "../components/Ui";

export function AcceptInvitationPage({
  token: authToken,
  user,
  dark,
  setDark,
  onAuth,
  onJoinedOrganization,
  onLogoutForSwitch,
}: {
  token: string;
  user: User | null;
  dark: boolean;
  setDark: (v: boolean) => void;
  onAuth: (data: any) => void;
  onJoinedOrganization: (orgId: string) => Promise<void>;
  onLogoutForSwitch: (returnTo: string) => void;
}) {
  const [params] = useSearchParams();
  const inviteToken = params.get("token") || "";
  const location = useLocation();
  const navigate = useNavigate();

  const [preview, setPreview] = useState<InvitationPreview | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [name, setName] = useState("");
  const [password, setPassword] = useState("");

  useEffect(() => {
    if (!inviteToken) {
      setError("Missing invitation token.");
      setLoading(false);
      return;
    }
    setLoading(true);
    api
      .get("/api/invitations/preview", { params: { token: inviteToken } })
      .then((r) => {
        setPreview(r.data);
        setError("");
      })
      .catch((err) => setError(extractError(err, "This invitation link is invalid or unavailable.")))
      .finally(() => setLoading(false));
  }, [inviteToken]);

  async function acceptSignedIn() {
    setBusy(true);
    setError("");
    try {
      const r = await api.post("/api/invitations/accept", { token: inviteToken });
      const joinedOrgId = r.data?.organization?.id;
      if (joinedOrgId) {
        await onJoinedOrganization(joinedOrgId);
      }
      navigate("/app/overview", { replace: true });
    } catch (err: any) {
      setError(extractError(err, "Could not accept invitation."));
    } finally {
      setBusy(false);
    }
  }

  async function registerAndAccept(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      const r = await api.post("/api/invitations/register-and-accept", {
        token: inviteToken,
        name,
        password,
      });
      onAuth(r.data);
      navigate("/app/overview", { replace: true });
    } catch (err: any) {
      setError(extractError(err, "Could not create account and accept invitation."));
    } finally {
      setBusy(false);
    }
  }

  const returnPath = location.pathname + location.search;
  const emailMatches =
    Boolean(user && preview) && user!.email.toLowerCase() === preview!.email.toLowerCase();

  return (
    <div className="auth">
      <div className="authbar">
        <Brand />
        <button className="icon" onClick={() => setDark(!dark)} aria-label="Toggle theme">
          {dark ? <Sun /> : <Moon />}
        </button>
      </div>

      <div className="authcard">
        <div className="eyebrow">✦ WORKSPACE INVITATION</div>
        {loading ? (
          <>
            <h1>Checking invitation…</h1>
            <p>Validating your invitation link.</p>
          </>
        ) : !preview ? (
          <>
            <h1>Invitation unavailable</h1>
            {error && <div className="error" role="alert">{error}</div>}
            <Link className="primary full" to={authToken ? "/app/overview" : "/login"}>
              {authToken ? "Go to Workspace" : "Go to Sign in"}
            </Link>
          </>
        ) : !preview.valid ? (
          <>
            <h1>Invitation {preview.status.toLowerCase()}</h1>
            <p>
              The invitation to join <strong>{preview.organizationName}</strong> ({preview.email}) is{" "}
              <strong>{preview.status.toLowerCase()}</strong>.
            </p>
            <div className="error" role="alert">
              <MailWarning size={16} />
              <span>Ask an organization owner or admin to send you a fresh invitation.</span>
            </div>
            <Link className="primary full" to={authToken ? "/app/overview" : "/login"}>
              {authToken ? "Go to Workspace" : "Go to Sign in"}
            </Link>
          </>
        ) : (
          <>
            <h1>Join {preview.organizationName}</h1>
            <p>
              Invitation for <strong>{preview.email}</strong> · Expires {formatDate(preview.expiresAt)}
            </p>
            <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
              <span style={{ fontSize: 11, color: "var(--muted)" }}>Assigned role:</span>
              <RoleBadge role={preview.role} />
            </div>

            {error && <div className="error" role="alert">{error}</div>}

            {user ? (
              emailMatches ? (
                <button type="button" className="primary full" disabled={busy} onClick={acceptSignedIn}>
                  <CheckCircle2 size={16} /> {busy ? "Joining…" : `Accept & join ${preview.organizationName}`}
                </button>
              ) : (
                <>
                  <div className="error" role="alert">
                    You are currently signed in as <strong>{user.email}</strong>, but this invitation was sent to{" "}
                    <strong>{preview.email}</strong>.
                  </div>
                  <button
                    type="button"
                    className="primary full"
                    onClick={() => onLogoutForSwitch(returnPath)}
                  >
                    Sign out and switch account
                  </button>
                </>
              )
            ) : preview.userExists ? (
              <>
                <p style={{ margin: 0 }}>An account already exists for this email. Sign in to accept your invitation.</p>
                <Link className="primary full" to="/login" state={{ from: { pathname: location.pathname, search: location.search } }}>
                  Sign in to accept <ArrowRight size={16} />
                </Link>
              </>
            ) : (
              <form onSubmit={registerAndAccept} style={{ display: "flex", flexDirection: "column", gap: 12 }}>
                <label>
                  Your name
                  <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={120} placeholder="Alex Morgan" />
                </label>
                <label>
                  Email address
                  <input value={preview.email} readOnly />
                </label>
                <label>
                  Create password
                  <input
                    type="password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    required
                    minLength={12}
                    maxLength={100}
                    placeholder="At least 12 characters"
                  />
                </label>
                <button className="primary full" disabled={busy}>
                  {busy ? "Creating account…" : "Create account & join"} <ArrowRight size={16} />
                </button>
                <div className="switch">
                  Already have an account?{" "}
                  <Link to="/login" state={{ from: { pathname: location.pathname, search: location.search } }}>
                    Sign in
                  </Link>
                </div>
              </form>
            )}

            <small className="secure">
              <ShieldCheck size={14} /> Token verified via SHA-256 hash
            </small>
          </>
        )}
      </div>
    </div>
  );
}

