import { FormEvent, ReactNode } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, FolderKanban, Layers3, X } from "lucide-react";
import { Project, Task } from "../types";

export function Brand() {
  return (
    <Link to="/app/overview" className="brand">
      <span className="brandmark"><Layers3 size={18} /></span>
      teamspace <small>BETA</small>
    </Link>
  );
}

export function PageHeading({
  title,
  subtitle,
  action,
}: {
  title: string;
  subtitle: string;
  action?: ReactNode;
}) {
  return (
    <div className="heading">
      <div>
        <small className="eyebrow">✦ TEAMSPACE</small>
        <h1>{title}</h1>
        <p>{subtitle}</p>
      </div>
      {action}
    </div>
  );
}

export function Stat({ title, value, note = "Workspace snapshot" }: { title: string; value: number | string; note?: string }) {
  return (
    <div className="stat">
      <small>{title}</small>
      <strong>{value}</strong>
      <span>{note}</span>
    </div>
  );
}

export function RoleBadge({ role }: { role: string }) {
  const cls =
    role === "OWNER"
      ? "pill pill-owner"
      : role === "ADMIN"
      ? "pill pill-admin"
      : role === "PROJECT_MANAGER"
      ? "pill pill-pm"
      : role === "VIEWER"
      ? "pill pill-viewer"
      : "pill";
  return <span className={cls}>{role.replace(/_/g, " ")}</span>;
}

export function ProjectList({ items }: { items: Project[] }) {
  return items.length ? (
    <div className="projectlist">
      {items.map((p) => (
        <Link className="projectrow" key={p.id} to={`/app/projects/${p.id}`}>
          <span className="projecticon"><FolderKanban size={18} /></span>
          <span className="projectinfo">
            <b>{p.name}</b>
            <small>{p.description || "No description yet"}</small>
          </span>
          <span className="pill">{p.status.toLowerCase()}</span>
          <ArrowRight size={15} />
        </Link>
      ))}
    </div>
  ) : (
    <div className="empty">
      <h2>No projects yet</h2>
      <p>Create a project from the Projects page to start organizing work.</p>
      <Link className="secondary" to="/app/projects">Go to Projects</Link>
    </div>
  );
}

export function TaskCard({
  task,
  change,
  onSelect,
  canEdit = true,
}: {
  task: Task;
  change: (t: Task, s: string) => void;
  onSelect?: (t: Task) => void;
  canEdit?: boolean;
}) {
  return (
    <article className="task">
      <div className="task-meta">
        <small>{task.priority}</small>
        {task.dueDate && <span>Due {task.dueDate}</span>}
      </div>
      <b
        style={onSelect ? { cursor: "pointer" } : undefined}
        onClick={() => onSelect?.(task)}
      >
        {task.title}
      </b>
      {task.description && <p>{task.description}</p>}
      <div className="task-meta">
        <span>Assignee: <strong>{task.assigneeName || "Unassigned"}</strong></span>
        {task.reporterName && <span>Reporter: {task.reporterName}</span>}
      </div>
      <select
        aria-label={`Status for ${task.title}`}
        value={task.status}
        disabled={!canEdit}
        onChange={(e) => change(task, e.target.value)}
      >
        {["BACKLOG", "TODO", "IN_PROGRESS", "IN_REVIEW", "BLOCKED", "DONE", "CANCELLED"].map((s) => (
          <option key={s} value={s}>{s.replace(/_/g, " ")}</option>
        ))}
      </select>
    </article>
  );
}

export function Modal({
  title,
  close,
  submit,
  children,
}: {
  title: string;
  close: () => void;
  submit: (e: FormEvent<HTMLFormElement>) => void;
  children: ReactNode;
}) {
  return (
    <div className="backdrop" onClick={close}>
      <form className="modal" onClick={(e) => e.stopPropagation()} onSubmit={submit}>
        <div className="modalhead">
          <h2>{title}</h2>
          <button type="button" className="icon" onClick={close} aria-label="Close">
            <X size={17} />
          </button>
        </div>
        {children}
      </form>
    </div>
  );
}

