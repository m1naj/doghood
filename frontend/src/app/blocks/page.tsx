"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type BlockedAuthor } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { blockTargetLabel } from "@/lib/community-format";
import { formatDateTime } from "@/lib/moderation-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";

export default function BlocksPage() {
  const { token, profile } = useAuth();
  const [items, setItems] = useState<BlockedAuthor[]>([]);
  const [status, setStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [unblockingId, setUnblockingId] = useState<string | null>(null);
  const [actionErrors, setActionErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api
      .getBlocks(token)
      .then((list) => {
        if (cancelled) return;
        setItems(list);
        setStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setStatus("error");
      });
    return () => {
      cancelled = true;
    };
  }, [token, reloadKey]);

  if (!token) {
    return (
      <Screen title="Заблокированные авторы" subtitle="Скрытые публикации в сообществе">
        <StatePanel
          kind="empty"
          title="Войдите в аккаунт"
          description="После входа здесь появится список авторов, чьи публикации скрыты из вашей ленты сообщества."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Заблокированные авторы" subtitle="Скрытые публикации в сообществе">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  const authToken = token;

  function retry(): void {
    setStatus("loading");
    setError(null);
    setReloadKey((key) => key + 1);
  }

  async function unblock(blockId: string): Promise<void> {
    setUnblockingId(blockId);
    setNotice(null);
    setActionErrors((previous) => {
      const next = { ...previous };
      delete next[blockId];
      return next;
    });
    try {
      await api.deleteBlock(authToken, blockId);
      setItems((previous) => previous.filter((item) => item.id !== blockId));
      setNotice("Пользователь разблокирован. Его публикации снова видны в ленте сообщества.");
    } catch (cause) {
      setActionErrors((previous) => ({ ...previous, [blockId]: errorMessage(cause) }));
    } finally {
      setUnblockingId(null);
    }
  }

  return (
    <Screen title="Заблокированные авторы" subtitle="Скрытые публикации в сообществе">
      <div className="blocks-page">
        <div className="place-toolbar">
          <p className="form-hint">
            Вы не видите публикации этих авторов в городской ленте сообщества, а они не
            видят ваши. Разблокировка сразу вернёт публикации в ленту. Блокировка
            действует только в сообществе и не влияет на потеряшек, отзывы и карточки
            собак.
          </p>
          <Link className="button button--secondary" href="/community">
            Открыть сообщество
          </Link>
        </div>

        {notice ? (
          <p className="success-note" role="status">
            {notice}
          </p>
        ) : null}

        {status === "idle" || status === "loading" ? (
          <StatePanel
            kind="loading"
            title="Загружаем блокировки"
            description="Подождите немного."
          />
        ) : null}

        {status === "error" ? (
          <>
            <StatePanel
              kind="error"
              title="Не удалось загрузить блокировки"
              description={error ?? "Попробуйте ещё раз."}
            />
            <div className="section-actions">
              <button type="button" className="button button--secondary" onClick={retry}>
                Повторить
              </button>
            </div>
          </>
        ) : null}

        {status === "ready" && items.length === 0 ? (
          <StatePanel
            kind="empty"
            title="Вы никого не блокировали"
            description="Авторов можно заблокировать из ленты сообщества — их публикации исчезнут из вашей ленты, а ваши — из их ленты."
            action={{ href: "/community", label: "Открыть сообщество" }}
          />
        ) : null}

        {status === "ready" && items.length > 0 ? (
          <section className="block-list" aria-label="Заблокированные авторы">
            {items.map((item) => {
              const rowError = actionErrors[item.id];
              const pending = unblockingId === item.id;
              return (
                <article key={item.id} className="block-row card">
                  <div>
                    <h2 className="block-row__title">{blockTargetLabel(item.targetType)}</h2>
                    <p className="block-row__meta">
                      Заблокирован: {formatDateTime(item.createdAt)}
                    </p>
                    <p className="form-hint">
                      Публикации этого автора скрыты из вашей ленты; ваши публикации также
                      скрыты от него.
                    </p>
                  </div>
                  {rowError ? (
                    <p className="form-error" role="alert">
                      {rowError}
                    </p>
                  ) : null}
                  <div className="form-actions">
                    <button
                      type="button"
                      className="button button--secondary"
                      onClick={() => unblock(item.id)}
                      disabled={unblockingId !== null}
                    >
                      {pending ? "Разблокируем…" : "Разблокировать"}
                    </button>
                  </div>
                </article>
              );
            })}
          </section>
        ) : null}
      </div>
    </Screen>
  );
}
