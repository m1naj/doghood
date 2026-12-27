"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { api, errorMessage } from "@/lib/api";

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [accepted, setAccepted] = useState(false);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const normalized = email.trim();
    if (!normalized) {
      setError("Укажите email, на который зарегистрирован аккаунт.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      await api.forgotPassword(normalized);
      setAccepted(true);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Восстановление пароля" subtitle="Отправим ссылку на подтверждённый email">
      <div className="auth-card card">
        {accepted ? (
          <>
            <p className="success-note" role="status">
              Если аккаунт с таким email существует и email подтверждён, мы отправили
              письмо со ссылкой для восстановления. Ссылка действует 30 минут и
              используется один раз.
            </p>
            <p className="form-hint">
              Проверьте входящие и папку «Спам». Если письмо не пришло, проверьте, что
              email подтверждён, и попробуйте ещё раз позже.
            </p>
            <div className="section-actions">
              <Link className="button button--primary" href="/login">
                Вернуться ко входу
              </Link>
            </div>
          </>
        ) : (
          <form onSubmit={onSubmit} noValidate>
            <div className="form-field">
              <label htmlFor="forgot-email">Email</label>
              <input
                id="forgot-email"
                name="email"
                type="email"
                autoComplete="email"
                value={email}
                onChange={(event) => {
                  setEmail(event.target.value);
                  setError(null);
                }}
                required
              />
              <p className="form-hint">
                На этот адрес придёт одноразовая ссылка для задания нового пароля.
              </p>
            </div>

            {error ? (
              <p className="form-error" role="alert">
                {error}
              </p>
            ) : null}

            <button className="button button--primary" type="submit" disabled={pending}>
              {pending ? "Отправляем…" : "Отправить ссылку"}
            </button>
          </form>
        )}
        <p className="auth-card__footer">
          <Link href="/login">Вернуться ко входу</Link>
        </p>
      </div>
    </Screen>
  );
}
