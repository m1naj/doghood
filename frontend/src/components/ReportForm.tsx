"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import {
  api,
  errorMessage,
  type ReportReason,
  type ReportTargetType,
} from "@/lib/api";
import { REPORT_REASON_OPTIONS } from "@/lib/moderation-format";

type ReportFormProps = {
  token: string;
  targetType: ReportTargetType;
  targetId: string;
  /** Optional controlled visibility for embedding in an overflow menu. */
  open?: boolean;
  onOpenChange?: (open: boolean) => void;
  hideTrigger?: boolean;
};

export function ReportForm({
  token,
  targetType,
  targetId,
  open: controlledOpen,
  onOpenChange,
  hideTrigger = false,
}: ReportFormProps) {
  const [internalOpen, setInternalOpen] = useState(false);
  const [reason, setReason] = useState<ReportReason | "">("");
  const [comment, setComment] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const isOpen = controlledOpen === undefined ? internalOpen : controlledOpen;
  function setOpen(next: boolean): void {
    if (controlledOpen === undefined) {
      setInternalOpen(next);
    } else {
      onOpenChange?.(next);
    }
  }

  const fieldId = `${targetType}-${targetId}`;

  if (sent) {
    return (
      <p className="success-note report-form__sent" role="status">
        Жалоба отправлена на проверку администратору.
      </p>
    );
  }

  if (!isOpen) {
    if (hideTrigger) return null;
    return (
      <button
        type="button"
        className="button button--secondary report-form__toggle"
        onClick={() => setOpen(true)}
      >
        Пожаловаться
      </button>
    );
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!reason) {
      setError("Выберите причину жалобы.");
      return;
    }
    const trimmed = comment.trim();
    if (reason === "OTHER" && trimmed.length < 3) {
      setError("Опишите причину жалобы (минимум 3 символа).");
      return;
    }
    if (trimmed.length > 0 && (trimmed.length < 3 || trimmed.length > 500)) {
      setError("Комментарий должен содержать от 3 до 500 символов.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      await api.createReport(token, {
        targetType,
        targetId,
        reason,
        ...(trimmed ? { comment: trimmed } : {}),
      });
      setSent(true);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <form
      className="report-form"
      onSubmit={onSubmit}
      noValidate
      aria-label="Жалоба на публикацию"
    >
      <div className="form-field">
        <label htmlFor={`report-reason-${fieldId}`}>Причина жалобы</label>
        <select
          id={`report-reason-${fieldId}`}
          value={reason}
          onChange={(event) => {
            setReason(event.target.value as ReportReason | "");
            setError(null);
          }}
        >
          <option value="">Выберите причину</option>
          {REPORT_REASON_OPTIONS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      </div>
      <div className="form-field">
        <label htmlFor={`report-comment-${fieldId}`}>Комментарий (необязательно)</label>
        <textarea
          id={`report-comment-${fieldId}`}
          value={comment}
          maxLength={500}
          placeholder="Что именно нарушает правила?"
          onChange={(event) => {
            setComment(event.target.value);
            setError(null);
          }}
        />
      </div>
      <p className="form-hint">
        Жалоба уйдёт администратору. Для причины «Другая причина» комментарий обязателен.{" "}
        <Link href="/rules">Правила площадки</Link>.
      </p>
      {error ? (
        <p className="form-error" role="alert">
          {error}
        </p>
      ) : null}
      <div className="form-actions">
        <button className="button button--primary" type="submit" disabled={pending}>
          {pending ? "Отправляем…" : "Отправить жалобу"}
        </button>
        <button
          className="button button--secondary"
          type="button"
          disabled={pending}
          onClick={() => {
            setOpen(false);
            setError(null);
          }}
        >
          Отмена
        </button>
      </div>
    </form>
  );
}
