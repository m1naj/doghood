"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { ApiError, api, errorMessage } from "@/lib/api";

function resetErrorMessage(cause: unknown): string {
  if (cause instanceof ApiError) {
    switch (cause.code) {
      case "invalid_password_reset_token":
        return "Ссылка для восстановления недействительна или истекла. Запросите новую.";
      case "password_unchanged":
        return "Новый пароль должен отличаться от текущего.";
      case "validation_error":
        return "Проверьте пароль: минимум 8 символов.";
      case "rate_limited":
        return "Слишком много попыток. Попробуйте позже.";
      default:
        break;
    }
  }
  return errorMessage(cause);
}

function ResetPasswordContent() {
  const searchParams = useSearchParams();
  const token = searchParams.get("token")?.trim() ?? "";
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (newPassword.length < 8) {
      setError("Новый пароль должен быть не короче 8 символов.");
      return;
    }
    if (newPassword !== confirmPassword) {
      setError("Пароли не совпадают.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      await api.resetPassword(token, newPassword);
      setNewPassword("");
      setConfirmPassword("");
      setDone(true);
    } catch (cause) {
      setError(resetErrorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  if (!token) {
    return (
      <div className="auth-card card">
        <StatePanel
          kind="error"
          title="Ссылка неполная"
          description="В ссылке для восстановления нет токена. Запросите новое письмо."
          action={{ href: "/forgot-password", label: "Запросить ссылку" }}
        />
      </div>
    );
  }

  if (done) {
    return (
      <div className="auth-card card">
        <p className="success-note" role="status">
          Пароль изменён. Все старые сеансы завершены — войдите с новым паролем.
        </p>
        <div className="section-actions">
          <Link className="button button--primary" href="/login">
            Войти
          </Link>
        </div>
      </div>
    );
  }

  return (
    <div className="auth-card card">
      <form onSubmit={onSubmit} noValidate>
        <div className="form-field">
          <label htmlFor="reset-new-password">Новый пароль</label>
          <input
            id="reset-new-password"
            name="newPassword"
            type="password"
            autoComplete="new-password"
            minLength={8}
            maxLength={128}
            value={newPassword}
            onChange={(event) => {
              setNewPassword(event.target.value);
              setError(null);
            }}
            required
          />
          <p className="form-hint">Минимум 8 символов.</p>
        </div>
        <div className="form-field">
          <label htmlFor="reset-confirm-password">Повторите новый пароль</label>
          <input
            id="reset-confirm-password"
            name="confirmPassword"
            type="password"
            autoComplete="new-password"
            minLength={8}
            maxLength={128}
            value={confirmPassword}
            onChange={(event) => {
              setConfirmPassword(event.target.value);
              setError(null);
            }}
            required
          />
        </div>

        {error ? (
          <p className="form-error" role="alert">
            {error}
          </p>
        ) : null}

        <button className="button button--primary" type="submit" disabled={pending}>
          {pending ? "Сохраняем…" : "Сохранить новый пароль"}
        </button>
      </form>
      <p className="auth-card__footer">
        <Link href="/forgot-password">Запросить новую ссылку</Link>
      </p>
    </div>
  );
}

export default function ResetPasswordPage() {
  return (
    <Screen title="Новый пароль" subtitle="Ссылка действует 30 минут и один раз">
      <Suspense
        fallback={
          <StatePanel
            kind="loading"
            title="Открываем форму"
            description="Подождите немного."
          />
        }
      >
        <ResetPasswordContent />
      </Suspense>
    </Screen>
  );
}
