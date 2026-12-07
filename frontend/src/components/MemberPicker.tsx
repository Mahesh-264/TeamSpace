import { useEffect, useMemo, useRef, useState } from "react";
import { Check, ChevronDown, Search, UserX } from "lucide-react";
import { Member } from "../types";

export function MemberPicker({
  members,
  value,
  onChange,
  disabled = false,
  placeholder = "Unassigned",
  ariaLabel = "Select assignee",
}: {
  members: Member[];
  value: string | null | undefined;
  onChange: (userId: string | null) => void;
  disabled?: boolean;
  placeholder?: string;
  ariaLabel?: string;
}) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    function handleOutside(e: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    }
    document.addEventListener("mousedown", handleOutside);
    return () => document.removeEventListener("mousedown", handleOutside);
  }, []);

  const selected = useMemo(
    () => members.find((m) => m.userId === value) || null,
    [members, value]
  );

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return members;
    return members.filter(
      (m) =>
        m.name.toLowerCase().includes(q) ||
        m.email.toLowerCase().includes(q) ||
        m.role.toLowerCase().includes(q)
    );
  }, [members, query]);

  return (
    <div className="picker" ref={containerRef}>
      <button
        type="button"
        className="picker-trigger"
        aria-label={ariaLabel}
        aria-expanded={open}
        disabled={disabled}
        onClick={() => setOpen((v) => !v)}
      >
        <span className="picker-value">
          {selected ? (
            <>
              <span className="mini-avatar">{selected.name[0]?.toUpperCase()}</span>
              <span>{selected.name}</span>
            </>
          ) : (
            <span style={{ color: "var(--muted)" }}>{placeholder}</span>
          )}
        </span>
        <ChevronDown size={14} />
      </button>

      {open && (
        <div className="picker-menu" role="listbox">
          <div className="picker-search">
            <Search size={13} />
            <input
              autoFocus
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search team members…"
            />
          </div>
          <div className="picker-options">
            <button
              type="button"
              className={`picker-option ${!value ? "selected" : ""}`}
              onClick={() => {
                onChange(null);
                setOpen(false);
                setQuery("");
              }}
            >
              <UserX size={14} />
              <span>Unassigned</span>
              {!value && <Check size={14} style={{ marginLeft: "auto" }} />}
            </button>
            {filtered.map((m) => (
              <button
                type="button"
                key={m.userId}
                className={`picker-option ${value === m.userId ? "selected" : ""}`}
                onClick={() => {
                  onChange(m.userId);
                  setOpen(false);
                  setQuery("");
                }}
              >
                <span className="mini-avatar">{m.name[0]?.toUpperCase()}</span>
                <span className="picker-option-text">
                  <b>{m.name}</b>
                  <small>{m.email} · {m.role.replace(/_/g, " ")}</small>
                </span>
                {value === m.userId && <Check size={14} style={{ marginLeft: "auto" }} />}
              </button>
            ))}
            {filtered.length === 0 && (
              <div style={{ padding: 10, fontSize: 11, color: "var(--muted)", textAlign: "center" }}>
                No matching members
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

