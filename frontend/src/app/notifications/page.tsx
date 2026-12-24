"use client";

import Link from "next/link";
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  ApiError,
  api,
  errorMessage,
  type NotificationPreferences,
  type NotificationSettings,
  type NotificationTopicPreference,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type TopicKey = keyof NotificationPreferences;
type Channel = "email" | "push";

type TopicDefinition = {
  key: TopicKey;
  title: string;
  description: string;
  emailHint: string;
  pushHint: string;
};

const TOPICS: TopicDefinition[] = [
  {
    key: "reminders",
    title: "Напоминания",
    description: "Сроки напоминаний о питомце — владельцу и участникам семьи.",
    emailHint: "Письмо со сроком и ссылкой на напоминания.",
    pushHint: "Push на подключённых устройствах.",
  },
  {
    key: "lostPets",
    title: "Потеряшки",
    description: "Новые объявления о потеряшках в вашем городе.",
    emailHint: "Письмо с кратким описанием и ссылкой на ленту.",
    pushHint: "Push с районом и кратким описанием.",
  },
  {
    key: "moderation",
    title: "Модерация",
    description: "Решения модерации по вашим публикациям и апелляциям.",
    emailHint: "Письмо с решением и причиной отклонения.",
    pushHint: "Push с результатом проверки или апелляции.",
  },
  {
    key: "community",
    title: "Жизнь сообщества",
    description: "Новые публикации в городском сообществе (по умолчанию выключено).",
    emailHint: "Письмо с анонсом нового поста.",
    pushHint: "Push с коротким анонсом поста.",
  },
];

const DEFAULT_PREFERENCES: NotificationPreferences = {
  reminders: { email: true, push: true },
  lostPets: { email: true, push: true },
  moderation: { email: true, push: true },
  community: { email: false, push: false },
};

type PushEnvironment = {
  supported: boolean;
  permission: NotificationPermission | "unsupported";
  subscribed: boolean;
};

function preferencesOf(settings: NotificationPreferences): NotificationPreferences {
  return {
    reminders: { ...settings.reminders },
    lostPets: { ...settings.lostPets },
    moderation: { ...settings.moderation },
    community: { ...settings.community },
  };
}

function samePreferences(a: NotificationPreferences, b: NotificationPreferences): boolean {
  return TOPICS.every(
    (topic) => a[topic.key].email === b[topic.key].email && a[topic.key].push === b[topic.key].push,
  );
}

function pushSupported(): boolean {
  return (
    typeof window !== "undefined" &&
    "serviceWorker" in navigator &&
    "PushManager" in window &&
    typeof Notification !== "undefined"
  );
}

function urlBase64ToUint8Array(base64String: string): Uint8Array<ArrayBuffer> {
  const padding = "=".repeat((4 - (base64String.length % 4)) % 4);
  const base64 = (base64String + padding).replace(/-/g, "+").replace(/_/g, "/");
  const raw = window.atob(base64);
  const buffer = new ArrayBuffer(raw.length);
  const output = new Uint8Array(buffer);
  for (let i = 0; i < raw.length; i += 1) {
    output[i] = raw.charCodeAt(i);
  }
  return output;
}

export default function NotificationsPage() {
  const { token, profile } = useAuth();
  const authToken = token;

  const [settings, setSettings] = useState<NotificationSettings | null>(null);
  const [status, setStatus] = useState<LoadStatus>(authToken ? "loading" : "idle");
  const [loadError, setLoadError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [saved, setSaved] = useState<NotificationPreferences>(DEFAULT_PREFERENCES);
  const [draft, setDraft] = useState<NotificationPreferences>(DEFAULT_PREFERENCES);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [saveNotice, setSaveNotice] = useState<string | null>(null);

  const [pushEnv, setPushEnv] = useState<PushEnvironment>({
    supported: false,
    permission: "default",
    subscribed: false,
  });
  const [pushEnvChecked, setPushEnvChecked] = useState(false);
  const [pushPending, setPushPending] = useState(false);
  const [pushError, setPushError] = useState<string | null>(null);
  const [pushNotice, setPushNotice] = useState<string | null>(null);
  const [deleteAllOpen, setDeleteAllOpen] = useState(false);
  const [deleteAllPending, setDeleteAllPending] = useState(false);

  const dirty = !samePreferences(draft, saved);

  useEffect(() => {
    if (!authToken) return;
    let cancelled = false;
    api.getNotificationSettings(authToken)
      .then((data) => {
        if (cancelled) return;
        const next = preferencesOf(data);
        setSettings(data);
        setSaved(next);
        setDraft(next);
        setStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setLoadError(errorMessage(cause));
        setStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [authToken, reloadKey]);

  const pushConfigured = Boolean(settings?.push.configured);

  useEffect(() => {
    if (!authToken || !pushConfigured) return;
    let cancelled = false;
    async function inspect() {
      if (!pushSupported()) {
        if (!cancelled) {
          setPushEnv({ supported: false, permission: "unsupported", subscribed: false });
          setPushEnvChecked(true);
        }
        return;
      }
      let subscribed = false;
      try {
        const registration = await navigator.serviceWorker.getRegistration();
        const subscription = registration ? await registration.pushManager.getSubscription() : null;
        subscribed = Boolean(subscription);
      } catch {
        subscribed = false;
      }
      if (!cancelled) {
        setPushEnv({
          supported: true,
          permission: Notification.permission,
          subscribed,
        });
        setPushEnvChecked(true);
      }
    }
    void inspect();
    return () => {
      cancelled = true;
    };
  }, [authToken, pushConfigured]);

  const refreshPushInfo = useCallback(async () => {
    if (!authToken) return;
    try {
      const latest = await api.getNotificationSettings(authToken);
      setSettings((previous) => (previous ? { ...previous, push: latest.push } : previous));
    } catch {
      // Keep the last known push counts; the next reload refreshes them.
    }
  }, [authToken]);

  function toggleTopic(topic: TopicKey, channel: Channel) {
    setDraft((previous) => ({
      ...previous,
      [topic]: {
        ...previous[topic],
        [channel]: !previous[topic][channel],
      },
    }));
    setSaveError(null);
    setSaveNotice(null);
  }

  function resetDraft() {
    setDraft(preferencesOf(saved));
    setSaveError(null);
    setSaveNotice(null);
  }

  async function onSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!authToken || saving || !dirty) return;
    setSaving(true);
    setSaveError(null);
    setSaveNotice(null);
    try {
      const updated = await api.updateNotificationPreferences(authToken, draft);
      const next = preferencesOf(updated);
      setSettings(updated);
      setSaved(next);
      setDraft(next);
      setSaveNotice("Настройки уведомлений сохранены.");
    } catch (cause) {
      setSaveError(errorMessage(cause));
    } finally {
      setSaving(false);
    }
  }

  function pushFailureMessage(cause: unknown): string {
    if (cause instanceof ApiError) return errorMessage(cause);
    if (cause instanceof Error && cause.message) return cause.message;
    return errorMessage(cause);
  }

  async function onEnablePush() {
    if (!authToken || !settings || pushPending) return;
    setPushPending(true);
    setPushError(null);
    setPushNotice(null);
    try {
      if (!pushSupported()) {
        throw new Error("Браузер не поддерживает Web Push. Email-уведомления продолжат приходить.");
      }
      const permission = await Notification.requestPermission();
      setPushEnv((previous) => ({ ...previous, permission }));
      if (permission !== "granted") {
        throw new Error(
          "Разрешение на уведомления не выдано. Разрешите уведомления для Doghood в настройках браузера и попробуйте снова.",
        );
      }
      const publicKey = settings.push.vapidPublicKey;
      if (!publicKey) {
        throw new Error("Сервер не передал публичный VAPID-ключ. Попробуйте позже.");
      }
      let registration = await navigator.serviceWorker.getRegistration();
      if (!registration) {
        registration = await navigator.serviceWorker.register("/sw.js");
      }
      registration = await navigator.serviceWorker.ready;
      let subscription = await registration.pushManager.getSubscription();
      if (!subscription) {
        subscription = await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: urlBase64ToUint8Array(publicKey),
        });
      }
      const json = subscription.toJSON();
      const endpoint = json.endpoint ?? subscription.endpoint;
      const p256dh = json.keys?.p256dh;
      const auth = json.keys?.auth;
      if (!endpoint || !p256dh || !auth) {
        throw new Error("Браузер не вернул параметры push-подписки. Обновите страницу и попробуйте снова.");
      }
      await api.subscribePush(authToken, { endpoint, p256dh, auth });
      setPushEnv((previous) => ({ ...previous, subscribed: true, permission: "granted" }));
      setPushNotice("Push-уведомления подключены на этом устройстве.");
      await refreshPushInfo();
    } catch (cause) {
      setPushError(pushFailureMessage(cause));
    } finally {
      setPushPending(false);
    }
  }

  async function onDisablePush() {
    if (!authToken || pushPending) return;
    setPushPending(true);
    setPushError(null);
    setPushNotice(null);
    try {
      let endpoint: string | undefined;
      let browserSubscription: PushSubscription | null = null;
      if (pushSupported()) {
        try {
          const registration = await navigator.serviceWorker.getRegistration();
          browserSubscription = registration ? await registration.pushManager.getSubscription() : null;
          endpoint = browserSubscription?.endpoint;
        } catch {
          browserSubscription = null;
        }
      }
      await api.unsubscribePush(authToken, endpoint);
      if (browserSubscription) {
        try {
          await browserSubscription.unsubscribe();
        } catch {
          // The server subscription is already gone; the browser copy will expire.
        }
      }
      setPushEnv((previous) => ({ ...previous, subscribed: false }));
      setPushNotice("Push-уведомления отключены на этом устройстве.");
      await refreshPushInfo();
    } catch (cause) {
      setPushError(pushFailureMessage(cause));
    } finally {
      setPushPending(false);
    }
  }

  async function onDeleteAllPush() {
    if (!authToken || deleteAllPending) return;
    setDeleteAllPending(true);
    setPushError(null);
    setPushNotice(null);
    try {
      await api.unsubscribePush(authToken);
      if (pushSupported()) {
        try {
          const registration = await navigator.serviceWorker.getRegistration();
          const subscription = registration ? await registration.pushManager.getSubscription() : null;
          if (subscription) await subscription.unsubscribe();
        } catch {
          // Server-side removal already succeeded.
        }
      }
      setPushEnv((previous) => ({ ...previous, subscribed: false }));
      setDeleteAllOpen(false);
      setPushNotice("Все push-подписки удалены.");
      await refreshPushInfo();
    } catch (cause) {
      setPushError(pushFailureMessage(cause));
    } finally {
      setDeleteAllPending(false);
    }
  }

  if (!authToken) {
    return (
      <Screen title="Уведомления" subtitle="Письма и push-уведомления Doghood">
        <StatePanel
          kind="empty"
          title="Войдите в аккаунт"
          description="Настройки уведомлений привязаны к аккаунту. Войдите, чтобы выбрать темы и каналы."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (status === "loading" || status === "idle" || (status === "ready" && !settings)) {
    return (
      <Screen title="Уведомления" subtitle="Письма и push-уведомления Doghood">
        <StatePanel
          kind="loading"
          title="Загружаем настройки уведомлений"
          description="Проверяем предпочтения и push-подписки."
        />
      </Screen>
    );
  }

  if (status === "error" || !settings) {
    return (
      <Screen title="Уведомления" subtitle="Письма и push-уведомления Doghood">
        <div className="notifications-stack">
          <StatePanel
            kind="error"
            title="Не удалось загрузить настройки"
            description={loadError ?? "Попробуйте обновить страницу чуть позже."}
          />
          <div className="form-actions">
            <button
              className="button button--secondary"
              type="button"
              onClick={() => {
                setStatus("loading");
                setLoadError(null);
                setReloadKey((key) => key + 1);
              }}
            >
              Повторить
            </button>
          </div>
        </div>
      </Screen>
    );
  }

  const subscriptionCount = settings.push.subscriptions;

  return (
    <Screen title="Уведомления" subtitle="Письма и push-уведомления Doghood">
      <div className="notifications-stack">
        {profile && (!profile.onboardingCompleted || !profile.city) ? (
          <section className="card notifications-intro" aria-labelledby="notifications-onboarding-title">
            <h2 className="section-title" id="notifications-onboarding-title">
              Профиль ещё не завершён
            </h2>
            <p className="form-hint">
              Настройки можно сохранить сейчас, но уведомления о потеряшках и жизни
              сообщества зависят от города в профиле.
            </p>
            <div className="form-actions">
              <Link className="button button--secondary" href="/onboarding">
                Завершить профиль
              </Link>
            </div>
          </section>
        ) : null}

        <section className="card notifications-intro" aria-labelledby="notifications-intro-title">
          <h2 className="section-title" id="notifications-intro-title">
            Как приходят уведомления
          </h2>
          <p className="form-hint">
            Служебные письма — подтверждение email, приглашения в семью и удаление
            аккаунта — приходят всегда. Остальные уведомления можно отдельно включать
            для email и Web Push по каждой теме.
          </p>
        </section>

        <section className="card notifications-push" aria-labelledby="notifications-push-title">
          <div>
            <h2 className="section-title" id="notifications-push-title">
              Push на этом устройстве
            </h2>
            {!settings.push.configured ? (
              <p className="form-hint">
                Push-уведомления пока не настроены на сервере: не заданы VAPID-ключи.
                Email продолжает работать, а выбранные ниже push-настройки можно
                сохранить заранее.
              </p>
            ) : !pushEnvChecked ? (
              <p className="form-hint" role="status">
                Проверяем поддержку push в браузере…
              </p>
            ) : !pushEnv.supported ? (
              <p className="form-hint">
                Этот браузер не поддерживает Web Push. Email-уведомления продолжат
                приходить, а push-настройки ниже можно сохранить для другого устройства.
              </p>
            ) : (
              <p className="form-hint">
                Подключение запросит разрешение браузера на уведомления. Сейчас
                сохранено push-подписок: {subscriptionCount}.
              </p>
            )}
          </div>

          {settings.push.configured && pushEnvChecked && pushEnv.supported ? (
            <>
              {pushEnv.permission === "denied" ? (
                <p className="form-error" role="alert">
                  Уведомления запрещены в настройках браузера. Разрешите их для Doghood
                  и обновите страницу.
                </p>
              ) : null}
              <div className="form-actions">
                {pushEnv.subscribed ? (
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={onDisablePush}
                    disabled={pushPending || deleteAllPending}
                  >
                    {pushPending ? "Отключаем…" : "Отключить push на этом устройстве"}
                  </button>
                ) : (
                  <button
                    className="button button--primary"
                    type="button"
                    onClick={onEnablePush}
                    disabled={pushPending || deleteAllPending || pushEnv.permission === "denied"}
                  >
                    {pushPending ? "Подключаем…" : "Подключить push на этом устройстве"}
                  </button>
                )}
              </div>
            </>
          ) : !settings.push.configured || !pushEnvChecked || !pushEnv.supported ? (
            <div className="form-actions">
              <button className="button button--primary" type="button" disabled>
                Подключить push на этом устройстве
              </button>
            </div>
          ) : null}

          {subscriptionCount > 0 ? (
            deleteAllOpen ? (
              <div className="form-actions">
                <button
                  className="button button--danger"
                  type="button"
                  onClick={onDeleteAllPush}
                  disabled={deleteAllPending || pushPending}
                >
                  {deleteAllPending ? "Удаляем…" : "Да, удалить все push-подписки"}
                </button>
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={() => setDeleteAllOpen(false)}
                  disabled={deleteAllPending || pushPending}
                >
                  Отмена
                </button>
              </div>
            ) : (
              <div className="form-actions">
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={() => setDeleteAllOpen(true)}
                  disabled={deleteAllPending || pushPending}
                >
                  Удалить все push-подписки ({subscriptionCount})
                </button>
              </div>
            )
          ) : null}

          {pushNotice ? (
            <p className="success-note" role="status">
              {pushNotice}
            </p>
          ) : null}
          {pushError ? (
            <p className="form-error" role="alert">
              {pushError}
            </p>
          ) : null}
        </section>

        <form className="notifications-form" onSubmit={onSave} noValidate>
          <section className="notifications-topics" aria-labelledby="notifications-topics-title">
            <h2 className="section-title" id="notifications-topics-title">
              Темы и каналы
            </h2>
            <p className="form-hint">
              Изменения применяются после сохранения. Push доставляется только на
              подключённые устройства, email — на адрес аккаунта.
            </p>
            {TOPICS.map((topic) => {
              const preference: NotificationTopicPreference = draft[topic.key];
              return (
                <fieldset key={topic.key} className="card notifications-topic">
                  <legend className="notifications-topic__title">{topic.title}</legend>
                  <p className="form-hint">{topic.description}</p>
                  <div className="notifications-topic__channels">
                    <label className="checkbox-field">
                      <input
                        type="checkbox"
                        checked={preference.email}
                        disabled={saving}
                        aria-label={`Email: ${topic.title}`}
                        onChange={() => toggleTopic(topic.key, "email")}
                      />
                      <span>
                        <strong>Email</strong>
                        <span className="form-hint">{topic.emailHint}</span>
                      </span>
                    </label>
                    <label className="checkbox-field">
                      <input
                        type="checkbox"
                        checked={preference.push}
                        disabled={saving}
                        aria-label={`Push: ${topic.title}`}
                        onChange={() => toggleTopic(topic.key, "push")}
                      />
                      <span>
                        <strong>Push</strong>
                        <span className="form-hint">{topic.pushHint}</span>
                      </span>
                    </label>
                  </div>
                </fieldset>
              );
            })}
          </section>

          {saveError ? (
            <p className="form-error" role="alert">
              {saveError}
            </p>
          ) : null}
          {saveNotice ? (
            <p className="success-note" role="status">
              {saveNotice}
            </p>
          ) : null}
          <div className="form-actions">
            <button className="button button--primary" type="submit" disabled={saving || !dirty}>
              {saving ? "Сохраняем…" : "Сохранить настройки"}
            </button>
            <button
              className="button button--secondary"
              type="button"
              onClick={resetDraft}
              disabled={saving || !dirty}
            >
              Сбросить изменения
            </button>
            <Link className="button button--secondary" href="/profile">
              В профиль
            </Link>
          </div>
        </form>
      </div>
    </Screen>
  );
}
