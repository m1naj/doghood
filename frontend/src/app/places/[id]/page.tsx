"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import { api, errorMessage, type PlaceDetail } from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import {
  attributeLabel,
  attributeSourceLabel,
  attributeValueLabel,
  formatPlaceDate,
  isPlaceVerified,
  placeSourceLabel,
  placeStatusLabel,
} from "@/lib/place-format";

type DetailStatus = "idle" | "loading" | "ready" | "error";

const ROUTE_URL_TEMPLATE = process.env.NEXT_PUBLIC_ROUTE_URL_TEMPLATE ?? "";

function buildRouteUrl(template: string, lat: number, lon: number): string | null {
  if (!template.includes("{lat}") || !template.includes("{lon}")) return null;
  const url = template
    .replaceAll("{lat}", encodeURIComponent(String(lat)))
    .replaceAll("{lon}", encodeURIComponent(String(lon)));
  return /^https?:\/\//i.test(url) ? url : null;
}

function safeHttpUrl(raw: string | null): string | null {
  if (!raw) return null;
  try {
    const url = new URL(raw);
    return url.protocol === "http:" || url.protocol === "https:" ? url.toString() : null;
  } catch {
    return null;
  }
}

export default function PlaceDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { token } = useAuth();
  const [place, setPlace] = useState<PlaceDetail | null>(null);
  const [status, setStatus] = useState<DetailStatus>(token ? "loading" : "idle");
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;

    let cancelled = false;
    api.getPlace(token, id)
      .then((item) => {
        if (cancelled) return;
        setPlace(item);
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
      <Screen title="Карточка места" subtitle="Статус, источник и условия для собаки">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Карточки мест доступны авторизованным пользователям Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (status === "idle" || status === "loading") {
    return (
      <Screen title="Карточка места" subtitle="Статус, источник и условия для собаки">
        <StatePanel kind="loading" title="Загружаем карточку места" description="Подождите немного." />
      </Screen>
    );
  }

  if (status === "error" || !place) {
    return (
      <Screen title="Карточка места" subtitle="Статус, источник и условия для собаки">
        <StatePanel
          kind="error"
          title="Карточка недоступна"
          description={error ?? "Место не найдено или карточка ещё не опубликована."}
          action={{ href: "/map", label: "К поиску мест" }}
        />
      </Screen>
    );
  }

  const verified = isPlaceVerified(place);
  const routeUrl = buildRouteUrl(ROUTE_URL_TEMPLATE, place.lat, place.lon);
  const websiteUrl = safeHttpUrl(place.website);

  return (
    <Screen title={place.name} subtitle={place.category.name}>
      <article className="place-detail">
        <section
          className={
            verified
              ? "place-status-card place-status-card--verified card"
              : "place-status-card card"
          }
          aria-labelledby="place-status-title"
        >
          <div className="place-card__top">
            <span className="badge badge--muted">{place.category.name}</span>
            {place.demo ? (
              <span className="badge badge--demo">Демо-место</span>
            ) : verified ? (
              <span className="badge">Проверено модератором</span>
            ) : (
              <span className="badge badge--muted">Не проверено</span>
            )}
          </div>
          <h2 className="section-title" id="place-status-title">
            Статус и источник
          </h2>
          <dl className="place-facts">
            <div className="place-facts__row">
              <dt>Статус проверки</dt>
              <dd>{placeStatusLabel(place)}</dd>
            </div>
            <div className="place-facts__row">
              <dt>Последняя проверка</dt>
              <dd>
                {verified && place.lastVerifiedAt
                  ? formatPlaceDate(place.lastVerifiedAt)
                  : "Не проводилась"}
              </dd>
            </div>
            <div className="place-facts__row">
              <dt>Источник карточки</dt>
              <dd>{placeSourceLabel(place.source)}</dd>
            </div>
          </dl>
          {place.demo ? (
            <p className="form-hint">
              Это вымышленная демо-карточка для проверки поиска, а не реальная организация.
              Она не считается проверенной; контакты и часы работы намеренно не указаны.
            </p>
          ) : verified ? (
            <p className="form-hint">
              Модератор подтвердил карточку {place.lastVerifiedAt ? formatPlaceDate(place.lastVerifiedAt) : ""}.
              Перед визитом проверяйте актуальность условий.
            </p>
          ) : (
            <p className="form-hint">
              Карточка ещё не проверена модератором. Статус и источник показаны как есть.
            </p>
          )}
        </section>

        <section className="place-detail__section card" aria-labelledby="place-address-title">
          <h2 className="section-title" id="place-address-title">
            Адрес и маршрут
          </h2>
          <p className="place-detail__address">{place.address}</p>
          <p className="form-hint">
            Координаты карточки: {place.lat}, {place.lon}. Они используются для расчёта
            расстояния от выбранной вами точки поиска.
          </p>
          <div className="place-route">
            {routeUrl ? (
              <a
                className="button button--secondary"
                href={routeUrl}
                target="_blank"
                rel="noreferrer"
              >
                Открыть маршрут во внешнем приложении
              </a>
            ) : (
              <button type="button" className="button button--secondary" disabled>
                Маршрут недоступен
              </button>
            )}
            <p className="form-hint">
              {routeUrl
                ? "Откроется внешний сервис, настроенный администратором."
                : "Построение маршрута появится после выбора картографического провайдера (открытый вопрос №2). Пока можно скопировать координаты вручную."}
            </p>
          </div>
        </section>

        <section className="place-detail__section card" aria-labelledby="place-description-title">
          <h2 className="section-title" id="place-description-title">
            Описание и правила
          </h2>
          {place.description ? (
            <p className="place-detail__text">{place.description}</p>
          ) : (
            <p className="form-hint">Описание не указано.</p>
          )}
          {place.visitingRules ? (
            <>
              <h3 className="place-detail__subtitle">Правила посещения</h3>
              <p className="place-detail__text">{place.visitingRules}</p>
            </>
          ) : (
            <p className="form-hint">Правила посещения не указаны.</p>
          )}
        </section>

        <section className="place-detail__section card" aria-labelledby="place-contacts-title">
          <h2 className="section-title" id="place-contacts-title">
            Контакты и часы
          </h2>
          <dl className="place-facts">
            <div className="place-facts__row">
              <dt>Телефон</dt>
              <dd>{place.phone ?? "Телефон не указан"}</dd>
            </div>
            <div className="place-facts__row">
              <dt>Сайт</dt>
              <dd>
                {websiteUrl ? (
                  <a href={websiteUrl} target="_blank" rel="noreferrer">
                    {websiteUrl}
                  </a>
                ) : place.website ? (
                  <span>{place.website} (ссылка недоступна)</span>
                ) : (
                  "Сайт не указан"
                )}
              </dd>
            </div>
            <div className="place-facts__row">
              <dt>Часы работы</dt>
              <dd>{place.openingHours ?? "Часы работы не указаны"}</dd>
            </div>
          </dl>
        </section>

        <section className="place-detail__section card" aria-labelledby="place-attributes-title">
          <h2 className="section-title" id="place-attributes-title">
            Условия для собаки
          </h2>
          {place.attributes.length === 0 ? (
            <p className="form-hint">
              Характеристики не указаны. Отсутствие значения означает «неизвестно»,
              а не «нельзя».
            </p>
          ) : (
            <dl className="place-attribute-list">
              {place.attributes.map((attribute) => (
                <div key={attribute.key} className="place-attribute">
                  <dt>{attributeLabel(attribute.key)}</dt>
                  <dd>
                    {attributeValueLabel(attribute.key, attribute.value)}
                    <span className="place-attribute__source">
                      Источник: {attributeSourceLabel(attribute.source)}
                    </span>
                  </dd>
                </div>
              ))}
            </dl>
          )}
        </section>

        <div className="section-actions">
          <Link className="button button--primary" href="/map">
            К поиску мест
          </Link>
        </div>
      </article>
    </Screen>
  );
}
