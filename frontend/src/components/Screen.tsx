import type { ReactNode } from "react";

type ScreenProps = {
  title: string;
  subtitle?: string;
  children: ReactNode;
};

export function Screen({ title, subtitle, children }: ScreenProps) {
  return (
    <section aria-labelledby="screen-title">
      <header className="screen-header">
        <h1 className="screen-title" id="screen-title">
          {title}
        </h1>
        {subtitle ? <p className="screen-subtitle">{subtitle}</p> : null}
      </header>
      {children}
    </section>
  );
}
