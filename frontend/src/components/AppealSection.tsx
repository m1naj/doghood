"use client";

import { useState, type FormEvent } from "react";
import {
  api,
  errorMessage,
  type Appeal,
  type AppealTargetType,
} from "@/lib/api";
import {
  APPEAL_STATUS_BADGE,
  appealStatusLabel,
  formatDateTime,
  rejectionReasonLabel,
} from "@/lib/moderation-format";

type AppealSectionProps = {
  token: string;
  targetType: AppealTargetType;
  targetId: string;
  rejectionReason: string | null;
  rejectionComment: string | null;
  moderatedAt: string | null;
  appeal: Appeal | null;
  onAppealCreated: (appeal: Appeal) => void;
};

/**
 * Author-visible rejection reason + single appeal form/status for a rejected
 * publication. The server enforces ownership, one appeal per publication and
 * the appeal window; this component only handles guidance and errors.
 */
export function AppealSection({
  token,
  targetType,
  targetId,
  rejectionReason,
  rejectionComment,
  moderatedAt,
  appeal,
  onAppealCreated,
}: AppealSectionProps) {
  const [text, setText] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const fieldId = `appeal-${targetType}-${targetId}`;

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmed = text.trim();
    if (trimmed.length < 10 || trimmed.length > 1000) {
      setError("Опишите, почему решение нужно пересмотреть (от 10 до 1000 символов).");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const created = await api.createAppeal(token, {
        targetType,
        targetId,
        text: trimmed,
      });
      onAppealCreated(created);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="appeal-section">
      <p className="rejection-note">
        <strong>Причина отклонения:</strong> {rejectionReasonLabel(rejectionReason)}
      </p>
      {rejectionComment ? (
        <p className="form-hint">Комментарий модератора: {rejectionComment}</p>
      ) : null}
      {moderatedAt ? (
        <p className="form-hint">Решение принято {formatDateTime(moderatedAt)}.</p>
      ) : null}

      {appeal ? (
        <div className="appeal-status" role="status">
          <p>
            <span className={APPEAL_STATUS_BADGE[appeal.status]}>
              {appealStatusLabel(appeal.status)}
            </span>
          </p>
          <p className="form-hint">Текст апелляции: {appeal.text}</p>
          <p className="form-hint">Подана {formatDateTime(appeal.createdAt)}.</p>
          {appeal.decidedAt ? (
            <p className="form-hint">
              Решение администратора: {formatDateTime(appeal.decidedAt)}
              {appeal.decisionNote ? ` · ${appeal.decisionNote}` : ""}
            </p>
          ) : (
            <p className="form-hint">Апелляцию рассматривает администратор.</p>
          )}
        </div>
      ) : (
        <form className="appeal-form" onSubmit={onSubmit} noValidate>
          <div className="form-field">
            <label htmlFor={fieldId}>Текст апелляции</label>
            <textarea
              id={fieldId}
              value={text}
              maxLength={1000}
              placeholder="Почему отклонение стоит пересмотреть?"
              onChange={(event) => {
                setText(event.target.value);
                setError(null);
              }}
            />
            <p className="form-hint">
              От 10 до 1000 символов. Апелляцию рассматривает администратор; подать её
              можно один раз в течение 14 дней после отклонения.
            </p>
          </div>
          {error ? (
            <p className="form-error" role="alert">
              {error}
            </p>
          ) : null}
          <div className="form-actions">
            <button className="button button--secondary" type="submit" disabled={pending}>
              {pending ? "Отправляем…" : "Подать апелляцию"}
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
