"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useEffect, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogProfile, type DogSex } from "@/lib/api";
import { dogSummary } from "@/lib/dog-format";
import { useAuth } from "@/lib/auth-store";

type DogDetailStatus = "idle" | "loading" | "ready" | "error";

type DogFormState = {
  name: string;
  breed: string;
  birthDate: string;
  sex: DogSex;
  notes: string;
};

function formFromDog(dog: DogProfile): DogFormState {
  return {
    name: dog.name,
    breed: dog.breed ?? "",
    birthDate: dog.birthDate ?? "",
    sex: dog.sex,
    notes: dog.notes ?? "",
  };
}

export default function DogDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const { token, profile } = useAuth();
  const [dog, setDog] = useState<DogProfile | null>(null);
  const [form, setForm] = useState<DogFormState>({
    name: "",
    breed: "",
    birthDate: "",
    sex: "UNKNOWN",
    notes: "",
  });
  const [status, setStatus] = useState<DogDetailStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [pending, setPending] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;

    api.getDog(token, id)
      .then((item) => {
        if (cancelled) return;
        setDog(item);
        setForm(formFromDog(item));
        setStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setError(errorMessage(cause));
        setStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, id]);

  if (!token) {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Профиль собаки доступен только владельцу."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  const accessToken = token;

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем добавьте собаку."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading") {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error") {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel
          kind="error"
          title="Профиль недоступен"
          description={error ?? "Собака не найдена или доступ закрыт."}
          action={{ href: "/dog", label: "К списку собак" }}
        />
      </Screen>
    );
  }

  if (!dog) {
    return (
      <Screen title="Профиль собаки" subtitle="Основные данные и приватные заметки">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  async function onSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError(null);
    setSaved(false);

    try {
      const updated = await api.updateDog(accessToken, id, {
        name: form.name,
        breed: form.breed || null,
        birthDate: form.birthDate || null,
        sex: form.sex,
        notes: form.notes || null,
      });
      setDog(updated);
      setForm(formFromDog(updated));
      setSaved(true);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  async function onDelete() {
    setPending(true);
    setError(null);

    try {
      await api.deleteDog(accessToken, id);
      router.push("/dog");
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title={dog.name} subtitle="Основные данные и приватные заметки">
      <div className="dog-summary card">
        <p className="dog-summary__meta">{dogSummary(dog)}</p>
        {dog.notes ? <p className="dog-summary__notes">{dog.notes}</p> : null}
      </div>

      <div className="dog-form card">
        <form onSubmit={onSave} noValidate>
          <div className="form-field">
            <label htmlFor="dog-name">Имя</label>
            <input
              id="dog-name"
              name="name"
              type="text"
              value={form.name}
              onChange={(event) => {
                setForm((current) => ({ ...current, name: event.target.value }));
                setSaved(false);
              }}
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
              onChange={(event) => {
                setForm((current) => ({ ...current, breed: event.target.value }));
                setSaved(false);
              }}
              maxLength={120}
            />
          </div>

          <div className="form-field">
            <label htmlFor="dog-birth-date">Дата рождения</label>
            <input
              id="dog-birth-date"
              name="birthDate"
              type="date"
              value={form.birthDate}
              onChange={(event) => {
                setForm((current) => ({ ...current, birthDate: event.target.value }));
                setSaved(false);
              }}
            />
          </div>

          <div className="form-field">
            <label htmlFor="dog-sex">Пол</label>
            <select
              id="dog-sex"
              name="sex"
              value={form.sex}
              onChange={(event) => {
                setForm((current) => ({ ...current, sex: event.target.value as DogSex }));
                setSaved(false);
              }}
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
              onChange={(event) => {
                setForm((current) => ({ ...current, notes: event.target.value }));
                setSaved(false);
              }}
              maxLength={1000}
            />
          </div>

          {error ? <p className="form-error" role="alert">{error}</p> : null}
          {saved ? (
            <p className="success-note" role="status">
              Профиль сохранён
            </p>
          ) : null}

          <div className="form-actions">
            <button className="button button--primary" type="submit" disabled={pending}>
              {pending ? "Сохраняем…" : "Сохранить"}
            </button>
            <Link className="button button--secondary" href="/dog">
              К списку
            </Link>
          </div>
        </form>
      </div>

      <div className="danger-zone card">
        <h2 className="danger-zone__title">Удаление профиля</h2>
        <p className="danger-zone__description">
          Профиль и связанные данные будут удалены. Восстановить их нельзя.
        </p>

        {confirmingDelete ? (
          <div className="danger-zone__confirm">
            <button
              className="button button--danger"
              type="button"
              onClick={onDelete}
              disabled={pending}
            >
              {pending ? "Удаляем…" : "Да, удалить"}
            </button>
            <button
              className="button button--secondary"
              type="button"
              onClick={() => setConfirmingDelete(false)}
              disabled={pending}
            >
              Отмена
            </button>
          </div>
        ) : (
          <button
            className="button button--secondary"
            type="button"
            onClick={() => setConfirmingDelete(true)}
          >
            Удалить профиль собаки
          </button>
        )}
      </div>
    </Screen>
  );
}
