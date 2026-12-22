"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogSex } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

type DogFormState = {
  name: string;
  breed: string;
  birthDate: string;
  sex: DogSex;
  notes: string;
};

export default function NewDogPage() {
  const router = useRouter();
  const { token, profile } = useAuth();
  const [form, setForm] = useState<DogFormState>({
    name: "",
    breed: "",
    birthDate: "",
    sex: "UNKNOWN",
    notes: "",
  });
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  if (!token) {
    return (
      <Screen title="Новая собака" subtitle="Имя, порода и основные данные">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Мы привяжем профиль собаки к вашему аккаунту после входа."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  const accessToken = token;

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Новая собака" subtitle="Имя, порода и основные данные">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем добавьте собаку."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);

    try {
      const dog = await api.createDog(accessToken, {
        name: form.name,
        breed: form.breed || null,
        birthDate: form.birthDate || null,
        sex: form.sex,
        notes: form.notes || null,
      });
      router.push(`/dog/${dog.id}`);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Новая собака" subtitle="Имя, порода и основные данные">
      <div className="dog-form card">
        <form onSubmit={onSubmit} noValidate>
          <div className="form-field">
            <label htmlFor="dog-name">Имя</label>
            <input
              id="dog-name"
              name="name"
              type="text"
              value={form.name}
              onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))}
              required
              maxLength={80}
            />
          </div>

          <div className="form-field">
            <label htmlFor="dog-breed">Порода или метис</label>
            <input
              id="dog-breed"
              name="breed"
              type="text"
              value={form.breed}
              onChange={(event) => setForm((current) => ({ ...current, breed: event.target.value }))}
              maxLength={120}
            />
            <p className="form-hint">Необязательно. Можно указать «метис».</p>
          </div>

          <div className="form-field">
            <label htmlFor="dog-birth-date">Дата рождения</label>
            <input
              id="dog-birth-date"
              name="birthDate"
              type="date"
              value={form.birthDate}
              onChange={(event) => setForm((current) => ({ ...current, birthDate: event.target.value }))}
            />
            <p className="form-hint">Необязательно. Дата не может быть в будущем.</p>
          </div>

          <div className="form-field">
            <label htmlFor="dog-sex">Пол</label>
            <select
              id="dog-sex"
              name="sex"
              value={form.sex}
              onChange={(event) => setForm((current) => ({ ...current, sex: event.target.value as DogSex }))}
            >
              <option value="UNKNOWN">Не указывать</option>
              <option value="MALE">Мальчик</option>
              <option value="FEMALE">Девочка</option>
            </select>
          </div>

          <div className="form-field">
            <label htmlFor="dog-notes">Заметки о поведении</label>
            <textarea
              id="dog-notes"
              name="notes"
              rows={4}
              value={form.notes}
              onChange={(event) => setForm((current) => ({ ...current, notes: event.target.value }))}
              maxLength={1000}
            />
            <p className="form-hint">Приватная заметка. Микрочип и документы появятся вместе с вложениями.</p>
          </div>

          {error ? <p className="form-error" role="alert">{error}</p> : null}

          <div className="form-actions">
            <button className="button button--primary" type="submit" disabled={pending}>
              {pending ? "Сохраняем…" : "Добавить собаку"}
            </button>
            <Link className="button button--secondary" href="/dog">
              Отмена
            </Link>
          </div>
        </form>
      </div>
    </Screen>
  );
}
