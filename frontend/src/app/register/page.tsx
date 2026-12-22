"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

export default function RegisterPage() {
  const router = useRouter();
  const { signUp } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);

    try {
      const response = await signUp(email, password);
      if (response.verificationSent) {
        router.push(`/verify-email?email=${encodeURIComponent(response.email)}&sent=1`);
      } else {
        router.push("/verify-email");
      }
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Регистрация" subtitle="Один аккаунт для владельца и питомцев">
      <div className="auth-card card">
        <form onSubmit={onSubmit} noValidate>
          <div className="form-field">
            <label htmlFor="register-email">Email</label>
            <input
              id="register-email"
              name="email"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              required
            />
          </div>
          <div className="form-field">
            <label htmlFor="register-password">Пароль</label>
            <input
              id="register-password"
              name="password"
              type="password"
              autoComplete="new-password"
              minLength={8}
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              required
            />
            <p className="form-hint">Минимум 8 символов.</p>
          </div>

          {error ? <p className="form-error" role="alert">{error}</p> : null}

          <button className="button button--primary" type="submit" disabled={pending}>
            {pending ? "Создаём аккаунт…" : "Создать аккаунт"}
          </button>
          <p className="form-hint">
            После регистрации мы отправим письмо для подтверждения email.
          </p>
        </form>
        <p className="auth-card__footer">
          Уже есть аккаунт? <Link href="/login">Войти</Link>
        </p>
      </div>
    </Screen>
  );
}
