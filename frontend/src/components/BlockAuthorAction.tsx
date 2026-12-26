"use client";

import { useState } from "react";
import { ApiError, api, errorMessage, type BlockTargetType } from "@/lib/api";

type BlockAuthorActionProps = {
  token: string;
  targetType: BlockTargetType;
  targetId: string;
  onBlocked: (message: string) => void;
  confirmText?: string;
  successMessage?: string;
  /** Optional controlled visibility for embedding in an overflow menu. */
  open?: boolean;
  onOpenChange?: (open: boolean) => void;
  hideTrigger?: boolean;
};

const DEFAULT_CONFIRM_TEXT =
  "Скрыть публикации этого автора из вашей ленты? Вы тоже перестанете быть видимы для него в сообществе.";
const DEFAULT_SUCCESS_MESSAGE =
  "Автор публикации заблокирован. Его публикации скрыты из вашей ленты.";

export function BlockAuthorAction({
  token,
  targetType,
  targetId,
  onBlocked,
  confirmText = DEFAULT_CONFIRM_TEXT,
  successMessage = DEFAULT_SUCCESS_MESSAGE,
  open: controlledOpen,
  onOpenChange,
  hideTrigger = false,
}: BlockAuthorActionProps) {
  const [internalOpen, setInternalOpen] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const isOpen = controlledOpen === undefined ? internalOpen : controlledOpen;
  function setOpen(next: boolean): void {
    if (controlledOpen === undefined) {
      setInternalOpen(next);
    } else {
      onOpenChange?.(next);
    }
  }

  if (!isOpen) {
    if (hideTrigger) return null;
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
      await api.createBlock(token, { targetType, targetId });
      onBlocked(successMessage);
    } catch (cause) {
      if (cause instanceof ApiError && cause.code === "block_already_exists") {
        onBlocked("Автор уже был заблокирован — его публикации скрыты.");
        return;
      }
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="block-confirm" role="group" aria-label="Подтверждение блокировки автора">
      <p className="form-hint">{confirmText}</p>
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
