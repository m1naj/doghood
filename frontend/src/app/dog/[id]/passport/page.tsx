"use client";

import Link from "next/link";
import { use, useEffect, useState, type FormEvent } from "react";
import { DogTabs } from "@/components/DogTabs";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type DogProfile } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";

type LoadStatus = "idle" | "loading" | "ready" | "error";

type PassportForm = {
  coatColor: string;
  distinctiveFeatures: string;
  microchip: string;
  publicContact: string;
  showBreed: boolean;
  showSex: boolean;
  showAge: boolean;
  showPhoto: boolean;
  showColor: boolean;
  showFeatures: boolean;
  showContact: boolean;
};

function formFromDog(dog: DogProfile): PassportForm {
  return {
    coatColor: dog.coatColor ?? "",
    distinctiveFeatures: dog.distinctiveFeatures ?? "",
    microchip: dog.microchip ?? "",
    publicContact: dog.publicContact ?? "",
    showBreed: dog.showBreed ?? true,
    showSex: dog.showSex ?? true,
    showAge: dog.showAge ?? true,
    showPhoto: dog.showPhoto ?? true,
    showColor: dog.showColor ?? false,
    showFeatures: dog.showFeatures ?? false,
    showContact: dog.showContact ?? false,
  };
}

export default function DogPassportPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token, profile } = useAuth();
  const [dog, setDog] = useState<DogProfile | null>(null);
  const [form, setForm] = useState<PassportForm | null>(null);
  const [status, setStatus] = useState<LoadStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    if (!token) return;
    let cancelled = false;
    api
      .getDog(token, id)
      .then((loaded) => {
        if (cancelled) return;
        setDog(loaded);
        setForm(formFromDog(loaded));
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
      <Screen title="Паспорт питомца" subtitle="Данные для ветеринара и публичная карточка">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Паспорт доступен владельцу собаки."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (profile && !profile.onboardingCompleted) {
    return (
      <Screen title="Паспорт питомца" subtitle="Данные для ветеринара и публичная карточка">
        <StatePanel
          kind="disabled"
          title="Сначала настройте профиль"
          description="Выберите город и язык, затем откройте паспорт собаки."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  if (status === "loading" || status === "idle") {
    return (
      <Screen title="Паспорт питомца" subtitle="Данные для ветеринара и публичная карточка">
        <StatePanel kind="loading" title="Загружаем паспорт" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !dog || !form) {
    return (
      <Screen title="Паспорт питомца" subtitle="Данные для ветеринара и публичная карточка">
        <StatePanel
          kind="error"
          title="Паспорт недоступен"
          description={error ?? "Собака не найдена или доступ закрыт."}
          action={{ href: "/dog", label: "К списку собак" }}
        />
      </Screen>
    );
  }

  const authToken = token;
  const accessRole = dog.accessRole ?? "OWNER";
  if (accessRole !== "OWNER") {
    return (
      <Screen title="Паспорт питомца" subtitle="Данные для ветеринара и публичная карточка">
        <DogTabs dogId={dog.id} active="profile" />
        <StatePanel
          kind="disabled"
          title="Паспорт редактирует владелец"
          description="Участники семьи могут смотреть журнал здоровья и напоминания, но дополнительные поля паспорта и настройки публичной карточки доступны только владельцу."
          action={{ href: `/dog/${dog.id}`, label: "К профилю собаки" }}
        />
      </Screen>
    );
  }

  function update<K extends keyof PassportForm>(key: K, value: PassportForm[K]): void {
    setForm((current) => (current ? { ...current, [key]: value } : current));
    setFormError(null);
    setNotice(null);
  }

  const dogId = dog.id;

  async function onSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!form) return;
    const contact = form.publicContact.trim();
    if (form.showContact && contact.length < 2) {
      setFormError("Чтобы показать контакт в публичной карточке, укажите его (минимум 2 символа).");
      return;
    }
    setPending(true);
    setFormError(null);
    setNotice(null);
    try {
      const updated = await api.updateDogPassport(authToken, dogId, {
        coatColor: form.coatColor.trim(),
        distinctiveFeatures: form.distinctiveFeatures.trim(),
        microchip: form.microchip.trim(),
        publicContact: contact,
        showBreed: form.showBreed,
        showSex: form.showSex,
        showAge: form.showAge,
        showPhoto: form.showPhoto,
        showColor: form.showColor,
        showFeatures: form.showFeatures,
        showContact: form.showContact,
      });
      setDog(updated);
      setForm(formFromDog(updated));
      setNotice("Паспорт и настройки публичной карточки сохранены.");
    } catch (cause) {
      setFormError(errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <Screen title="Паспорт питомца" subtitle={`${dog.name} · данные для ветеринара и публичная карточка`}>
      <DogTabs dogId={dog.id} active="profile" />

      <section className="card">
        <h2 className="section-title">Печатный паспорт</h2>
        <p className="form-hint">
          Сформируйте приватную версию для ветеринара: основные данные, микрочип,
          аллергии, вес, вакцинации и контакты владельца. Публичная карточка при этом
          не раскрывает лишние поля.
        </p>
        <div className="section-actions">
          <Link className="button button--primary" href={`/dog/${dog.id}/passport/print`}>
            Открыть печатный паспорт
          </Link>
          {dog.publicProfile ? (
            <Link className="button button--secondary" href={`/dogs/${dog.id}`}>
              Открыть публичную карточку
            </Link>
          ) : null}
        </div>
      </section>

      <form className="card" onSubmit={onSave} noValidate>
        <h2 className="section-title">Дополнительные сведения</h2>
        <p className="form-hint">
          Эти поля видны только владельцу и участникам семьи. Микрочип никогда не
          публикуется в публичной карточке.
        </p>
        <div className="form-grid form-grid--two">
          <div className="form-field">
            <label htmlFor="passport-coat">Окрас и шерсть</label>
            <input
              id="passport-coat"
              type="text"
              value={form.coatColor}
              maxLength={80}
              placeholder="Например, рыжий с белым"
              onChange={(event) => update("coatColor", event.target.value)}
              disabled={pending}
            />
          </div>
          <div className="form-field">
            <label htmlFor="passport-microchip">Микрочип</label>
            <input
              id="passport-microchip"
              type="text"
              value={form.microchip}
              maxLength={64}
              placeholder="Номер чипа, если есть"
              onChange={(event) => update("microchip", event.target.value)}
              disabled={pending}
            />
          </div>
        </div>
        <div className="form-field">
          <label htmlFor="passport-features">Особые приметы</label>
          <textarea
            id="passport-features"
            rows={2}
            value={form.distinctiveFeatures}
            maxLength={500}
            placeholder="Белый носок на лапе, шрам, особенности поведения"
            onChange={(event) => update("distinctiveFeatures", event.target.value)}
            disabled={pending}
          />
        </div>

        <h2 className="section-title">Публичная карточка</h2>
        <p className="form-hint">
          Публичная карточка включается отдельно в профиле собаки. Даже если она
          включена, ниже можно скрыть любое поле. Имя собаки и ссылка на публичный
          профиль владельца остаются видимыми; заметки, дата рождения и микрочип не
          публикуются никогда.
        </p>
        <div className="checkbox-grid">
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showBreed}
              onChange={(event) => update("showBreed", event.target.checked)}
            />
            <span>Показывать породу</span>
          </label>
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showSex}
              onChange={(event) => update("showSex", event.target.checked)}
            />
            <span>Показывать пол</span>
          </label>
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showAge}
              onChange={(event) => update("showAge", event.target.checked)}
            />
            <span>Показывать возраст</span>
          </label>
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showPhoto}
              onChange={(event) => update("showPhoto", event.target.checked)}
            />
            <span>Показывать фото</span>
          </label>
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showColor}
              onChange={(event) => update("showColor", event.target.checked)}
            />
            <span>Показывать окрас</span>
          </label>
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showFeatures}
              onChange={(event) => update("showFeatures", event.target.checked)}
            />
            <span>Показывать особые приметы</span>
          </label>
          <label className="checkbox-field">
            <input
              type="checkbox"
              checked={form.showContact}
              onChange={(event) => update("showContact", event.target.checked)}
            />
            <span>Показывать контакт для связи</span>
          </label>
        </div>
        <div className="form-field">
          <label htmlFor="passport-contact">Контакт для публичной карточки</label>
          <input
            id="passport-contact"
            type="text"
            value={form.publicContact}
            maxLength={160}
            placeholder="Например, @telegram или телефон"
            onChange={(event) => update("publicContact", event.target.value)}
            disabled={pending}
          />
          <p className="form-hint">
            Показывается только если включён флажок «Контакт для связи». Email
            аккаунта сюда автоматически не попадает.
          </p>
        </div>

        {formError ? (
          <p className="form-error" role="alert">
            {formError}
          </p>
        ) : null}
        {notice ? (
          <p className="success-note" role="status">
            {notice}
          </p>
        ) : null}
        <div className="form-actions">
          <button className="button button--primary" type="submit" disabled={pending}>
            {pending ? "Сохраняем…" : "Сохранить паспорт и настройки"}
          </button>
          <Link className="button button--secondary" href={`/dog/${dog.id}`}>
            К профилю собаки
          </Link>
        </div>
      </form>
    </Screen>
  );
}
