# Doghood — реестр лицензий и сторонних компонентов

Дата инженерной сверки: **27.12.2026**. Документ носит инженерный характер и
**не является юридическим заключением**. Он фиксирует только то, что можно
установить по репозиторию, lock-файлам, метаданным установленных пакетов и
POM-файлам в локальном Maven-кэше (`~/.m2/repository`).

Источники проверки: `backend/pom.xml`, `frontend/package.json`,
`frontend/package-lock.json` (lockfileVersion 3), `package.json` в
`frontend/node_modules/*`, POM прямых зависимостей в `~/.m2/repository`,
`backend/src/main/resources/db/migration/*.sql`, `frontend/public/*`,
`frontend/src/**`, `docs/*`, `README.md`.

Связанные документы: [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md),
[ownership-and-assets.md](ownership-and-assets.md),
[SALE_READINESS.md](SALE_READINESS.md).

## 1. Сводка: чего сейчас нет

- **Нет корневого `LICENSE`** (и `COPYING`/`NOTICE`) — лицензия проекта не
  выбрана и не зафиксирована.
- **`backend/pom.xml`:** блок `<licenses>` пустой (`<license/>`).
- **`frontend/package.json`:** `"private": true`, поле `license` отсутствует.
- **Нет формального юридического обзора** лицензий, условий OSM/ODbL, CC BY-SA
  и copyleft-обязательств.
- **Нет автоматической проверки лицензионной совместимости в CI.** В CI есть
  только `npm audit --audit-level=high` (уязвимости, не лицензии) и генерация
  Maven CycloneDX SBOM; license-checker / license-maven-plugin / FOSSA и
  подобных гейтов нет, сборка при появлении несовместимой лицензии не падает.
- **Выбор лицензии проекта или проприетарного уведомления — за владельцем и
  юристом.** Этот документ ничего не выбирает и не заявляет правообладателя.
- **Copyleft и share-alike требуют отдельного решения юриста:** LGPL-3.0-or-later
  в optional-бинарниках `@img/sharp-*` (транзитивно от Next.js), MPL-2.0
  (`axe-core`, dev-дерево линтера), CC BY-SA 4.0 (справочник городов
  `hflabs/city`), ODbL 1.0 (данные OpenStreetMap и пилотный набор мест).

## 2. Backend: прямые зависимости (`backend/pom.xml`)

Родитель: `org.springframework.boot:spring-boot-starter-parent:4.2.1`
(Apache-2.0). Java 21. Лицензии взяты из POM в `~/.m2/repository` (для
модулей без собственного блока `<licenses>` — из родительского POM).

| Зависимость | Версия | Scope | Лицензия (по метаданным) |
|---|---|---|---|
| `spring-boot-starter-actuator` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-data-jpa` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-flyway` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-validation` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-json` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-webmvc` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-security` | 4.2.1 | compile | Apache-2.0 |
| `spring-boot-starter-mail` | 4.2.1 | compile | Apache-2.0 |
| `org.flywaydb:flyway-database-postgresql` | 12.11.0 (managed) | compile | Apache-2.0 (parent `flyway-parent`; у Flyway есть платные редакции — используется OSS-модуль) |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | 3.2.1 | compile | Apache-2.0 (parent `springdoc-openapi`) |
| `org.postgresql:postgresql` | 42.7.15 (managed) | runtime | BSD-2-Clause |
| `software.amazon.awssdk:s3` | 2.61.5 | compile | Apache-2.0 (parent `aws-sdk-java-pom`) |
| `software.amazon.awssdk:url-connection-client` | 2.61.5 | compile | Apache-2.0 (parent `aws-sdk-java-pom`) |
| `spring-boot-starter-actuator-test` | 4.2.1 | test | Apache-2.0 |
| `spring-boot-starter-data-jpa-test` | 4.2.1 | test | Apache-2.0 |
| `spring-boot-starter-flyway-test` | 4.2.1 | test | Apache-2.0 |
| `spring-boot-starter-validation-test` | 4.2.1 | test | Apache-2.0 |
| `spring-boot-starter-webmvc-test` | 4.2.1 | test | Apache-2.0 |
| `spring-boot-testcontainers` | 4.2.1 | test | Apache-2.0 |
| `org.testcontainers:junit-jupiter` | 1.21.4 (задан в `pom.xml`) | test | MIT |
| `org.testcontainers:postgresql` | 1.21.4 (задан в `pom.xml`) | test | MIT |
| `spring-boot-maven-plugin` (build) | 4.2.1 | build | Apache-2.0 |
| `org.cyclonedx:cyclonedx-maven-plugin` (build) | 2.9.3 | build | Apache-2.0 |

Примечания:

- У Spring Boot starters собственный код — Apache-2.0, но они тянут
  транзитивные библиотеки (Spring Framework, Spring Security, Hibernate ORM,
  Tomcat, Jackson, Jakarta Mail и др.) со своими лицензиями. Их нужно смотреть
  в SBOM, а не считать все Apache-2.0.
- В `pom.xml` нет `jjwt` или библиотеки Web Push: Web Push реализован
  средствами JDK (RFC 8291/8188/8292), JWT-зависимостей в коде нет.
- Импорты в `backend/src/main/java` ограничены `com.doghood`, `org.springframework`,
  `jakarta.*`, `software.amazon.awssdk`, `tools.jackson`, `org.slf4j` и JDK.
- **SBOM:** плагин `cyclonedx-maven-plugin:2.9.3` добавлен в `backend/pom.xml`
  (execution на фазе `verify`, `makeAggregateBom`, `outputFormat=json`,
  `includeTestScope=false`) и пишет `backend/target/doghood-sbom.json`. В CI
  (`.github/workflows/ci.yml`, job `backend`) шаг «Build, test and generate
  SBOM» выполняет `./mvnw -B verify` и загружает артефакт `backend-sbom`.
  На момент проверки в локальном `backend/target/` файла `doghood-sbom.json`
  ещё нет — его создаёт запуск `cd backend && ./mvnw -B verify`. SBOM
  покрывает транзитивные зависимости compile/runtime scope, **не** test scope
  и **не** frontend.

## 3. Frontend: прямые зависимости (`frontend/package.json`)

Версии и лицензии сверены по `package.json` установленных пакетов в
`frontend/node_modules` и по `frontend/package-lock.json`.

| Пакет | В `package.json` | В `package-lock.json` | Тип | Лицензия |
|---|---|---|---|---|
| `leaflet` | 1.9.4 | 1.9.4 | dependencies | BSD-2-Clause |
| `next` | 16.5.3 | 16.5.3 | dependencies | MIT |
| `react` | 19.3.1 | 19.3.1 | dependencies | MIT |
| `react-dom` | 19.3.1 | 19.3.1 | dependencies | MIT |
| `@playwright/test` | 1.66.1 | 1.66.1 | devDependencies | Apache-2.0 |
| `@types/leaflet` | 1.9.23 | 1.9.23 | devDependencies | MIT |
| `@types/node` | ^24.0.0 | 24.19.5 | devDependencies | MIT |
| `@types/react` | ^19.3.4 | 19.3.4 | devDependencies | MIT |
| `@types/react-dom` | ^19.3.0 | 19.3.0 | devDependencies | MIT |
| `eslint` | ^10.17.0 | 10.17.0 | devDependencies | MIT |
| `eslint-config-next` | 16.5.3 | 16.5.3 | devDependencies | MIT |
| `typescript` | ^5.9.3 | 5.9.3 | devDependencies | Apache-2.0 |

Транзитивные пакеты (сводка по полю `license` в `frontend/package-lock.json`,
всего 406 пакетов, включая optional-платформенные сборки, которые могут не
устанавливаться на конкретной ОС):

| Лицензия | Кол-во |
|---|---:|
| MIT | 325 |
| Apache-2.0 | 36 |
| ISC | 16 |
| LGPL-3.0-or-later | 10 |
| BSD-2-Clause | 7 |
| Apache-2.0 AND LGPL-3.0-or-later | 3 |
| BlueOak-1.0.0 | 2 |
| BSD-3-Clause | 2 |
| Apache-2.0 AND LGPL-3.0-or-later AND MIT | 1 |
| MPL-2.0 | 1 |
| CC-BY-4.0 | 1 |
| CC0-1.0 | 1 |
| 0BSD | 1 |

Что важно в транзитивном дереве (по `node_modules`, установлено 342 пакета из
406; остальные — optional-бинарники других платформ):

- `LGPL-3.0-or-later` и `Apache-2.0 AND LGPL-3.0-or-later` — это
  `@img/sharp-libvips-*` / `@img/sharp-*` (prebuilt-бинарники libvips для
  `sharp`, optional-зависимость Next.js для оптимизации изображений;
  локально установлен `@img/sharp-win32-x64`).
- `MPL-2.0` — `axe-core` (транзитивно из dev-дерева линтера,
  `eslint-plugin-jsx-a11y` → `eslint-config-next`).
- `CC-BY-4.0` — `caniuse-lite` (данные для browserslist, dev/build-time).
- `CC0-1.0` — `language-subtag-registry`.
- `BlueOak-1.0.0` — `minimatch` и связанные пакеты.
- Отдельный SBOM для frontend не генерируется; источник — `package-lock.json`
  и `node_modules/*/package.json`.

## 4. Данные и сервисы (не библиотеки)

| Что | Где в проекте | Условия / лицензия | Что требуется |
|---|---|---|---|
| OpenStreetMap data | Тайлы карты в UI, ответы геокодера, пилотный набор мест `docs/pilot/` | **ODbL 1.0**, <https://www.openstreetmap.org/copyright>; обязательна атрибуция «© OpenStreetMap contributors», share-alike для производных баз данных | Юристу — оценить, является ли БД/выгрузка производной базой (Produced Work vs Derivative Database), и согласовать формулировку атрибуции |
| Публичный tile-сервер `tile.openstreetmap.org` | Значение по умолчанию `NEXT_PUBLIC_MAP_TILE_URL` в `DogMap.tsx` | OSMF Tile Usage Policy, <https://operations.osmfoundation.org/policies/tiles/>: best-effort без SLA, видимая атрибуция, без массовой загрузки/prefetch/offline, корректный Referer/User-Agent, кэширование | Для продакшена выбрать self-hosted или коммерческого провайдера; проверить трафик и условия |
| Публичный Nominatim `nominatim.openstreetmap.org` | Значение по умолчанию `DOG_GEOCODING_BASE_URL`; прокси `GET /api/v1/geo/search` | Nominatim Usage Policy, <https://operations.osmfoundation.org/policies/nominatim/>: не более 1 запроса/с, идентифицирующий User-Agent с контактом, кэширование, без autocomplete, массовых и систематических запросов, без SLA | Для продакшена — self-hosted или коммерческий провайдер; контакт в `DOG_GEOCODING_USER_AGENT` сейчас placeholder (`doghood.example`) |
| Overpass API | Только источник пилотной выгрузки `docs/pilot/` (27.12.2026), в рантайме не вызывается | Публичный сервис; данные — OSM/ODbL | Зафиксировать дату/условия выгрузки; перед импортом — проверка юристом |
| Leaflet | `frontend/src/components/DogMap.tsx`, `leaflet/dist/leaflet.css` | BSD-2-Clause (код); растровые тайлы — отдельно, по условиям провайдера | Соблюсти BSD-2-Clause (авторское право, текст лицензии); иконки маркеров не используются (`circleMarker`) |
| Справочник городов `hflabs/city` | `V7__russian_cities.sql` (1116 городов: 1115 вставлены + строка Москвы обновлена), нормализованные регионы/часовые пояса | **CC BY-SA 4.0** по данным репозитория (<https://github.com/hflabs/city>, на основе списка городов России из Википедии); атрибуция указана в заголовке миграции, `README.md`, `docs/architecture.md`, `docs/open-questions.md` | Юристу — оценить, является ли таблица городов адаптированной БД (share-alike), достаточно ли атрибуции в документации (в UI она не выводится) |
| Telegram Bot API | `TelegramBotApiClient`, вебхук `/api/v1/telegram/webhook`, `scripts/ops/telegram-webhook.mjs` | Сервис, не библиотека; условия Telegram для ботов и платформы (<https://telegram.org/tos>, <https://core.telegram.org/bots/api>) | Проверить условия Bot API/бот-платформы и политику конфиденциальности; владелец бота в BotFather |
| Web Push | `push_subscriptions`/`push_outbox`, JDK-крипто (RFC 8291/8188/8292), VAPID | Протоколы W3C/IETF; доставка идёт через push-сервисы браузеров (в `allowed-hosts` по умолчанию: `.push.services.mozilla.com`, `fcm.googleapis.com`, `web.push.apple.com`, `.notify.windows.com`) | Условия push-провайдеров; владение VAPID-ключом и subject; без сторонней библиотеки |
| SMTP-провайдер | `spring-boot-starter-mail` + `email_outbox`; локально Mailpit | Сервис; библиотека Jakarta Mail приходит транзитивно (см. SBOM) | Договор/DPA с провайдером, sender-домен, SPF/DKIM/DMARC; локально — Mailpit (MIT) |
| S3-совместимое хранилище | AWS SDK v2 (`s3`, `url-connection-client`); локально MinIO | Сервис; SDK — Apache-2.0 | Договор/DPA с провайдером, бакет, ключи; локальный MinIO — только для разработки |
| ClamAV | Отдельный демон по TCP (`DOG_FILES_ANTIVIRUS_CLAMAV_HOST/PORT`), локально образ `clamav/clamav:stable-debian` | Отдельный процесс, не библиотека в коде (ClamAV распространяется под GPL-2.0) | Проверить условия использования/поставки образа; код с ClamAV не линкуется |

Инфраструктурные образы (не входят в исходный код и не распространяются как
часть приложения, но используются в `docker-compose.yml` /
`docker-compose.prod.example.yml` / Dockerfile): `postgis/postgis:16-3.4`
(PostgreSQL License + PostGIS GPL-2.0-or-later), `axllent/mailpit:v1.35` (MIT),
`bitnamilegacy/minio:latest` (MinIO AGPL-3.0; тег `bitnamilegacy` — отдельный
риск поддержки/поставки), `clamav/clamav:stable-debian`, `caddy:2-alpine`
(Apache-2.0), базовые образы `maven:3.9-eclipse-temurin-21`,
`eclipse-temurin:21-jre-jammy`, `node:24-alpine`. Условия образов должен
проверить тот, кто будет поставлять/разворачивать продукт.

## 5. Ассеты

| Ассет | Факт в репозитории | Лицензия / статус |
|---|---|---|
| Шрифты | В `frontend/src/design-system/tokens.css` только системный стек: `-apple-system, BlinkMacSystemFont, "SF Pro Display", "SF Pro Text", "Inter", "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif`; `@font-face` и файлов шрифтов (`.woff*`, `.ttf`, `.otf`) в репозитории нет; `docs/design-system.md`: «no web fonts requested» | Шрифты не поставляются с приложением; используются установленные в ОС. Если позже добавить веб-шрифты — появятся их лицензии (например, OFL) |
| Иконки | 24 инлайновых `<svg>` в 7 файлах `frontend/src` (`BottomNav`, `CommunityComments`, `page`, `PhotoAttachButton`, `PostMenu`, `ReactionBar`, `SettingsGearLink`); библиотеки иконок в зависимостях нет | Авторство и происхождение в репозитории не зафиксированы — **требует подтверждения владельца**; проверить, не скопированы ли из наборов с иной лицензией |
| Логотип / иконка приложения | `frontend/public/icon.svg` — SVG 512×512 (зелёный скруглённый квадрат `#166b5b` с белой фигурой, похожей на «D»), используется в `manifest.webmanifest` и `layout.tsx`; PNG-иконок, splash-экранов и wordmark нет (`docs/design-system.md` фиксирует их как открытый пункт) | Автор, источник и права не зафиксированы — **требует подтверждения владельца**; проверка товарного знака «Doghood» не проводилась |
| Фото, изображения, музыка, видео | Бинарных файлов изображений/аудио/видео в git нет; `frontend/public` содержит только `icon.svg`, `manifest.webmanifest`, `sw.js`. Тестовые фикстуры — синтетические: 1×1 PNG в base64/data-URL в Playwright-спеках и PNG/JPEG из Base64 в backend-тестах | Сторонних произведений в репозитории не обнаружено; фикстуры — производные тестовых данных |
| Документы | `docs/*.md`, `README.md`, `frontend/README.md`, `backend/HELP.md`; в рабочем дереве есть нетрекаемый `docs/Doghood_полный_каталог_и_оценка_продажи_filled.docx` (54 КБ, бизнес-аудит/каталог) | Авторство текстов и docx не зафиксировано — **требует подтверждения владельца**; docx не входит в git (untracked) |
| Демо-данные и справочники | Демо-места в `V5__places.sql` синтетические, включаются флагом `DOG_PLACES_DEMO_FIXTURES` (в prod выключены); города — `hflabs/city` (CC BY-SA 4.0); пилотные места Новосибирска — OSM/ODbL (`docs/pilot/`, 60 кандидатов, не в git) | См. раздел 4 |

## 6. Что проверить юристу / владельцу

| № | Вопрос | Почему важно | Кто решает | Где зафиксировано |
|---:|---|---|---|---|
| 1 | Выбор лицензии проекта или проприетарного уведомления; добавить корневой `LICENSE`/`NOTICE` | Лицензия на код сейчас явно не предоставлена; покупателю нужны определённые права (исключительные или по лицензии) | Владелец + юрист | этого документа нет; `SALE_READINESS.md` |
| 2 | Заполнить или осознанно убрать `<licenses>` в `backend/pom.xml`, добавить `license` в `frontend/package.json` | Метаданные пакетов сейчас пустые/private | Владелец | `backend/pom.xml`, `frontend/package.json` |
| 3 | Условия MIT/Apache-2.0/BSD-2-Clause/ISC при распространении: сохранение copyright- и license-текстов, Apache-2.0 `NOTICE` | Обязательства по уведомлениям для прямых и транзитивных зависимостей | Юрист | `THIRD_PARTY_NOTICES.md`, SBOM |
| 4 | LGPL-3.0-or-later в `@img/sharp-libvips-*` / `@img/sharp-*` (optional, Next.js image optimization) | LGPL-обязательства при распространении бинарников; проверить, используется ли `sharp` в сборке/рантайме | Юрист | `package-lock.json`, SBOM frontend отсутствует |
| 5 | MPL-2.0 (`axe-core`, dev) и другие dev-зависимости (Playwright, ESLint, TypeScript) | Dev-инструменты обычно не распространяются, но их присутствие в поставке/CI нужно исключить или оговорить | Юрист | `package-lock.json` |
| 6 | Flyway: используется OSS-модуль (Apache-2.0); подтвердить отсутствие платных модулей | Исключить попадание коммерческих компонентов Flyway | Инженер + юрист | `pom.xml` |
| 7 | ODbL 1.0: атрибуция «© OpenStreetMap contributors», share-alike для производных БД, статус `docs/pilot/` и ответов геокодера | Карта, геокодер и пилотный набор — данные OSM; от этого зависит, что можно передавать покупателю и как публиковать | Юрист | `docs/pilot/README.md`, `README.md`, `DogMap.tsx` |
| 8 | Публичные tile-сервер и Nominatim в продакшене vs self-hosted/коммерческий провайдер | Публичные сервисы best-effort, без SLA и с ограничениями политик; коммерческое использование и нагрузка требуют провайдера | Владелец + юрист + инженер | `docs/open-questions.md`, `README.md` |
| 9 | CC BY-SA 4.0 (`hflabs/city`): атрибуция, доля изменений (нормализация), производная БД, вывод атрибуции в UI | Сейчас атрибуция только в документации/миграции, не в интерфейсе | Юрист | `V7__russian_cities.sql`, `README.md` |
| 10 | Telegram Bot API: условия бота, владелец бота, обработка контактов/телефонов | Сервис и персональные данные; бот зарегистрирован на аккаунт владельца | Владелец + юрист | `docs/open-questions.md`, `.env.production.example` |
| 11 | Web Push, SMTP, S3: условия провайдеров, DPA, владение ключами/VAPID/доменом отправителя | Договоры и передача аккаунтов при продаже | Владелец + юрист | `docs/operations.md`, `docs/launch-readiness.md` |
| 12 | ClamAV (GPL-2.0) как отдельный сервис; образы PostGIS (GPL-2.0-or-later) и MinIO (AGPL-3.0, тег `bitnamilegacy`) | Условия поставки/использования инфраструктурных образов | Юрист + инженер | `docker-compose*.yml`, Dockerfile |
| 13 | Права на логотип `icon.svg`, инлайновые иконки, тексты UI и документацию, docx-файл | Авторство в репозитории не зафиксировано | Владелец | `docs/ownership-and-assets.md` |
| 14 | Товарный знак «Doghood» | Проверка и регистрация не проводились | Владелец + юрист | — |
| 15 | Автоматический лицензионный гейт в CI (license-checker/лицензионный плагин, SBOM frontend, политика допустимых лицензий) | Сейчас проверка только ручная; новые зависимости могут нарушить совместимость незаметно | Владелец + инженер | `.github/workflows/ci.yml` |
| 16 | Политики конфиденциальности, согласия, обработка ПДн (вне этого реестра) | Связано с OSM-атрибуцией, Telegram и провайдерами | Юрист | `docs/SALE_READINESS.md` |
