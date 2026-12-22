"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import {
  Suspense,
  useEffect,
  useRef,
  useState,
  type FormEvent,
} from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

type VerificationState = "verifying" | "verified" | "failed";

const GENERIC_SENT_MESSAGE =
  "Если аккаунт с таким email существует и ещё не подтверждён, мы отправили новое письмо. Проверьте входящие и папку «Спам».";

function ResendPanel({
  initialEmail,
  sentInitially,
}: {
  initialEmail: string;
  sentInitially: boolean;
}) {
  const [knownEmail, setKnownEmail] = useState(initialEmail);
  const [emailInput, setEmailInput] = useState("");
  const [announcedInitial, setAnnouncedInitial] = useState(
    Boolean(initialEmail) && sentInitially,
  );
  const [resent, setResent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function resend(email: string) {
    const normalized = email.trim();
    if (!normalized) {
      setError("Укажите email, на который зарегистрирован аккаунт.");
      return;
    }

    setPending(true);
    setError(null);
    try {
      await api.resendVerification(normalized);
      setKnownEmail(normalized);
      setEmailInput("");
      setAnnouncedInitial(false);
      setResent(true);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void resend(emailInput);
  }

  return (
    <div className="auth-card card verify-card">
      {knownEmail ? (
        <div className="verify-status" role="status" aria-live="polite">
          {announcedInitial ? (
            <p className="verify-status__text">
              Мы отправили письмо для подтверждения на{" "}
              <strong>{knownEmail}</strong>. Откройте ссылку из письма — она
              действует 24 часа.
            </p>
          ) : resent ? (
            <p className="verify-status__text">{GENERIC_SENT_MESSAGE}</p>
          ) : (
            <p className="verify-status__text">
              Подтвердите email <strong>{knownEmail}</strong>, чтобы войти в
              аккаунт. Если письмо не пришло, запросите его ещё раз.
            </p>
          )}
        </div>
      ) : (
        <p className="form-hint">
          Введите email, указанный при регистрации, и мы отправим новое письмо
          для подтверждения.
        </p>
      )}

      {!knownEmail ? (
        <form onSubmit={onSubmit} noValidate>
          <div className="form-field">
            <label htmlFor="verify-email-input">Email</label>
            <input
              id="verify-email-input"
              name="email"
              type="email"
              autoComplete="email"
              value={emailInput}
              onChange={(event) => {
                setEmailInput(event.target.value);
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

          <button
            className="button button--primary"
            type="submit"
            disabled={pending}
          >
            {pending ? "Отправляем…" : "Отправить письмо"}
          </button>
        </form>
      ) : (
        <div className="verify-actions">
          {error ? (
            <p className="form-error" role="alert">
              {error}
            </p>
          ) : null}
          <button
            className="button button--primary"
            type="button"
            disabled={pending}
            onClick={() => void resend(knownEmail)}
          >
            {pending ? "Отправляем…" : "Отправить письмо ещё раз"}
          </button>
          <p className="form-hint">
            Письмо может идти несколько минут. Если его нет, проверьте папку
            «Спам».
          </p>
        </div>
      )}

      <p className="auth-card__footer">
        Уже подтвердили email? <Link href="/login">Войти</Link>
      </p>
    </div>
  );
}

function VerifyEmailContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { verifyEmail } = useAuth();

  const rawToken = searchParams.get("token")?.trim() ?? "";
  const token = rawToken || null;
  const initialEmail = searchParams.get("email")?.trim() ?? "";
  const sentInitially = searchParams.get("sent") === "1";

  const [state, setState] = useState<VerificationState>("verifying");
  const [error, setError] = useState<string | null>(null);
  const startedToken = useRef<string | null>(null);

  useEffect(() => {
    if (!token) {
      startedToken.current = null;
      return;
    }
    // Verification tokens are single-use: guard against repeated effect runs.
    if (startedToken.current === token) {
      return;
    }
    startedToken.current = token;
    setState("verifying");
    setError(null);

    verifyEmail(token)
      .then((response) => {
        setState("verified");
        router.replace(
          response.profile.onboardingCompleted ? "/profile" : "/onboarding",
        );
      })
      .catch((cause) => {
        setState("failed");
        setError(errorMessage(cause));
      });
  }, [router, token, verifyEmail]);

  if (!token) {
    return (
      <Screen title="Подтверждение email" subtitle="Почти готово">
        <ResendPanel
          key={`${initialEmail}:${sentInitially ? "1" : "0"}`}
          initialEmail={initialEmail}
          sentInitially={sentInitially}
        />
      </Screen>
    );
  }

  if (state === "failed") {
    return (
      <Screen title="Подтверждение email" subtitle="Проверяем ссылку из письма">
        <StatePanel
          kind="error"
          title="Не удалось подтвердить email"
          description={error ?? "Ссылка подтверждения недействительна или истекла."}
          action={{ href: "/verify-email", label: "Запросить новое письмо" }}
        />
        <p className="auth-card__footer verify-error-footer">
          Уже подтвердили email? <Link href="/login">Войти</Link>
        </p>
      </Screen>
    );
  }

  if (state === "verified") {
    return (
      <Screen title="Подтверждение email" subtitle="Проверяем ссылку из письма">
        <div className="auth-card card verify-card">
          <p className="success-note" role="status">
            Email подтверждён. Переходим к следующему шагу…
          </p>
        </div>
      </Screen>
    );
  }

  return (
    <Screen title="Подтверждение email" subtitle="Проверяем ссылку из письма">
      <StatePanel
        kind="loading"
        title="Подтверждаем email"
        description="Проверяем ссылку из письма. Это займёт пару секунд."
      />
    </Screen>
  );
}

export default function VerifyEmailPage() {
  return (
    <Suspense
      fallback={
        <Screen title="Подтверждение email" subtitle="Проверяем ссылку из письма">
          <StatePanel
            kind="loading"
            title="Подтверждаем email"
            description="Проверяем ссылку из письма. Это займёт пару секунд."
          />
        </Screen>
      }
    >
      <VerifyEmailContent />
    </Suspense>
  );
}
