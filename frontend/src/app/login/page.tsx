"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { ApiError, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

export default function LoginPage() {
  const router = useRouter();
  const { signIn } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [unverifiedEmail, setUnverifiedEmail] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    setUnverifiedEmail(null);

    try {
      const response = await signIn(email, password);
      const rawNext = new URLSearchParams(window.location.search).get("next") ?? "";
      const safeNext =
        rawNext.startsWith("/") && !rawNext.startsWith("//") && !rawNext.startsWith("/\\")
          ? rawNext
          : null;
      if (!response.profile.onboardingCompleted) {
        router.push("/onboarding");
      } else {
        router.push(safeNext ?? "/");
      }
    } catch (cause) {
      setError(errorMessage(cause));
      if (cause instanceof ApiError && cause.code === "email_not_verified") {
        setUnverifiedEmail(email.trim());
      }
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Вход" subtitle="Продолжайте там, где остановились">
      <div className="auth-card card">
        <form onSubmit={onSubmit} noValidate>
          <div className="form-field">
            <label htmlFor="login-email">Email</label>
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              required
            />
          </div>
          <div className="form-field">
            <label htmlFor="login-password">Пароль</label>
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              required
            />
          </div>
          <p className="form-hint">
            <Link href="/forgot-password">Забыли пароль?</Link>
          </p>

          {error ? <p className="form-error" role="alert">{error}</p> : null}
          {unverifiedEmail ? (
            <p className="form-hint">
              <Link href={`/verify-email?email=${encodeURIComponent(unverifiedEmail)}`}>
                Отправить письмо для подтверждения ещё раз
              </Link>
            </p>
          ) : null}

          <button className="button button--primary" type="submit" disabled={pending}>
            {pending ? "Входим…" : "Войти"}
          </button>
        </form>
        <p className="auth-card__footer">
          Нет аккаунта? <Link href="/register">Зарегистрироваться</Link>
        </p>
      </div>
    </Screen>
  );
}
