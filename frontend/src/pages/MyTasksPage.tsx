import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, ListTodo, Search } from "lucide-react";
import { api } from "../api";
import { Task, extractError } from "../types";
import { PageHeading } from "../components/Ui";

const STATUSES = ["BACKLOG", "TODO", "IN_PROGRESS", "IN_REVIEW", "BLOCKED", "DONE", "CANCELLED"];
const PRIORITIES = ["LOWEST", "LOW", "MEDIUM", "HIGH", "HIGHEST", "CRITICAL", "URGENT"];
const PAGE_SIZE = 10;

export function MyTasksPage({ currentRole }: { currentRole: string }) {
  const [tasks, setTasks] = useState<Task[]>([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("ACTIVE");
  const [priorityFilter, setPriorityFilter] = useState("ALL");
  const [projectFilter, setProjectFilter] = useState("ALL");
  const [deadlineFilter, setDeadlineFilter] = useState("ALL");
  const [sort, setSort] = useState("DUE_ASC");
  const [page, setPage] = useState(0);
  const [error, setError] = useState("");
  const canEditWork = currentRole !== "VIEWER";

  async function load() {
    setLoading(true);
    try {
      const r = await api.get("/api/my-tasks");
      setTasks(r.data);
      setError("");
    } catch (err: any) {
      setError(extractError(err, "Could not load your tasks."));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { load(); }, []);

  async function updateStatus(task: Task, status: string) {
    try {
      await api.patch(`/api/tasks/${task.id}`, { status });
      await load();
    } catch (err: any) {
      setError(extractError(err, "Could not update task status."));
    }
  }

  const projects = useMemo(() => {
    const items: Array<[string, string]> = tasks.filter((t) => Boolean(t.projectId)).map((t) => [t.projectId!, t.projectName || "Project"]);
    return Array.from(new Map(items).entries());
  }, [tasks]);
  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    const today = new Date().toISOString().slice(0, 10);
    const week = new Date(Date.now() + 7 * 86400000).toISOString().slice(0, 10);
    return tasks.filter((t) => {
      if (statusFilter === "ACTIVE" && ["DONE", "CANCELLED"].includes(t.status)) return false;
      if (statusFilter !== "ALL" && statusFilter !== "ACTIVE" && t.status !== statusFilter) return false;
      if (priorityFilter !== "ALL" && t.priority !== priorityFilter) return false;
      if (projectFilter !== "ALL" && t.projectId !== projectFilter) return false;
      if (deadlineFilter === "OVERDUE" && (!t.dueDate || t.dueDate >= today || ["DONE", "CANCELLED"].includes(t.status))) return false;
      if (deadlineFilter === "UPCOMING" && (!t.dueDate || t.dueDate < today || t.dueDate > week || ["DONE", "CANCELLED"].includes(t.status))) return false;
      return !q || [t.title, t.projectName, t.reporterName, t.assigneeName, t.issueKey].some((v) => (v || "").toLowerCase().includes(q));
    }).sort((a, b) => {
      if (sort === "UPDATED_DESC") return (b.updatedAt || "").localeCompare(a.updatedAt || "");
      if (sort === "CREATED_DESC") return (b.createdAt || "").localeCompare(a.createdAt || "");
      if (sort === "DUE_DESC") return (b.dueDate || "9999").localeCompare(a.dueDate || "9999");
      return (a.dueDate || "9999").localeCompare(b.dueDate || "9999");
    });
  }, [tasks, query, statusFilter, priorityFilter, projectFilter, deadlineFilter, sort]);
  const pageCount = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const pageItems = filtered.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);

  return <>
    <PageHeading title="My tasks" subtitle="Work assigned to you and work you reported in this workspace." />
    {error && <div className="error">{error}</div>}
    <div className="panel">
      <div className="panelhead" style={{ gap: 12, flexWrap: "wrap" }}>
        <div><h2>My work</h2><p>{filtered.length} matching item{filtered.length === 1 ? "" : "s"}</p></div>
        <div className="actions" style={{ flexWrap: "wrap" }}>
          <label className="search" aria-label="Search my tasks"><Search size={14} /><input type="search" value={query} onChange={(e) => { setQuery(e.target.value); setPage(0); }} placeholder="Search tasks" style={{ border: 0, background: "transparent", outline: "none", fontSize: 11, color: "var(--text)" }} /></label>
          <select aria-label="Filter status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }} className="control-select">
            <option value="ACTIVE">Active</option><option value="ALL">All statuses</option>{STATUSES.map((s) => <option key={s} value={s}>{s.replace(/_/g, " ")}</option>)}
          </select>
          <select aria-label="Filter priority" value={priorityFilter} onChange={(e) => { setPriorityFilter(e.target.value); setPage(0); }} className="control-select"><option value="ALL">All priorities</option>{PRIORITIES.map((p) => <option key={p}>{p}</option>)}</select>
          <select aria-label="Filter project" value={projectFilter} onChange={(e) => { setProjectFilter(e.target.value); setPage(0); }} className="control-select"><option value="ALL">All projects</option>{projects.map(([id, name]) => <option key={id} value={id}>{name}</option>)}</select>
          <select aria-label="Filter deadlines" value={deadlineFilter} onChange={(e) => { setDeadlineFilter(e.target.value); setPage(0); }} className="control-select"><option value="ALL">All deadlines</option><option value="OVERDUE">Overdue</option><option value="UPCOMING">Due in 7 days</option></select>
          <select aria-label="Sort tasks" value={sort} onChange={(e) => setSort(e.target.value)} className="control-select"><option value="DUE_ASC">Due date ↑</option><option value="DUE_DESC">Due date ↓</option><option value="UPDATED_DESC">Recently updated</option><option value="CREATED_DESC">Recently created</option></select>
        </div>
      </div>
      {loading ? <div className="empty"><p>Loading tasks…</p></div> : pageItems.length ? <>
        <div className="projectlist">{pageItems.map((t) => <div className="projectrow" key={t.id} style={{ cursor: "default", flexWrap: "wrap" }}>
          <span className="projecticon"><ListTodo size={18} /></span><span className="projectinfo"><b>{t.issueKey ? `${t.issueKey} · ` : ""}{t.title}</b><small>{t.projectName || "Project"} · Reporter: {t.reporterName || "Unknown"}{t.assigneeName ? ` · Assignee: ${t.assigneeName}` : ""}{t.dueDate ? ` · Due ${t.dueDate}` : ""}</small></span>
          <span style={{ fontSize: 10, fontWeight: 700 }}>{t.priority}</span>
          <select aria-label={`Status for ${t.title}`} value={t.status} disabled={!canEditWork} onChange={(e) => updateStatus(t, e.target.value)} className="control-select">{STATUSES.map((s) => <option key={s} value={s}>{s.replace(/_/g, " ")}</option>)}</select>
          {t.projectId && <Link className="link" to={`/app/projects/${t.projectId}/board`}>Open <ArrowRight size={13} /></Link>}
        </div>)}</div>
        <div className="panelhead"><small>Page {page + 1} of {pageCount}</small><div className="actions"><button className="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</button><button className="secondary" disabled={page + 1 >= pageCount} onClick={() => setPage((p) => p + 1)}>Next</button></div></div>
      </> : <div className="empty"><h2>No matching work</h2><p>Assigned tasks and work items you created will appear here.</p></div>}
    </div>
  </>;
}
