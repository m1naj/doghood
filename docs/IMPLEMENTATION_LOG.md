# Doghood — журнал выполненных доработок

Формат: дата, задача, что изменено, проверка. История до 26.12.2026 кратко
отражена в README и коммитах; ниже — работа этапа подготовки к продаже.

## 2026-12-27 — P0-01, P0-02, P0-04, P0-05, P0-08 и пилотный датасет

### P0-01. Потеряшки: контакт, время события, поиск

- Добавлена миграция `V33__lost_pet_contact_event.sql` (`event_at`, `contact`,
  CHECK длины контакта).
- `LostPetReportRequest` требует `eventAt` и `contact`; сервис проверяет, что
  событие не в будущем, контакт 2–160 символов без control-символов.
- Публичный контакт отдаётся только у активного объявления; в «Моих
  объявлениях» и очереди модерации виден всегда. В модерацию добавлены
  `eventAt` и `contact`.
- `GET /api/v1/lost-pet-reports` принимает `q` (2–80 символов): поиск по
  кличке, описанию и району, экранирование `%`/`_`/`\`, комбинируется с
  `type`; невалидный `q` → `400 invalid_filter`.
- Обновлены DTO, JSON-экспорт аккаунта, тестовые хелперы и фикстуры.
- UI: поля даты/времени события и контакта в `/lost-pets/new`, поиск и сброс в
  `/lost-pets`, отображение в карточках и модерации; подсказки про приватность
  и скрытие контакта после закрытия.
- Тесты: `LostPetReportsIntegrationTest` (2), `LostPetImprovementsIntegrationTest`
  (3), Playwright `lost-pets.spec.ts` (3 × 2 проекта),
  `lost-pets-improvements.spec.ts` (2 × 2) — зелёные.

### P0-02. Правила площадки

- Новая страница `/rules` (версия 27.12.2026): публикации, запреты, потеряшки
  и контакты, файлы, модерация, жалобы/блокировки, безопасность.
- Ссылки: `ReportForm`, формы поста/объявления/места, настройки.
- Тест: Playwright `rules.spec.ts` (mobile + desktop).

### P0-04. Восстановление пароля

- Миграция `V34__password_reset.sql`: `password_reset_tokens` (SHA-256,
  TTL, `used_at`).
- `POST /api/v1/auth/forgot-password` (202, без раскрытия email, rate limit
  IP+email) и `POST /api/v1/auth/reset-password` (204, одноразовый токен,
  запрет прежнего пароля, отзыв всех сессий).
- Новые правила `password-reset-ip` (10/ч) и `password-reset-email` (3/ч);
  настройки `DOG_AUTH_PASSWORD_RESET_TTL` / `_URL_BASE`.
- Страницы `/forgot-password`, `/reset-password`, ссылка «Забыли пароль?».
- Тесты: `PasswordResetIntegrationTest` (2), тест лимитов в
  `RateLimitIntegrationTest`, Playwright `account-recovery.spec.ts` (2 × 2).

### P0-03. Пилотный датасет Новосибирска

- `docs/pilot/novosibirsk-places-import.json` и
  `novosibirsk-places-review.csv`: 60 кандидатов OSM (22 dog area, 8 park,
  10 clinic, 11 shop, 9 grooming), с `sourceName`/`sourceReference`, OSM id и
  пометками «Ориентир» при отсутствии дома.
- `docs/pilot/README.md`: происхождение, ODbL 1.0, ограничения, инструкция
  импорта через существующий ADMIN-эндпоинт.
- Не сделано намеренно: dog-friendly кафе/отели (в OSM нет тегов), публикация
  без ручной модерации.

### P0-05. Production-упаковка

- `backend/Dockerfile`, `frontend/Dockerfile` (Next standalone),
  `.dockerignore`, `docker-compose.prod.example.yml`, `deploy/Caddyfile`.
- `scripts/ops/smoke.mjs` — проверки health, launch city, категорий мест,
  приватности admin-эндпоинта, web `/login` и `/rules`, security headers.
- `next.config.ts`: `output: "standalone"`; env-примеры дополнены
  `APP_DOMAIN`, `NEXT_PUBLIC_*`, `DOG_AUTH_PASSWORD_RESET_*`.
- Проверено: оба Docker-образа собираются; `docker compose config` валиден;
  `npm run lint`, `typecheck`, `build` — чисто.
- Не проверено: запуск compose на чистой ВМ с реальными провайдерами (P0-06).

### P0-08. SBOM, SCA, лицензии

- `backend/pom.xml`: `cyclonedx-maven-plugin 2.9.3`, SBOM
  `backend/target/doghood-sbom.json` на `verify`.
- CI: загрузка SBOM артефактом; `npm audit --audit-level=high`.
- Документы: `docs/licenses.md`, `THIRD_PARTY_NOTICES.md`,
  `docs/ownership-and-assets.md` (инженерные реестры; требуют юридической
  проверки).

### P1-01. Календарь заботы и совместная забота

Закрывает №18, №90, №110; №5 (календарь важных дат) — частично: общий
календарь и категории есть, автоматического дня рождения из `birthDate` нет.

- `V35__reminder_care_calendar.sql`: `reminders.category` (по умолчанию
  `OTHER`), `details`, `assignee_user_id` с CHECK и индексом.
- `ReminderCategory`, DTO/сервис: категория, детали, ответственный;
  ответственным можно назначить только владельца собаки или участника его
  семьи; чужой/несуществующий id → `400 validation_error`.
- UI: поля категории/деталей/ответственного в `/dog/{id}/reminders`, новая
  страница `/care` (все собаки, фильтр категории, выполнение), ссылки из
  `/dog` и напоминаний.
- Тесты: `CareCalendarIntegrationTest` (1), `HealthRemindersIntegrationTest`
  (4), Playwright `health-reminders.spec.ts` (включая `/care`, mobile+desktop).

### P1-02. Веткарта: структурированные визиты и вакцинации

- `V36__health_visit_vaccination_fields.sql`: поля визита (клиника, врач,
  причина, рекомендации, стоимость) и вакцинации (название вакцины, следующая
  дата); CHECK по типу события, стоимости и датам.
- `HealthEventRequest`/`Response`, `HealthEvent`, `HealthService`: серверная
  проверка полей по типу, нормализация, `nextDueDate >= eventDate`,
  отображение в журнале и экспорте.
- UI `/dog/{id}/health`: поля для `VISIT`/`VACCINATION`, карточки, блок
  «Календарь вакцинаций».
- Тесты: `HealthStructuredFieldsIntegrationTest` (1),
  `HealthRemindersIntegrationTest` (4), Playwright `health-reminders.spec.ts`
  (mobile+desktop).

### P1-03. Вес, аллергии, печатный экспорт здоровья

Закрывает №19, №23, №25.

- `V37__dog_medical_alerts.sql`: `dog_medical_alerts` (`kind`
  ALLERGY/CONTRAINDICATION, `title`, `details`, `severity`); чтение для всех
  ролей семьи, запись/удаление только `OWNER`/`FAMILY_ADMIN`, чужая собака или
  запись → 404. `medicalAlerts` добавлены в JSON-экспорт аккаунта.
- Backend: `MedicalAlert` domain/repository/service/controller,
  `/api/v1/dogs/{dogId}/medical-alerts`, валидация title 1–160, details ≤1000,
  severity; `MedicalAlertsIntegrationTest`.
- UI `/dog/{id}/health`: SVG-график веса из измерений журнала без внешних
  библиотек; форма, список и удаление аллергий/противопоказаний; ссылка на
  печатную карту `/dog/{id}/health/print` (питомец, аллергии, вес, вакцинации,
  визиты, активные напоминания, `@media print`). PDF — через браузерное
  «Печать / сохранить PDF», серверного PDF-генератора нет.
- Тесты: `MedicalAlertsIntegrationTest` (1),
  `AccountLifecycleIntegrationTest` (3), Playwright `health-depth.spec.ts`
  (mobile+desktop).

### P1-04. Паспорт питомца и управление публичной карточкой

Закрывает №1 и №9; №101 остаётся частично.

- `V38__dog_passport_public_fields.sql`: `coat_color`, `distinctive_features`,
  `microchip`, `public_contact`, флаги `public_show_*` (breed/sex/age/photo по
  умолчанию true для совместимости; color/features/contact — false).
- Backend `PATCH /api/v1/dogs/{id}/passport` только `OWNER`: отсутствующее
  поле сохраняет значение, пустая строка очищает, `showContact=true` без
  контакта → 400. Публичная карточка отдаёт только разрешённые поля; заметки,
  точная дата рождения, микрочип и email не публикуются; скрытые порода/пол не
  участвуют в поиске/фильтрах каталога.
- UI `/dog/{id}/passport`: дополнительные поля, переключатели публичных полей,
  ссылки на публичную карточку и печатный паспорт
  `/dog/{id}/passport/print` (данные питомца, микрочип, аллергии, вакцинации,
  визиты, контакты владельца). Ссылка «Открыть паспорт» добавлена в профиль
  собаки; публичная карточка показывает контакт только при включённом флаге.
- Тесты: `DogPassportIntegrationTest` (1),
  `PublicDogCardsIntegrationTest` (2), Playwright `dog-passport.spec.ts`,
  `public-dogs.spec.ts` (mobile+desktop).

### P1-05. Фотогалерея питомца (без видео)

Улучшает №8; статус остаётся «Частично» (нет видео, привязки к событиям и
публичных подборок).

- `V39__dog_gallery_photos.sql`: `attachments.purpose` дополнен `GALLERY`;
  `dog_gallery_photos` (`id`, `dog_id`, `attachment_id` UNIQUE, `caption`,
  `captured_on`, `created_by`, `created_at`) с каскадным удалением и индексом
  по `(dog_id, captured_on DESC, created_at DESC)`.
- Backend: `com.doghood.gallery` (entity/repository/service/controller),
  `GET/POST/DELETE /api/v1/dogs/{dogId}/gallery`. Чтение — все роли семьи,
  загрузка/удаление — `OWNER`/`FAMILY_ADMIN`, чужая собака → 404. Файл идёт
  через `AttachmentService` (сигнатура JPEG/PNG/WebP, антивирус, очистка
  метаданных, приватное S3, presigned URL); PDF отклоняется. Метаданные
  галереи добавлены в JSON-экспорт аккаунта (`galleryPhotos`).
- UI `/dog/{id}/gallery` + вкладка «Галерея» в `DogTabs`: загрузка с подписью и
  датой снимка, сортировка «сначала новые/старые», сетка, удаление; `MEMBER`
  видит только чтение.
- Тесты: `DogGalleryIntegrationTest` (1; MinIO + PostGIS, роли, сортировка,
  отклонение PDF/пустого файла/длинной подписи, экспорт, удаление вложения),
  Playwright `dog-gallery.spec.ts` (4: owner и read-only member, mobile+desktop).

### P1-06. Слой потеряшек на карте

- `DogMap` — отдельный слой `lostPets` с маркерами LOST/FOUND и попапом на
  `/lost-pets`; `/map` — чекбокс «Показать активные объявления о потеряшках»,
  загрузка только по включению, состояния загрузки/ошибки/повтора, счётчик.
- Тест Playwright `map.spec.ts` (ошибка → повтор → маркер, mobile+desktop).

### P1-08. Офлайн-фолбэк PWA

- Новая страница `/offline`, service worker `doghood-shell-v3` кэширует её и
  возвращает при сетевой ошибке навигации.
- Тест Playwright `pwa-offline.spec.ts` (offline-страница; сетевая ошибка
  входа показывает понятный баннер).

### P1-09. Чек-лист устройств, доступности и мониторинга

- Создан `docs/qa-accessibility-monitoring.md`: реальные iOS/Android, PWA-
  установка, клавиатура/масштаб, VoiceOver/TalkBack, контраст, мониторинг,
  алерты и runbook инцидентов. Проверки не проводились — пункты открыты.

### P0-07 / P0-06: камеральная юридическая проверка и список провайдеров

- `docs/legal/COMPLIANCE_REVIEW_REPORT.md`: сверка кода и черновиков с
  опубликованными на 27.12.2026 текстами 152-ФЗ (ст. 9, 10, 10.1, 12, 18,
  21, 22), 149-ФЗ (ст. 10.1) и ГК РФ; 20 findings, 6 блокеров, план закрытия.
  Это не юридическое заключение; оператор/юрист всё ещё нужны.
- `docs/PRODUCTION_PROVIDERS.md`: локальный режим P0-06, минимальный список
  внешних провайдеров (домен, VPS в РФ, PostgreSQL/PostGIS, S3, SMTP,
  Telegram, VAPID, карты, мониторинг, бэкапы, секреты), соответствие env и
  требования 152-ФЗ по локализации/трансграничной передаче.
- Код согласий/юридических страниц намеренно не активирован до утверждения
  текстов и реквизитов оператора.

### Документация этапа

- Созданы/обновлены: `docs/PRODUCT_AUDIT.md`, `docs/ROADMAP.md`,
  `docs/SALE_READINESS.md`, `docs/KNOWN_LIMITATIONS.md`,
  `docs/IMPLEMENTATION_LOG.md`, `docs/BUYER_PACKAGE.md`,
  `docs/HANDOVER_CHECKLIST.md`, `docs/legal/*` (черновики),
  `docs/sale/*` (черновики), `docs/pilot/*`.

### D2. Редизайн по прототипу `docs/doghood-prototype.html`

- Новый слой `frontend/src/design-system/prototype.css` (подключается после
  `tokens.css`, `ui.css`, `redesign.css`): верхняя панель с брендом и
  переключателем темы, десктопный сайдбар 220 px с группами «Основное» /
  «Мои сервисы» / «Ещё», мобильный нижний док только на ≤760 px, контентная
  колонка 760/560 px, карточки 24 px, заголовки с eyebrow, hero-градиент,
  плитки, компактные списки-строки, кнопки 14 px, поля 13 px и chip-вкладки.
- Новые компоненты `AppTopbar`, `AppSidebar`; `layout.tsx` и `Screen.tsx`
  обновлены; `WeightChart` получил заливку области под графиком.
- Все 38 маршрутов и функциональность сохранены; backend не менялся.
- Доработка по замечаниям: вход и подтверждение email для завершённого
  онбординга ведут на `/` (главную), а не на `/profile`; главная проверяет
  наличие собак и при существующем питомце предлагает создать напоминание, а
  не добавить собаку; hero-блок показывается и после авторизации; сайдбар и
  нижний док используют подписи/символы прототипа (`Мой кабинет`, «Лента»,
  «Модерация»); «Админ-панель» вынесена отдельной ссылкой и видна только
  `ADMIN`, «Модерация» — только `MODERATOR`/`ADMIN`; экран входа
  центрируется без сайдбара; «Профиль» в десктопном сайдбаре ведёт в
  публичный профиль `/u/{username}`; карточки публикаций в профиле получили
  внутренние отступы и не «съезжают» влево.
- Проверки: frontend lint/typecheck/build — чисто; полный Playwright — **214
  сценариев, 214 passed** (mobile + desktop). Попутно устранена гонка заголовка
  загрузки на странице напоминаний: «Загружаем расписание» больше не
  пересекается по подстроке с h1 «Напоминания».

### Проверки (27.12.2026, финальный прогон после P1-03–P1-05)

- Backend targeted: `MedicalAlertsIntegrationTest` (1),
  `AccountLifecycleIntegrationTest` (3), `DogPassportIntegrationTest` (1),
  `PublicDogCardsIntegrationTest` (2), `DogProfilesIntegrationTest` (2),
  `DogGalleryIntegrationTest` (1) — 0 failures/errors.
- Frontend: `npm run lint`, `npm run typecheck`, `npm run build` — без ошибок.
- Playwright targeted: `health-depth.spec.ts` (2), `dog-passport.spec.ts` (2),
  `public-dogs.spec.ts` (4), `dog-gallery.spec.ts` (4) — passed
  (mobile+desktop).
- Полный backend `./mvnw -B verify`: **144 теста, 0 failures/errors,
  BUILD SUCCESS**; SBOM `backend/target/doghood-sbom.json` сформирован.
- Полный Playwright: **214 тестов, 214 passed** (mobile+desktop). В
  `playwright.config.ts` добавлен `expect.timeout` 15 с: при параллельном
  прогоне ленивая компиляция маршрутов Next dev иногда превышала дефолтные 5 с
  (проявлялось на переходах по ссылкам, точечные повторы проходили). В
  `email-verification.spec.ts` задержка мока подтверждения увеличена с 250 мс
  до 2 с, чтобы состояние загрузки не успевало смениться до проверки в
  параллельном прогоне (ранее известный флейк; точечно проходил 12/12).

### Промежуточные проверки (27.12.2026, до P1-03–P1-05)

- Backend targeted: `LostPetReportsIntegrationTest`,
  `LostPetImprovementsIntegrationTest`, `PasswordResetIntegrationTest` — 7
  тестов, 0 failures/errors; `CareCalendarIntegrationTest` +
  `HealthRemindersIntegrationTest` — 5 тестов, 0 failures.
- Frontend: `npm run lint`, `npm run typecheck`, `npm run build` — без ошибок;
  `npm audit --audit-level=high` — 0 уязвимостей.
- Docker: `docker build` для `backend` и `frontend` — успешно;
  `docker compose -f docker-compose.prod.example.yml config` — валиден.
- Playwright targeted: потеряшки (10), восстановление пароля (4), правила (2),
  карта/потеряшки на карте (6), напоминания/календарь заботы (2), offline (4)
  — зелёные (mobile + desktop).
- Полный Playwright: **206 тестов, 205 passed + 1 известный флейк**
  `email-verification`; точечный повтор `email-verification.spec.ts` — 12/12
  passed.
- После P1-02: `HealthStructuredFieldsIntegrationTest` (1) +
  `HealthRemindersIntegrationTest` (4) — 5 тестов, 0 failures; Playwright
  `health-reminders.spec.ts` — 4 passed (mobile + desktop).
- Полный backend `./mvnw -B verify`: **141 тест, 0 failures/errors,
  BUILD SUCCESS**; SBOM `backend/target/doghood-sbom.json` сформирован.
- Live smoke локально (backend jar + Next production server + compose
  PostgreSQL/MinIO/Mailpit): `scripts/ops/smoke.mjs` — **6/6 passed**; процессы
  и контейнеры остановлены после проверки.
- Не проверено: реальные production-провайдеры/домен (P0-06), реальные
  устройства/скринридеры (P1-09), независимый пентест/нагрузочный тест.

## Известные незавершённые задачи

См. `docs/ROADMAP.md`: P0-03 (импорт/проверка), P0-06 (реальные сервисы),
P0-07 (юрист/согласия), P0-09 (финальная упаковка/видео), P0-10 (права и
передача), P0-11 (пилот), P1-07 и проверки P1-09; перед
публичным запуском — юридические требования из
`docs/legal/COMPLIANCE_REVIEW_REPORT.md`.
