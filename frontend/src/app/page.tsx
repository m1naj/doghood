"use client";

import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { useAuth } from "@/lib/auth-store";

export default function HomePage() {
  const { token, profile } = useAuth();
  const needsOnboarding = Boolean(token && profile && !profile.onboardingCompleted);

  return (
    <Screen title="Добрый день" subtitle="Ваш день с собакой">
      {needsOnboarding ? (
        <StatePanel
          kind="disabled"
          title="Настройте профиль"
          description="Выберите город и язык — затем здесь появятся напоминания."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      ) : (
        <StatePanel
          kind="empty"
          title="Напоминаний пока нет"
          description="Добавьте профиль собаки — здесь появятся напоминания о прививках и обработках."
          action={{
            href: token ? "/dog" : "/login",
            label: token ? "Открыть профиль собаки" : "Войти",
          }}
        />
      )}
    </Screen>
  );
}
