"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { Screen } from "@/components/Screen";
import { StatePanel } from "@/components/StatePanel";
import {
  api,
  errorMessage,
  type DogProfile,
  type LostPetReport,
  type LostPetReportInput,
  type LostPetReportType,
} from "@/lib/api";
import { useAuth } from "@/lib/auth-store";
import { roundCoarseCoordinate } from "@/lib/lost-pet-format";

type LoadStatus = "idle" | "loading" | "ready" | "error";
type GeoState = "idle" | "requesting" | "denied" | "unavailable";

function parseCoordinate(raw: string): number | null {
  const normalized = raw.trim().replace(",", ".");
  if (!normalized) return null;
  const value = Number(normalized);
  return Number.isFinite(value) ? value : null;
}

function localDateTimeInput(date: Date): string {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
}

export default function NewLostPetReportPage() {
  const { token, profile } = useAuth();
  const needsOnboarding = Boolean(token && profile && (!profile.onboardingCompleted || !profile.city));
  const canLoad = Boolean(token && !needsOnboarding && profile?.city);
  const cityName = profile?.city?.name ?? "города";

  const [dogs, setDogs] = useState<DogProfile[]>([]);
  const [dogsStatus, setDogsStatus] = useState<LoadStatus>(canLoad ? "loading" : "idle");
  const [dogsError, setDogsError] = useState<string | null>(null);
  const [dogsReloadKey, setDogsReloadKey] = useState(0);

  const [reportType, setReportType] = useState<LostPetReportType>("LOST");
  const [dogId, setDogId] = useState("");
  const [petName, setPetName] = useState("");
  const [description, setDescription] = useState("");
  const [approximateArea, setApproximateArea] = useState("");
  const [eventAtLocal, setEventAtLocal] = useState(() => localDateTimeInput(new Date()));
  const [contact, setContact] = useState("");
  const [approxLat, setApproxLat] = useState("");
  const [approxLon, setApproxLon] = useState("");
  const [photoFile, setPhotoFile] = useState<File | null>(null);
  const photoInputRef = useRef<HTMLInputElement>(null);

  const [geoState, setGeoState] = useState<GeoState>("idle");
  const [geoMessage, setGeoMessage] = useState<string | null>(null);
  const geoRequestSeq = useRef(0);

  const [formError, setFormError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [created, setCreated] = useState<LostPetReport | null>(null);
  const [createdPhotoError, setCreatedPhotoError] = useState<string | null>(null);

  useEffect(() => {
    if (!token || !canLoad) return;

    let cancelled = false;
    api
      .getDogs(token)
      .then((items) => {
        if (cancelled) return;
        setDogs(items);
        setDogsStatus("ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setDogsError(errorMessage(cause));
        setDogsStatus("error");
      });

    return () => {
      cancelled = true;
    };
  }, [token, canLoad, dogsReloadKey]);

  if (!token) {
    return (
      <Screen title="Подать объявление" subtitle="Пропала или нашлась собака">
        <StatePanel
          kind="empty"
          title="Нужно войти в аккаунт"
          description="Создавать объявления о пропавших и найденных собаках могут авторизованные пользователи Doghood."
          action={{ href: "/login", label: "Войти" }}
        />
      </Screen>
    );
  }

  if (!profile) {
    return (
      <Screen title="Подать объявление" subtitle="Пропала или нашлась собака">
        <StatePanel kind="loading" title="Загружаем профиль" description="Подождите немного." />
      </Screen>
    );
  }

  if (needsOnboarding || !profile.city) {
    return (
      <Screen title="Подать объявление" subtitle="Пропала или нашлась собака">
        <StatePanel
          kind="disabled"
          title="Сначала выберите город"
          description="Объявление привязывается к городу из профиля — его увидят пользователи этого города."
          action={{ href: "/onboarding", label: "Настроить профиль" }}
        />
      </Screen>
    );
  }

  const authToken = token;

  if (dogsStatus === "idle" || dogsStatus === "loading") {
    return (
      <Screen title="Подать объявление" subtitle="Пропала или нашлась собака">
        <StatePanel
          kind="loading"
          title="Готовим форму"
          description="Загружаем профили ваших собак."
        />
      </Screen>
    );
  }

  if (dogsStatus === "error") {
    return (
      <Screen title="Подать объявление" subtitle="Пропала или нашлась собака">
        <StatePanel
          kind="error"
          title="Не удалось открыть форму"
          description={dogsError ?? "Попробуйте ещё раз."}
        />
        <div className="section-actions">
          <button
            type="button"
            className="button button--secondary"
            onClick={() => {
              setDogsStatus("loading");
              setDogsError(null);
              setDogsReloadKey((key) => key + 1);
            }}
          >
            Повторить
          </button>
          <Link className="button button--secondary" href="/lost-pets">
            К объявлениям
          </Link>
        </div>
      </Screen>
    );
  }

  const selectedDog = dogs.find((dog) => dog.id === dogId) ?? null;

  function resetForm(): void {
    geoRequestSeq.current += 1;
    setReportType("LOST");
    setDogId("");
    setPetName("");
    setDescription("");
    setApproximateArea("");
    setEventAtLocal(localDateTimeInput(new Date()));
    setContact("");
    setApproxLat("");
    setApproxLon("");
    setGeoState("idle");
    setGeoMessage(null);
    setPhotoFile(null);
    if (photoInputRef.current) photoInputRef.current.value = "";
    setFormError(null);
    setSubmitError(null);
    setCreated(null);
    setCreatedPhotoError(null);
  }

  function handleGeolocate(): void {
    if (typeof navigator === "undefined" || !("geolocation" in navigator)) {
      setGeoState("unavailable");
      setGeoMessage(
        "Браузер не поддерживает геолокацию. Укажите примерные координаты вручную или оставьте поля пустыми.",
      );
      return;
    }

    const requestId = ++geoRequestSeq.current;
    setGeoState("requesting");
    setGeoMessage(null);

    navigator.geolocation.getCurrentPosition(
      (position) => {
        if (requestId !== geoRequestSeq.current) return;
        const lat = roundCoarseCoordinate(position.coords.latitude);
        const lon = roundCoarseCoordinate(position.coords.longitude);
        setApproxLat(String(lat));
        setApproxLon(String(lon));
        setGeoState("idle");
        setGeoMessage(
          "Координаты округлены примерно до 1 км и будут сохранены только в таком виде.",
        );
      },
      (error) => {
        if (requestId !== geoRequestSeq.current) return;
        if (error.code === error.PERMISSION_DENIED) {
          setGeoState("denied");
          setGeoMessage(
            "Доступ к геолокации не разрешён. Можно указать примерные координаты вручную или оставить поля пустыми.",
          );
        } else {
          setGeoState("unavailable");
          setGeoMessage(
            "Не удалось определить местоположение. Попробуйте ещё раз или укажите примерные координаты вручную.",
          );
        }
      },
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 0 },
    );
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const trimmedDescription = description.trim();
    if (trimmedDescription.length < 10) {
      setFormError("Опишите собаку и обстоятельства — минимум 10 символов.");
      setSubmitError(null);
      return;
    }
    const trimmedArea = approximateArea.trim();
    if (trimmedArea.length < 2) {
      setFormError("Укажите приблизительный район или ориентир.");
      setSubmitError(null);
      return;
    }
    const parsedEventAt = new Date(eventAtLocal);
    if (!eventAtLocal || Number.isNaN(parsedEventAt.getTime())) {
      setFormError("Укажите дату и время события.");
      setSubmitError(null);
      return;
    }
    if (parsedEventAt.getTime() > Date.now()) {
      setFormError("Дата и время события не могут быть в будущем.");
      setSubmitError(null);
      return;
    }
    const trimmedContact = contact.trim();
    if (trimmedContact.length < 2 || trimmedContact.length > 160) {
      setFormError("Укажите контакт для связи — от 2 до 160 символов.");
      setSubmitError(null);
      return;
    }
    const latRaw = approxLat.trim();
    const lonRaw = approxLon.trim();
    if ((latRaw !== "") !== (lonRaw !== "")) {
      setFormError("Укажите обе приблизительные координаты или оставьте оба поля пустыми.");
      setSubmitError(null);
      return;
    }

    let lat: number | null = null;
    let lon: number | null = null;
    if (latRaw !== "" && lonRaw !== "") {
      const parsedLat = parseCoordinate(latRaw);
      const parsedLon = parseCoordinate(lonRaw);
      if (parsedLat === null || parsedLat < -90 || parsedLat > 90) {
        setFormError("Широта должна быть числом от -90 до 90.");
        setSubmitError(null);
        return;
      }
      if (parsedLon === null || parsedLon < -180 || parsedLon > 180) {
        setFormError("Долгота должна быть числом от -180 до 180.");
        setSubmitError(null);
        return;
      }
      // Round in the browser before sending so exact coordinates never leave the device.
      lat = roundCoarseCoordinate(parsedLat);
      lon = roundCoarseCoordinate(parsedLon);
    }

    const linkedDogId = reportType === "LOST" && dogId ? dogId : null;
    if (!linkedDogId && photoFile && photoFile.size > 10 * 1024 * 1024) {
      setFormError("Фото больше 10 МБ. Выберите файл меньшего размера.");
      setSubmitError(null);
      return;
    }
    const payload: LostPetReportInput = {
      reportType,
      description: trimmedDescription,
      approximateArea: trimmedArea,
      eventAt: parsedEventAt.toISOString(),
      contact: trimmedContact,
      ...(linkedDogId ? { dogId: linkedDogId } : null),
      ...(!linkedDogId && petName.trim() ? { petName: petName.trim() } : null),
      ...(lat !== null && lon !== null ? { approxLat: lat, approxLon: lon } : null),
    };

    setSubmitting(true);
    setFormError(null);
    setSubmitError(null);
    setCreatedPhotoError(null);
    try {
      const report = await api.createLostPetReport(authToken, payload);
      let finalReport = report;
      let photoError: string | null = null;
      if (!linkedDogId && photoFile) {
        try {
          finalReport = await api.uploadLostPetReportPhoto(authToken, report.id, photoFile);
        } catch (cause) {
          photoError = errorMessage(cause);
        }
      }
      setCreated(finalReport);
      setCreatedPhotoError(photoError);
      if (lat !== null && lon !== null) {
        setApproxLat(String(lat));
        setApproxLon(String(lon));
      }
      if (!photoError) {
        setPhotoFile(null);
        if (photoInputRef.current) photoInputRef.current.value = "";
      }
    } catch (cause) {
      setSubmitError(errorMessage(cause));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Screen title="Подать объявление" subtitle="Пропала или нашлась собака">
      <div className="lost-pet-page">
        <div className="place-toolbar">
          <p className="form-hint">
            {profile?.trustedPublisher ? (
              <>
                Вы доверенный автор: объявление будет привязано к городу{" "}
                <strong>{cityName}</strong> и сразу появится в ленте, без проверки
                модератором. Контакт для связи будет виден другим пользователям, пока
                объявление активно. Не указывайте точный адрес проживания — достаточно
                приблизительного района.
              </>
            ) : (
              <>
                Объявление будет привязано к городу <strong>{cityName}</strong> и после
                проверки модератором появится в ленте для всех пользователей города.
                Контакт для связи будет виден другим пользователям, пока объявление
                активно, и скроется после закрытия или истечения срока. Не указывайте
                точный адрес проживания — достаточно приблизительного района.
              </>
            )}{" "}
            <Link href="/rules">Правила подачи объявлений</Link>.
          </p>
          <Link className="button button--secondary" href="/lost-pets">
            К объявлениям
          </Link>
        </div>

        {created ? (
          <section className="lost-pet-success card" role="status" aria-labelledby="lost-pet-created-title">
            <h2 className="section-title" id="lost-pet-created-title">
              {created.status === "ACTIVE"
                ? "Объявление опубликовано"
                : "Объявление отправлено на модерацию"}
            </h2>
            <p className="form-hint">
              {created.status === "ACTIVE"
                ? `Доверенный автор: объявление сразу появилось в ленте города ${cityName} и будет действовать до указанной даты окончания. Контакт для связи виден в объявлении, пока оно активно.`
                : `После одобрения модератором оно появится в ленте города ${cityName} для всех пользователей города и будет действовать до указанной в объявлении даты окончания. Сейчас оно видно только вам в разделе «Мои объявления».`}
            </p>
            {created.photo ? (
              <p className="success-note" role="status">
                Фото прикреплено: оно проверено антивирусом, а метаданные EXIF/GPS удалены.
              </p>
            ) : null}
            {createdPhotoError ? (
              <p className="form-error" role="alert">
                Объявление создано, но фото не загрузилось: {createdPhotoError} Вы можете
                повторить загрузку в разделе «Мои объявления»
                {created.status === "ACTIVE" ? "." : ", пока объявление на модерации."}
              </p>
            ) : null}
            <div className="form-actions">
              <Link className="button button--primary" href="/lost-pets">
                Перейти к объявлениям
              </Link>
              <button type="button" className="button button--secondary" onClick={resetForm}>
                Подать ещё одно
              </button>
            </div>
          </section>
        ) : (
          <form className="suggest-form card" onSubmit={handleSubmit} noValidate>
            <h2 className="section-title">Новое объявление</h2>
            <p className="form-hint">
              Обязательны тип объявления, описание, дата и время события, приблизительный
              район и контакт для связи. Координаты, кличка и фото — по желанию.
            </p>

            <fieldset className="lost-pet-type-fieldset">
              <legend>Тип объявления</legend>
              <div className="radio-group">
                <label className="radio-field">
                  <input
                    type="radio"
                    name="reportType"
                    value="LOST"
                    checked={reportType === "LOST"}
                    onChange={() => setReportType("LOST")}
                  />
                  <span>Пропала собака</span>
                </label>
                <label className="radio-field">
                  <input
                    type="radio"
                    name="reportType"
                    value="FOUND"
                    checked={reportType === "FOUND"}
                    onChange={() => {
                      setReportType("FOUND");
                      setDogId("");
                    }}
                  />
                  <span>Найдена собака</span>
                </label>
              </div>
            </fieldset>

            {reportType === "LOST" ? (
              <div className="form-field">
                <label htmlFor="lost-pet-dog">Привязать профиль собаки</label>
                <select
                  id="lost-pet-dog"
                  value={dogId}
                  onChange={(event) => setDogId(event.target.value)}
                >
                  <option value="">Без привязки к профилю</option>
                  {dogs.map((dog) => (
                    <option key={dog.id} value={dog.id}>
                      {dog.name}
                      {dog.breed ? ` — ${dog.breed}` : ""}
                    </option>
                  ))}
                </select>
                {dogs.length === 0 ? (
                  <p className="form-hint">
                    У вас пока нет профилей собак — можно указать кличку вручную или создать
                    профиль в разделе «Собака».
                  </p>
                ) : selectedDog ? (
                  <p className="form-hint">
                    Кличка, порода, пол{selectedDog.photo ? " и фото" : ""} будут взяты из
                    профиля собаки «{selectedDog.name}» и показаны в объявлении. Заметки и
                    точная дата рождения не публикуются.
                  </p>
                ) : (
                  <p className="form-hint">
                    Необязательно. Если привязать свою собаку, её кличка, порода, пол и фото
                    помогут в поиске.
                  </p>
                )}
              </div>
            ) : (
              <p className="form-hint">
                Найденная собака не привязывается к вашему профилю: опишите её приметы и
                укажите приблизительный район находки.
              </p>
            )}

            {!(reportType === "LOST" && selectedDog) ? (
              <div className="form-field">
                <label htmlFor="lost-pet-name">Кличка (если известна)</label>
                <input
                  id="lost-pet-name"
                  type="text"
                  value={petName}
                  maxLength={80}
                  placeholder="Например, Бим"
                  onChange={(event) => setPetName(event.target.value)}
                />
              </div>
            ) : null}

            {!(reportType === "LOST" && selectedDog) ? (
              <div className="form-field">
                <label htmlFor="lost-pet-photo">Фото (необязательно)</label>
                <input
                  ref={photoInputRef}
                  id="lost-pet-photo"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  disabled={submitting}
                  onChange={(event) => {
                    setPhotoFile(event.target.files?.[0] ?? null);
                    setFormError(null);
                  }}
                />
                <p className="form-hint">
                  JPEG, PNG или WebP до 10 МБ — особенно полезно для объявлений о найденной
                  собаке. Фото проверяется антивирусом, EXIF/GPS и другие метаданные
                  удаляются, а до одобрения объявления оно видно только вам и модератору.
                  Можно добавить или заменить фото позже в «Моих объявлениях», пока
                  объявление на модерации. Для объявления с профилем собаки используется
                  фото из профиля.
                </p>
              </div>
            ) : null}

            <div className="form-field">
              <label htmlFor="lost-pet-description">Описание</label>
              <textarea
                id="lost-pet-description"
                value={description}
                maxLength={2000}
                placeholder="Приметы собаки, окрас, ошейник, обстоятельства пропажи или находки"
                onChange={(event) => setDescription(event.target.value)}
              />
              <p className="form-hint">
                От 10 до 2000 символов. Не указывайте паспортные данные и точный адрес.
              </p>
            </div>

            <div className="form-field">
              <label htmlFor="lost-pet-area">Приблизительный район и ориентир</label>
              <input
                id="lost-pet-area"
                type="text"
                value={approximateArea}
                maxLength={200}
                placeholder="Например, район Сокол, у парка или остановка «Школа»"
                onChange={(event) => setApproximateArea(event.target.value)}
              />
              <p className="form-hint">
                От 2 до 200 символов. Этого достаточно, чтобы объявление было полезным.
              </p>
            </div>

            <div className="form-field">
              <label htmlFor="lost-pet-event-at">
                {reportType === "LOST"
                  ? "Когда собака пропала"
                  : "Когда собака найдена"}
              </label>
              <input
                id="lost-pet-event-at"
                name="eventAt"
                type="datetime-local"
                value={eventAtLocal}
                max={localDateTimeInput(new Date())}
                onChange={(event) => {
                  setEventAtLocal(event.target.value);
                  setFormError(null);
                }}
                required
              />
              <p className="form-hint">
                Укажите примерное местное время события — не позже текущего момента.
              </p>
            </div>

            <div className="form-field">
              <label htmlFor="lost-pet-contact">Контакт для связи</label>
              <input
                id="lost-pet-contact"
                name="contact"
                type="text"
                value={contact}
                maxLength={160}
                placeholder="Например: +7 913 000-00-00 или @telegram"
                onChange={(event) => {
                  setContact(event.target.value);
                  setFormError(null);
                }}
                required
              />
              <p className="form-hint">
                От 2 до 160 символов. Контакт увидят пользователи в активном объявлении;
                после закрытия или истечения срока он скрывается из публичной ленты.
                Указывайте только тот способ связи, который готовы показать.
              </p>
            </div>

            <fieldset className="lost-pet-coords">
              <legend>Приблизительные координаты (необязательно)</legend>
              <p className="form-hint">
                Указывайте только примерную зону. Если нажать кнопку, браузер один раз
                запросит геолокацию; координаты сразу округляются до двух знаков (примерно
                до 1 км) и только в таком виде попадают в форму и на сервер. Точное
                местоположение не сохраняется.
              </p>
              <div>
                <button
                  type="button"
                  className="button button--secondary"
                  onClick={handleGeolocate}
                  disabled={geoState === "requesting"}
                >
                  {geoState === "requesting"
                    ? "Определяем примерную зону…"
                    : "Взять примерные координаты из геолокации"}
                </button>
              </div>
              {geoMessage ? (
                <p
                  className={
                    geoState === "denied" || geoState === "unavailable"
                      ? "form-error"
                      : "form-hint"
                  }
                  role={
                    geoState === "denied" || geoState === "unavailable" ? "alert" : "status"
                  }
                >
                  {geoMessage}
                </p>
              ) : null}
              <div className="form-grid form-grid--two">
                <div className="form-field">
                  <label htmlFor="lost-pet-lat">Примерная широта</label>
                  <input
                    id="lost-pet-lat"
                    type="text"
                    inputMode="decimal"
                    value={approxLat}
                    placeholder="Например, 55.75"
                    onChange={(event) => setApproxLat(event.target.value)}
                  />
                </div>
                <div className="form-field">
                  <label htmlFor="lost-pet-lon">Примерная долгота</label>
                  <input
                    id="lost-pet-lon"
                    type="text"
                    inputMode="decimal"
                    value={approxLon}
                    placeholder="Например, 37.62"
                    onChange={(event) => setApproxLon(event.target.value)}
                  />
                </div>
              </div>
              {approxLat.trim() || approxLon.trim() ? (
                <div>
                  <button
                    type="button"
                    className="button button--secondary"
                    onClick={() => {
                      geoRequestSeq.current += 1;
                      setApproxLat("");
                      setApproxLon("");
                      setGeoState("idle");
                      setGeoMessage(null);
                    }}
                  >
                    Очистить координаты
                  </button>
                </div>
              ) : null}
              <p className="form-hint">
                Поля можно оставить пустыми — тогда объявление покажет только текстовый район
                и ориентир. Даже если ввести точные числа, на сервер уйдут округлённые.
              </p>
            </fieldset>

            {formError ? (
              <p className="form-error" role="alert">
                {formError}
              </p>
            ) : null}
            {submitError ? (
              <p className="form-error" role="alert">
                {submitError}
              </p>
            ) : null}

            <div className="form-actions">
              <button type="submit" className="button button--primary" disabled={submitting}>
                {submitting
                  ? "Отправляем…"
                  : profile?.trustedPublisher
                    ? "Опубликовать"
                    : "Отправить на модерацию"}
              </button>
              <button
                type="button"
                className="button button--secondary"
                onClick={resetForm}
                disabled={submitting}
              >
                Очистить форму
              </button>
            </div>
          </form>
        )}
      </div>
    </Screen>
  );
}
