import { FormEvent, useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { ListTodo, Plus, X } from "lucide-react";
import { api } from "../api";
import { Member, Project, Task, extractError } from "../types";
import { Modal, PageHeading, TaskCard } from "../components/Ui";
import { MemberPicker } from "../components/MemberPicker";

const BOARD_COLUMNS = ["TODO", "IN_PROGRESS", "IN_REVIEW", "DONE"] as const;
const ALL_STATUSES = ["BACKLOG", "TODO", "IN_PROGRESS", "IN_REVIEW", "BLOCKED", "DONE", "CANCELLED"] as const;

export function ProjectDetailPage({
  board = false,
  currentRole,
}: {
  board?: boolean;
  currentRole: string;
}) {
  const { projectId = "" } = useParams();
  const [project, setProject] = useState<Project | null>(null);
  const [tasks, setTasks] = useState<Task[]>([]);
  const [members, setMembers] = useState<Member[]>([]);
  const [modal, setModal] = useState(false);
  const [createAssigneeId, setCreateAssigneeId] = useState<string | null>(null);
  const [editingTask, setEditingTask] = useState<Task | null>(null);
  const [editTitle, setEditTitle] = useState("");
  const [editDesc, setEditDesc] = useState("");
  const [editStatus, setEditStatus] = useState("TODO");
  const [editPriority, setEditPriority] = useState("MEDIUM");
  const [editDueDate, setEditDueDate] = useState("");
  const [editAssigneeId, setEditAssigneeId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const canEditWork = currentRole !== "VIEWER";

  async function load() {
    try {
      const [p, t, m] = await Promise.all([
        api.get(`/api/projects/${projectId}`),
        api.get(`/api/projects/${projectId}/tasks`),
        api.get("/api/organizations/members"),
      ]);
      setProject(p.data);
      setTasks(t.data);
      setMembers(m.data);
      setError("");
    } catch (err: any) {
      setError(extractError(err, "Project, members or work items could not be loaded."));
    }
  }

  useEffect(() => {
    load();
  }, [projectId]);

  async function create(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    try {
      await api.post(`/api/projects/${projectId}/tasks`, {
        title: f.get("title"),
        description: f.get("description"),
        priority: f.get("priority"),
        dueDate: f.get("dueDate") || null,
        assigneeId: createAssigneeId,
      });
      setModal(false);
      setCreateAssigneeId(null);
      await load();
    } catch (err: any) {
      setError(extractError(err, "Task creation failed."));
    }
  }

  async function changeStatus(task: Task, status: string) {
    try {
      await api.patch(`/api/tasks/${task.id}`, { status });
      await load();
    } catch (err: any) {
      setError(extractError(err, "Task status update failed."));
    }
  }

  async function reassignInline(task: Task, nextAssigneeId: string | null) {
    try {
      await api.patch(`/api/tasks/${task.id}/assignee`, { assigneeId: nextAssigneeId });
      await load();
    } catch (err: any) {
      setError(extractError(err, "Task reassignment failed."));
    }
  }

  function openEdit(t: Task) {
    setEditingTask(t);
    setEditTitle(t.title);
    setEditDesc(t.description || "");
    setEditStatus(t.status);
    setEditPriority(t.priority);
    setEditDueDate(t.dueDate || "");
    setEditAssigneeId(t.assigneeId || null);
  }

  async function saveEdit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!editingTask) return;
    try {
      await api.patch(`/api/tasks/${editingTask.id}`, {
        title: editTitle,
        description: editDesc,
        status: editStatus,
        priority: editPriority,
        dueDate: editDueDate || null,
        assigneeId: editAssigneeId,
        clearAssignee: editAssigneeId === null,
      });
      setEditingTask(null);
      await load();
    } catch (err: any) {
      setError(extractError(err, "Task update failed."));
    }
  }

  if (error && !project) return <div className="error">{error}</div>;
  if (!project) return <p>Loading project…</p>;

  return (
    <>
      <PageHeading
        title={project.name}
        subtitle={project.description || "Project work"}
        action={
          canEditWork ? (
            <button className="primary" onClick={() => setModal(true)}>
              <Plus size={16} /> New task
            </button>
          ) : undefined
        }
      />
      {error && <div className="error">{error}</div>}
      <div className="panel">
        <div className="panelhead">
          <div>
            <h2>{board ? "Board" : "Work items"}</h2>
            <p>{tasks.length} work items</p>
          </div>
          <div className="actions">
            <Link className="link" to={`/app/projects/${projectId}/backlog`}>
              Backlog
            </Link>
            <Link className="link" to={`/app/projects/${projectId}/board`}>
              Board
            </Link>
          </div>
        </div>
        {board ? (
          <div className="board">
            {BOARD_COLUMNS.map((s) => (
              <div className="column" key={s}>
                <h3>
                  {s.replace(/_/g, " ")} <span>{tasks.filter((t) => t.status === s).length}</span>
                </h3>
                {tasks
                  .filter((t) => t.status === s)
                  .map((t) => (
                    <TaskCard
                      key={t.id}
                      task={t}
                      change={changeStatus}
                      canEdit={canEditWork}
                      onSelect={openEdit}
                    />
                  ))}
              </div>
            ))}
          </div>
        ) : (
          <div className="projectlist">
            {tasks.length === 0 ? (
              <div className="empty">
                <h2>No tasks yet</h2>
                <p>Create your first task and assign it to a teammate.</p>
              </div>
            ) : (
              tasks.map((t) => (
                <div className="projectrow" key={t.id} style={{ cursor: "default", flexWrap: "wrap" }}>
                  <span className="projecticon">
                    <ListTodo size={18} />
                  </span>
                  <span className="projectinfo" style={{ cursor: "pointer" }} onClick={() => openEdit(t)}>
                    <b>{t.title}</b>
                    <small>
                      {t.description || "No description"} · Reporter: {t.reporterName || "Unknown"}
                      {t.dueDate ? ` · Due ${t.dueDate}` : ""}
                    </small>
                  </span>
                  <span className="pill">{t.status.replace(/_/g, " ")}</span>
                  <span style={{ fontSize: 10, fontWeight: 700 }}>{t.priority}</span>
                  <div style={{ width: 195 }}>
                    <MemberPicker
                      members={members}
                      value={t.assigneeId}
                      disabled={!canEditWork}
                      ariaLabel={`Assignee for ${t.title}`}
                      onChange={(uid) => reassignInline(t, uid)}
                    />
                  </div>
                </div>
              ))
            )}
          </div>
        )}
      </div>

      {modal && (
        <Modal title="Create a task" close={() => setModal(false)} submit={create}>
          <label>
            Task title
            <input name="title" required maxLength={200} />
          </label>
          <label>
            Description
            <textarea name="description" maxLength={3000} />
          </label>
          <label>
            Priority
            <select name="priority" defaultValue="MEDIUM">
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="URGENT">URGENT</option>
            </select>
          </label>
          <label>
            Due date
            <input name="dueDate" type="date" />
          </label>
          <label>
            Assignee
            <MemberPicker members={members} value={createAssigneeId} onChange={setCreateAssigneeId} />
          </label>
          <button className="primary full">Create task</button>
        </Modal>
      )}

      {editingTask && (
        <div className="backdrop" onClick={() => setEditingTask(null)}>
          <form className="modal" onClick={(e) => e.stopPropagation()} onSubmit={saveEdit}>
            <div className="modalhead">
              <h2>Task details</h2>
              <button type="button" className="icon" onClick={() => setEditingTask(null)} aria-label="Close">
                <X size={17} />
              </button>
            </div>
            <div style={{ fontSize: 11, color: "var(--muted)" }}>
              Reporter: <strong>{editingTask.reporterName || "Unknown"}</strong>
            </div>
            <label>
              Title
              <input value={editTitle} onChange={(e) => setEditTitle(e.target.value)} required maxLength={200} readOnly={!canEditWork} />
            </label>
            <label>
              Description
              <textarea value={editDesc} onChange={(e) => setEditDesc(e.target.value)} maxLength={3000} readOnly={!canEditWork} />
            </label>
            <label>
              Status
              <select value={editStatus} onChange={(e) => setEditStatus(e.target.value)} disabled={!canEditWork}>
                {ALL_STATUSES.map((s) => (
                  <option key={s} value={s}>{s.replace(/_/g, " ")}</option>
                ))}
              </select>
            </label>
            <label>
              Priority
              <select value={editPriority} onChange={(e) => setEditPriority(e.target.value)} disabled={!canEditWork}>
                {["LOWEST", "LOW", "MEDIUM", "HIGH", "HIGHEST", "CRITICAL", "URGENT"].map((p) => (
                  <option key={p} value={p}>{p}</option>
                ))}
              </select>
            </label>
            <label>
              Due date
              <input type="date" value={editDueDate} onChange={(e) => setEditDueDate(e.target.value)} readOnly={!canEditWork} />
            </label>
            <label>
              Assignee
              <MemberPicker members={members} value={editAssigneeId} onChange={setEditAssigneeId} disabled={!canEditWork} />
            </label>
            {canEditWork && <button className="primary full">Save changes</button>}
          </form>
        </div>
      )}
    </>
  );
}

