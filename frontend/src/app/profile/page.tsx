"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { useAuth } from "@/lib/auth-store";

export default function ProfilePage() {
  const router = useRouter();
  const { token, profile, signOut } = useAuth();
  const [pending, setPending] = useState(false);

  if (!token) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel
          kind="empty"
          title="Войдите в аккаунт"
          description="После входа здесь появятся город, язык и настройки приватности."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (!profile.onboardingCompleted || !profile.city) {
    return (
      <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
        <StatePanel
          kind="disabled"
          title="Выберите город"
          description="Без города мы не сможем показывать релевантные места и напоминания."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  async function onLogout() {
    setPending(true);
    try {
      await signOut();
      router.push("/");
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Профиль" subtitle="Аккаунт, семья и приватность">
      <div className="profile-card card">
        <dl className="profile-list">
          <div className="profile-list__row">
            <dt>Email</dt>
            <dd>{profile.email}</dd>
          </div>
          <div className="profile-list__row">
            <dt>Город</dt>
            <dd>
              {profile.city.name}
              {profile.city.demo ? <span className="badge">демо</span> : null}
            </dd>
          </div>
          <div className="profile-list__row">
            <dt>Язык</dt>
            <dd>Русский</dd>
          </div>
        </dl>
        <button className="button button--secondary" type="button" onClick={onLogout} disabled={pending}>
          {pending ? "Выходим…" : "Выйти"}
        </button>
      </div>
    </Screen>
  );
}
