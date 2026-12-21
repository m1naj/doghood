import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { BottomNav } from "@/components/BottomNav";
import { ServiceWorkerRegistrar } from "@/components/ServiceWorkerRegistrar";
import { AuthProvider } from "@/lib/auth-store";
import "./globals.css";
import "../design-system/tokens.css";
import "../design-system/ui.css";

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
  themeColor: "#f7f7f5",
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html lang="ru">
      <body>
        <AuthProvider>
          <div className="app-shell">
            <main className="app-main">{children}</main>
            <BottomNav />
          </div>
        </AuthProvider>
        <ServiceWorkerRegistrar />
      </body>
    </html>
  );
}
