import Link from "next/link";

type StatePanelProps = {
  kind: "empty" | "error" | "loading" | "disabled";
  title: string;
  description: string;
  action?: { href: string; label: string };
};

export function StatePanel({ kind, title, description, action }: StatePanelProps) {
  return (
    <div
      className={`state-panel state-panel--${kind}`}
      role={kind === "error" ? "alert" : undefined}
      aria-busy={kind === "loading" ? true : undefined}
      aria-live={kind === "loading" ? "polite" : undefined}
    >
      {kind === "loading" ? <div className="state-panel__skeleton" aria-hidden="true" /> : null}
      <h2 className="state-panel__title">{title}</h2>
      <p className="state-panel__description">{description}</p>
      {action ? (
        <Link className="state-panel__action" href={action.href}>
          {action.label}
        </Link>
      ) : null}
    </div>
  );
}
