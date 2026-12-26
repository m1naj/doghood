import type { ReactNode } from "react";

type ScreenProps = {
  title: string;
  subtitle?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
};

export function Screen({ title, subtitle, action, children, className }: ScreenProps) {
  return (
    <section
      aria-labelledby="screen-title"
      className={className ? `screen ${className}` : "screen"}
    >
      <header className="screen-header">
        <div className="screen-header__text">
          <h1 className="screen-title" id="screen-title">
            {title}
          </h1>
          {subtitle ? <p className="screen-subtitle">{subtitle}</p> : null}
        </div>
        {action ? <div className="screen-header__action">{action}</div> : null}
      </header>
      {children}
    </section>
  );
}
