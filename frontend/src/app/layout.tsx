import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { AppSidebar } from "@/components/AppSidebar";
import { AppTopbar } from "@/components/AppTopbar";
import { BottomNav } from "@/components/BottomNav";
import { ServiceWorkerRegistrar } from "@/components/ServiceWorkerRegistrar";
import { AuthProvider } from "@/lib/auth-store";
import { ThemeProvider } from "@/lib/theme-store";
import "./globals.css";
import "../design-system/tokens.css";
import "../design-system/ui.css";
import "../design-system/redesign.css";
import "../design-system/prototype.css";

const themeBootScript = `(function(){try{var t=localStorage.getItem('doghood-theme');var p=t==='light'||t==='dark'||t==='system'?t:'system';var d=p==='dark'||(p==='system'&&window.matchMedia('(prefers-color-scheme: dark)').matches);var e=document.documentElement;e.dataset.theme=d?'dark':'light';e.dataset.themePreference=p;e.style.colorScheme=d?'dark':'light';}catch(e){}})();`;

export const metadata: Metadata = {
  title: "Doghood",
  description: "Doghood — daily companion for dog owners",
  manifest: "/manifest.webmanifest",
  icons: { icon: "/icon.svg" },
  appleWebApp: {
    capable: true,
    title: "Doghood",
    statusBarStyle: "default",
  },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#F4F6F3",
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html lang="ru" suppressHydrationWarning data-scroll-behavior="smooth">
      <head>
        <script dangerouslySetInnerHTML={{ __html: themeBootScript }} />
      </head>
      <body>
        <ThemeProvider>
          <AuthProvider>
            <div className="app-shell">
              <AppTopbar />
              <div className="app-frame">
                <AppSidebar />
                <main className="app-main">{children}</main>
              </div>
              <footer className="footer-note" aria-hidden="true">
                Doghood — спокойный цифровой дом для собаки и её семьи
              </footer>
              <BottomNav />
            </div>
          </AuthProvider>
        </ThemeProvider>
        <ServiceWorkerRegistrar />
      </body>
    </html>
  );
}
