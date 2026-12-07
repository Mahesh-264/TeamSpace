import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Bell, CheckCheck } from "lucide-react";
import { api } from "../api";
import { NotificationItem, formatDate } from "../types";

export function NotificationBell({ org }: { org: string }) {
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const navigate = useNavigate();

  async function load() {
    if (!org) return;
    try {
      const r = await api.get("/api/notifications");
      setItems(r.data.items || []);
      setUnreadCount(r.data.unreadCount || 0);
    } catch {
      // ignore transient errors
    }
  }

  useEffect(() => {
    load();
    const timer = window.setInterval(load, 20000);
    return () => window.clearInterval(timer);
  }, [org]);

  useEffect(() => {
    function handleOutside(e: MouseEvent) {
      if (ref.current && !ref.current.contains(e.target as Node)) {
        setOpen(false);
      }
    }
    document.addEventListener("mousedown", handleOutside);
    return () => document.removeEventListener("mousedown", handleOutside);
  }, []);

  async function openNotification(n: NotificationItem) {
    if (!n.read) {
      try {
        await api.patch(`/api/notifications/${n.id}/read`);
        setItems((prev) => prev.map((x) => (x.id === n.id ? { ...x, read: true } : x)));
        setUnreadCount((c) => Math.max(0, c - 1));
      } catch {
        // ignore
      }
    }
    setOpen(false);
    if (n.link) {
      navigate(n.link);
    }
  }

  async function markAllRead() {
    try {
      await api.post("/api/notifications/read-all");
      setItems((prev) => prev.map((x) => ({ ...x, read: true })));
      setUnreadCount(0);
    } catch {
      // ignore
    }
  }

  return (
    <div className="notif-wrap" ref={ref}>
      <button
        type="button"
        className="icon notif-btn"
        aria-label="Notifications"
        onClick={() => {
          setOpen((v) => !v);
          if (!open) load();
        }}
      >
        <Bell size={16} />
        {unreadCount > 0 && <span className="notif-badge">{unreadCount > 9 ? "9+" : unreadCount}</span>}
      </button>

      {open && (
        <div className="notif-menu">
          <div className="notif-head">
            <strong>Notifications</strong>
            {unreadCount > 0 && (
              <button type="button" className="link" onClick={markAllRead}>
                <CheckCheck size={13} /> Mark all read
              </button>
            )}
          </div>
          {items.length === 0 ? (
            <div style={{ padding: 20, fontSize: 11, color: "var(--muted)", textAlign: "center" }}>
              No notifications in this workspace yet.
            </div>
          ) : (
            <div className="notif-list">
              {items.map((n) => (
                <button
                  type="button"
                  key={n.id}
                  className={`notif-item ${n.read ? "" : "unread"}`}
                  onClick={() => openNotification(n)}
                >
                  <b>{n.title}</b>
                  <p>{n.body}</p>
                  <small>{formatDate(n.createdAt)}</small>
                </button>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

