"use client";

import { useState } from "react";
import { ApiError, api, errorMessage } from "@/lib/api";

type BlockAuthorActionProps = {
  token: string;
  postId: string;
  onBlocked: (message: string) => void;
};

export function BlockAuthorAction({ token, postId, onBlocked }: BlockAuthorActionProps) {
  const [open, setOpen] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) {
    return (
      <button
        type="button"
        className="button button--secondary"
        onClick={() => {
          setError(null);
          setOpen(true);
        }}
      >
        Заблокировать автора
      </button>
    );
  }

  async function confirmBlock(): Promise<void> {
    setPending(true);
    setError(null);
    try {
      await api.createBlock(token, { targetType: "COMMUNITY_POST", targetId: postId });
      onBlocked("Автор публикации заблокирован. Его публикации скрыты из вашей ленты.");
    } catch (cause) {
      if (cause instanceof ApiError && cause.code === "block_already_exists") {
        onBlocked("Автор уже был заблокирован — его публикации скрыты из вашей ленты.");
        return;
      }
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="block-confirm" role="group" aria-label="Подтверждение блокировки автора">
      <p className="form-hint">
        Скрыть публикации этого автора из вашей ленты? Вы тоже перестанете быть видимы
        для него в сообществе.
      </p>
      {error ? (
        <p className="form-error" role="alert">
          {error}
        </p>
      ) : null}
      <div className="form-actions">
        <button
          type="button"
          className="button button--primary"
          onClick={confirmBlock}
          disabled={pending}
        >
          {pending ? "Блокируем…" : "Заблокировать"}
        </button>
        <button
          type="button"
          className="button button--secondary"
          onClick={() => {
            setOpen(false);
            setError(null);
          }}
          disabled={pending}
        >
          Отмена
        </button>
      </div>
    </div>
  );
}
