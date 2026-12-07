import { FormEvent, useEffect, useState } from "react";
import { Link, Navigate, NavLink, Outlet, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { api } from "./api";
import { ArrowLeft, ArrowRight, FolderKanban, ListTodo, LogOut, Moon, Plus, Settings, ShieldCheck, Sun, Users } from "lucide-react";
import { Org, Project, User, extractError } from "./types";
import { Brand, Modal, PageHeading, ProjectList, RoleBadge, Stat } from "./components/Ui";
import { NotificationBell } from "./components/NotificationBell";
import { TeamPage } from "./pages/TeamPage";
import { AcceptInvitationPage } from "./pages/AcceptInvitationPage";
import { ProjectDetailPage } from "./pages/ProjectDetailPage";
import { MyTasksPage } from "./pages/MyTasksPage";

export default function App() {
  const [token, setToken] = useState(localStorage.getItem("teamspace_token") || "");
  const [authReady, setAuthReady] = useState(!localStorage.getItem("teamspace_token"));
  const [user, setUser] = useState<User | null>(null);
  const [orgs, setOrgs] = useState<Org[]>([]);
  const [org, setOrg] = useState(localStorage.getItem("teamspace_org") || "");
  const [dark, setDark] = useState(localStorage.getItem("teamspace_theme") !== "light");
  const [error, setError] = useState("");
  const location = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem("teamspace_theme", dark ? "dark" : "light");
  }, [dark]);

  async function refreshSession() {
    if (!token) {
      setUser(null);
      setOrgs([]);
      setAuthReady(true);
      return;
    }
    try {
      const [me, organizations] = await Promise.all([api.get("/api/me"), api.get("/api/organizations")]);
      setUser(me.data);
      setOrgs(organizations.data);
      const saved = localStorage.getItem("teamspace_org");
      const chosen = organizations.data.some((x: Org) => x.id === saved)
        ? saved!
        : organizations.data[0]?.id || "";
      setOrg(chosen);
      localStorage.setItem("teamspace_org", chosen);
      setAuthReady(true);
      if (location.pathname === "/login" || location.pathname === "/register") {
        const state = location.state as any;
        const target =
          state?.from?.pathname?.startsWith("/app/") || state?.from?.pathname?.startsWith("/invitations/")
            ? state.from.pathname + (state.from.search || "")
            : "/app/overview";
        navigate(target, { replace: true });
      }
    } catch {
      setAuthReady(true);
      logout(true);
    }
  }

  useEffect(() => {
    refreshSession();
  }, [token]);

  useEffect(() => {
    const handler = () => logout(true);
    window.addEventListener("teamspace:unauthorized", handler);
    return () => window.removeEventListener("teamspace:unauthorized", handler);
  }, [location]);

  function logout(preserveRoute = false) {
    localStorage.removeItem("teamspace_token");
    localStorage.removeItem("teamspace_org");
    setToken("");
    setUser(null);
    setOrgs([]);
    setOrg("");
    navigate("/login", { replace: true, state: preserveRoute ? { from: location } : undefined });
  }

  function authenticated(data: any) {
    localStorage.setItem("teamspace_token", data.token);
    const selected = data.organizations?.[0]?.id || "";
    localStorage.setItem("teamspace_org", selected);
    setToken(data.token);
    setUser(data.user);
    setOrgs(data.organizations || []);
    setOrg(selected);
  }

  const currentOrg = orgs.find((x) => x.id === org);

  return (
    <Routes>
      <Route path="/login" element={<AuthPage mode="login" dark={dark} setDark={setDark} onAuth={authenticated} />} />
      <Route path="/register" element={<AuthPage mode="register" dark={dark} setDark={setDark} onAuth={authenticated} />} />
      <Route
        path="/invitations/accept"
        element={
          <AcceptInvitationPage
            token={token}
            user={user}
            dark={dark}
            setDark={setDark}
            onAuth={authenticated}
            onJoinedOrganization={async (orgId) => {
              localStorage.setItem("teamspace_org", orgId);
              setOrg(orgId);
              await refreshSession();
            }}
            onLogoutForSwitch={(returnTo) => {
              localStorage.removeItem("teamspace_token");
              localStorage.removeItem("teamspace_org");
              setToken("");
              setUser(null);
              setOrgs([]);
              setOrg("");
              const [pathname, search] = returnTo.split("?");
              navigate("/login", {
                replace: true,
                state: { from: { pathname, search: search ? `?${search}` : "" } },
              });
            }}
          />
        }
      />
      <Route
        path="/app"
        element={
          !authReady ? (
            <div className="auth">Loading your workspace…</div>
          ) : token && user ? (
            <Shell
              user={user}
              orgs={orgs}
              setOrgs={setOrgs}
              org={org}
              setOrg={(id) => {
                setOrg(id);
                localStorage.setItem("teamspace_org", id);
              }}
              dark={dark}
              setDark={setDark}
              onLogout={() => logout()}
              error={error}
              setError={setError}
            />
          ) : (
            <Navigate to="/login" replace state={{ from: location }} />
          )
        }
      >
        <Route index element={<Navigate to="overview" replace />} />
        <Route path="overview" element={<Overview />} />
        <Route path="projects" element={<Projects currentRole={currentOrg?.role || ""} />} />
        <Route path="projects/:projectId" element={<ProjectDetailPage currentRole={currentOrg?.role || ""} />} />
        <Route path="projects/:projectId/board" element={<ProjectDetailPage board currentRole={currentOrg?.role || ""} />} />
        <Route path="projects/:projectId/backlog" element={<ProjectDetailPage currentRole={currentOrg?.role || ""} />} />
        <Route path="my-tasks" element={<MyTasksPage currentRole={currentOrg?.role || ""} />} />
        <Route
          path="team"
          element={
            user ? (
              <TeamPage
                user={user}
                currentRole={currentOrg?.role || ""}
                onLeftOrganization={refreshSession}
              />
            ) : null
          }
        />
        <Route
          path="settings"
          element={
            <OrganizationSettings
              currentRole={currentOrg?.role || ""}
              onUpdated={(updated) =>
                setOrgs((prev) => prev.map((o) => (o.id === updated.id ? { ...o, name: updated.name } : o)))
              }
            />
          }
        />
        <Route
          path="profile"
          element={
            <ProfilePage
              onUpdated={(updated) => setUser((prev) => (prev ? { ...prev, name: updated.name } : prev))}
            />
          }
        />
        <Route path="*" element={<NotFound />} />
      </Route>
      <Route path="/" element={<Navigate to={token ? "/app/overview" : "/login"} replace />} />
      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}

function AuthPage({
  mode,
  dark,
  setDark,
  onAuth,
}: {
  mode: "login" | "register";
  dark: boolean;
  setDark: (v: boolean) => void;
  onAuth: (data: any) => void;
}) {
  const location = useLocation();
  const navigate = useNavigate();
  const [error, setError] = useState("");

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const body =
      mode === "register"
        ? {
            name: f.get("name"),
            email: f.get("email"),
            password: f.get("password"),
            organizationName: f.get("organizationName"),
          }
        : { email: f.get("email"), password: f.get("password") };
    try {
      const r = await api.post(mode === "register" ? "/api/auth/register" : "/api/auth/login", body);
      onAuth(r.data);
      const state = location.state as any;
      navigate(
        state?.from?.pathname?.startsWith("/app/") || state?.from?.pathname?.startsWith("/invitations/")
          ? state.from.pathname + (state.from.search || "")
          : "/app/overview",
        { replace: true }
      );
    } catch (e: any) {
      setError(extractError(e, "Authentication failed. Please check your details and try again."));
    }
  }

  return (
    <div className="auth">
      <div className="authbar">
        <Brand />
        <button className="icon" onClick={() => setDark(!dark)} aria-label="Toggle theme">
          {dark ? <Sun /> : <Moon />}
        </button>
      </div>
      <form className="authcard" onSubmit={submit}>
        <div className="eyebrow">✦ YOUR TEAM'S NEW HOME</div>
        <h1>{mode === "register" ? "Make space for great work." : "Welcome back."}</h1>
        <p>{mode === "register" ? "Create your workspace and bring your team together." : "Sign in to continue to your workspace."}</p>
        {error && <div className="error" role="alert">{error}</div>}
        {mode === "register" && (
          <>
            <label>
              Your name
              <input name="name" required maxLength={120} placeholder="Alex Morgan" />
            </label>
            <label>
              Workspace name
              <input name="organizationName" required maxLength={160} placeholder="Acme Studio" />
            </label>
          </>
        )}
        <label>
          Email address
          <input name="email" type="email" required placeholder="you@company.com" />
        </label>
        <label>
          Password
          <input
            name="password"
            type="password"
            minLength={mode === "register" ? 12 : 1}
            required
            placeholder={mode === "register" ? "At least 12 characters" : "Your password"}
          />
        </label>
        <button className="primary full">
          {mode === "register" ? "Create your workspace" : "Sign in"} <ArrowRight size={16} />
        </button>
        <div className="switch">
          {mode === "register" ? "Already have an account?" : "New to TeamSpace?"}
          <Link to={mode === "register" ? "/login" : "/register"}>
            {mode === "register" ? "Sign in" : "Create account"}
          </Link>
        </div>
        <small className="secure">
          <ShieldCheck size={14} /> Organization-level data isolation
        </small>
      </form>
    </div>
  );
}

function Shell({
  user,
  orgs,
  setOrgs,
  org,
  setOrg,
  dark,
  setDark,
  onLogout,
  error,
  setError,
}: {
  user: User;
  orgs: Org[];
  setOrgs: (v: Org[]) => void;
  org: string;
  setOrg: (id: string) => void;
  dark: boolean;
  setDark: (v: boolean) => void;
  onLogout: () => void;
  error: string;
  setError: (v: string) => void;
}) {
  const current = orgs.find((x) => x.id === org);
  const location = useLocation();
  const navigate = useNavigate();
  const title = location.pathname.split("/").filter(Boolean).pop()?.replace(/-/g, " ") || "Overview";
  const [newOrganization, setNewOrganization] = useState(false);

  async function createOrganization(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    try {
      const created = (await api.post("/api/organizations", { name: f.get("name") })).data;
      const updated = [...orgs, { id: created.id, name: created.name, role: created.role }];
      setOrgs(updated);
      setOrg(created.id);
      setNewOrganization(false);
    } catch (err: any) {
      setError(extractError(err, "Organization creation failed."));
    }
  }

  return (
    <div className="shell">
      <aside className="sidebar">
        <Brand />
        <div className="orgbox">
          <b>Workspace</b>
          <select aria-label="Select organization" value={org} onChange={(e) => setOrg(e.target.value)}>
            {orgs.map((x) => (
              <option value={x.id} key={x.id}>
                {x.name} · {x.role}
              </option>
            ))}
          </select>
          <button className="secondary" onClick={() => setNewOrganization(true)}>
            <Plus size={13} /> New organization
          </button>
        </div>
        <small className="navlabel">WORKSPACE</small>
        <NavLink className={({ isActive }) => `nav ${isActive ? "active" : ""}`} to="/app/overview">
          <FolderKanban /> Overview
        </NavLink>
        <NavLink className={({ isActive }) => `nav ${isActive ? "active" : ""}`} to="/app/projects">
          <FolderKanban /> Projects
        </NavLink>
        <NavLink className={({ isActive }) => `nav ${isActive ? "active" : ""}`} to="/app/my-tasks">
          <ListTodo /> My tasks
        </NavLink>
        <small className="navlabel">MANAGE</small>
        <NavLink className={({ isActive }) => `nav ${isActive ? "active" : ""}`} to="/app/team">
          <Users /> Team members
        </NavLink>
        <NavLink className={({ isActive }) => `nav ${isActive ? "active" : ""}`} to="/app/settings">
          <Settings /> Settings
        </NavLink>
        <div className="sidebottom">
          <div className="profile">
            <Link to="/app/profile" className="profile-link" title="Profile & password settings">
              <div className="avatar">{user.name[0]}</div>
              <div>
                <b>{user.name}</b>
                <small>{user.email}</small>
              </div>
            </Link>
            <button className="icon" onClick={onLogout} aria-label="Sign out">
              <LogOut size={16} />
            </button>
          </div>
        </div>
      </aside>
      <main className="main">
        <header>
          <div className="crumb">
            <button
              className="icon"
              onClick={() =>
                location.pathname === "/app/overview"
                  ? navigate("/app/overview")
                  : window.history.length > 1
                  ? navigate(-1)
                  : navigate("/app/overview")
              }
              aria-label="Go back"
            >
              <ArrowLeft size={15} />
            </button>
            <span>
              <Link to="/app/overview">{current?.name || "Workspace"}</Link> / <b>{title}</b>
            </span>
          </div>
          <div className="actions">
            {current && <RoleBadge role={current.role} />}
            <NotificationBell org={org} />
            <button className="icon" onClick={() => setDark(!dark)} aria-label="Toggle theme">
              {dark ? <Sun size={17} /> : <Moon size={17} />}
            </button>
          </div>
        </header>
        <section className="content">
          {error && (
            <div className="error" role="alert">
              {error}
              <button onClick={() => setError("")} aria-label="Dismiss">
                ×
              </button>
            </div>
          )}
          <div key={org}>
            <Outlet />
          </div>
        </section>
      </main>
      {newOrganization && (
        <Modal title="Create organization" close={() => setNewOrganization(false)} submit={createOrganization}>
          <label>
            Organization name
            <input name="name" required maxLength={160} />
          </label>
          <button className="primary full">Create organization</button>
        </Modal>
      )}
    </div>
  );
}

function Overview() {
  const [projects, setProjects] = useState<Project[]>([]);
  const navigate = useNavigate();
  useEffect(() => {
    api
      .get("/api/projects")
      .then((r) => setProjects(r.data))
      .catch(() => setProjects([]));
  }, []);
  return (
    <>
      <PageHeading
        title="Overview"
        subtitle="Organize projects, collaborate with your team, and move work forward."
        action={
          <button className="primary" onClick={() => navigate("/app/projects")}>
            <FolderKanban size={16} /> Browse projects
          </button>
        }
      />
      <div className="stats">
        <Stat title="Total projects" value={projects.length} />
        <Stat title="Active projects" value={projects.filter((p) => p.status === "ACTIVE").length} />
        <Stat title="Archived projects" value={projects.filter((p) => p.status === "ARCHIVED").length} />
        <Stat title="Recent projects" value={projects.slice(0, 6).length} />
      </div>
      <div className="panel">
        <div className="panelhead">
          <div>
            <h2>Recent projects</h2>
            <p>Your team's latest work</p>
          </div>
          <Link className="link" to="/app/projects">
            View all <ArrowRight size={14} />
          </Link>
        </div>
        <ProjectList items={projects.slice(0, 6)} />
      </div>
    </>
  );
}

function Projects({ currentRole }: { currentRole: string }) {
  const [projects, setProjects] = useState<Project[]>([]);
  const [modal, setModal] = useState(false);
  const [error, setError] = useState("");
  const canCreateProject = ["OWNER", "ADMIN", "PROJECT_MANAGER"].includes(currentRole);

  async function load() {
    try {
      setProjects((await api.get("/api/projects")).data);
    } catch (err: any) {
      setError(extractError(err, "Could not load projects."));
    }
  }
  useEffect(() => {
    load();
  }, []);

  async function create(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    try {
      await api.post("/api/projects", { name: f.get("name"), description: f.get("description") });
      setModal(false);
      load();
    } catch (err: any) {
      setError(extractError(err, "Project creation failed."));
    }
  }

  return (
    <>
      <PageHeading
        title="Projects"
        subtitle={`${projects.length} projects in this workspace`}
        action={
          canCreateProject ? (
            <button className="primary" onClick={() => setModal(true)}>
              <Plus size={16} /> New project
            </button>
          ) : undefined
        }
      />
      {error && <div className="error">{error}</div>}
      <div className="panel">
        <ProjectList items={projects} />
      </div>
      {modal && (
        <Modal title="Create a project" close={() => setModal(false)} submit={create}>
          <label>
            Project name
            <input name="name" maxLength={160} required />
          </label>
          <label>
            Description
            <textarea name="description" maxLength={2000} />
          </label>
          <button className="primary full">Create project</button>
        </Modal>
      )}
    </>
  );
}

function ProfilePage({ onUpdated }: { onUpdated: (user: User) => void }) {
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    api
      .get("/api/me")
      .then((r) => {
        setName(r.data.name);
        setEmail(r.data.email);
      })
      .catch((err) => setError(extractError(err, "Could not load your profile.")));
  }, []);

  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    try {
      const r = await api.patch("/api/me", { name });
      setName(r.data.name);
      onUpdated(r.data);
      setMessage("Profile updated.");
      setError("");
    } catch (err: any) {
      setError(extractError(err, "Profile update failed."));
    }
  }

  async function savePassword(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    try {
      await api.patch("/api/me/password", { currentPassword, newPassword });
      setCurrentPassword("");
      setNewPassword("");
      setMessage("Password updated.");
      setError("");
    } catch (err: any) {
      setError(extractError(err, "Password update failed."));
    }
  }

  return (
    <>
      <PageHeading title="Profile" subtitle="Update the name and password for your account." />
      {error && <div className="error">{error}</div>}
      {message && <div className="success">{message}</div>}
      <div className="settings-grid">
        <form className="panel settingsform" onSubmit={save}>
          <label>
            Display name
            <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={120} />
          </label>
          <label>
            Email address
            <input value={email} readOnly />
          </label>
          <button className="primary">Save profile</button>
        </form>

        <form className="panel settingsform" onSubmit={savePassword}>
          <label>
            Current password
            <input
              type="password"
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              required
            />
          </label>
          <label>
            New password
            <input
              type="password"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              minLength={12}
              maxLength={100}
              required
              placeholder="At least 12 characters"
            />
          </label>
          <button className="primary">Change password</button>
        </form>
      </div>
    </>
  );
}

function OrganizationSettings({
  currentRole,
  onUpdated,
}: {
  currentRole: string;
  onUpdated: (org: { id: string; name: string; slug: string }) => void;
}) {
  const [name, setName] = useState("");
  const [slug, setSlug] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const canEdit = ["OWNER", "ADMIN"].includes(currentRole);

  useEffect(() => {
    api
      .get("/api/organizations/current")
      .then((r) => {
        setName(r.data.name || "");
        setSlug(r.data.slug || "");
      })
      .catch((err) => setError(extractError(err, "Could not load organization settings.")));
  }, []);

  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    try {
      const r = await api.patch("/api/organizations", { name });
      setName(r.data.name);
      setSlug(r.data.slug);
      onUpdated(r.data);
      setMessage("Organization updated.");
      setError("");
    } catch (err: any) {
      setError(extractError(err, "Organization update failed. Only organization owners and admins can rename it."));
    }
  }

  return (
    <>
      <PageHeading title="Organization settings" subtitle="View and manage workspace identity." />
      {error && <div className="error">{error}</div>}
      {message && <div className="success">{message}</div>}
      <form className="panel settingsform" onSubmit={save}>
        <label>
          Organization name
          <input
            value={name}
            onChange={(e) => setName(e.target.value)}
            required
            maxLength={160}
            readOnly={!canEdit}
          />
        </label>
        <label>
          Workspace slug
          <input value={slug} readOnly />
        </label>
        {canEdit ? (
          <button className="primary">Save organization</button>
        ) : (
          <p style={{ fontSize: 11, color: "var(--muted)", margin: 0 }}>
            Only organization owners and admins can update organization settings.
          </p>
        )}
      </form>
    </>
  );
}

function NotFound() {
  return (
    <div className="auth">
      <div className="authcard">
        <h1>Page not found</h1>
        <p>This URL does not match a TeamSpace page.</p>
        <Link className="primary" to="/app/overview">
          <ArrowLeft size={16} /> Go to Overview
        </Link>
      </div>
    </div>
  );
}
