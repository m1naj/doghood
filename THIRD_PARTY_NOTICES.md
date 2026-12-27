# Doghood — сторонние компоненты и атрибуция данных (Third-Party Notices)

Дата инженерной сверки: **27.12.2026**. Это краткий перечень сторонних
компонентов и источников данных, которые используются в Doghood. Документ не
является юридическим заключением и не заменяет полные тексты лицензий.

Полные тексты лицензий сторонних компонентов в репозитории не хранятся (за
исключением метаданных в `package.json`/POM); там, где нужен текст, оставлены
плейсхолдеры. Перед распространением приложения или его части владельцу/юристу
нужно приложить соответствующие тексты лицензий и выполнить требования по
уведомлениям (включая Apache-2.0 `NOTICE`, если он есть у компонента).

Подробный реестр и открытые вопросы: [docs/licenses.md](docs/licenses.md).
Чек-лист активов: [docs/ownership-and-assets.md](docs/ownership-and-assets.md).

## 1. Backend (Java / Maven)

Прямые зависимости из `backend/pom.xml` (Spring Boot 4.2.1, Java 21):

- **Spring Boot 4.2.1** — стартеры `actuator`, `data-jpa`, `flyway`,
  `validation`, `json`, `webmvc`, `security`, `mail`, `*-test`,
  `spring-boot-testcontainers`; build-плагин `spring-boot-maven-plugin`.
  Лицензия: **Apache-2.0** — <https://www.apache.org/licenses/LICENSE-2.0>.
  `[ ] приложить текст Apache-2.0 / NOTICE (если применимо)`
- **Flyway (`org.flywaydb:flyway-database-postgresql` 12.11.0)** —
  **Apache-2.0** (OSS-модуль; parent POM `flyway-parent`).
  `[ ] приложить текст Apache-2.0`
- **springdoc-openapi (`org.springdoc:springdoc-openapi-starter-webmvc-ui`
  3.2.1)** — **Apache-2.0** — <https://springdoc.org/>.
  `[ ] приложить текст Apache-2.0`
- **PostgreSQL JDBC Driver (`org.postgresql:postgresql` 42.7.15)** —
  **BSD-2-Clause** — <https://jdbc.postgresql.org/license/>.
  `[ ] приложить текст BSD-2-Clause с copyright-уведомлением`
- **AWS SDK for Java v2 (`software.amazon.awssdk:s3` 2.61.5,
  `url-connection-client` 2.61.5)** — **Apache-2.0** —
  <https://github.com/aws/aws-sdk-java-v2/blob/master/LICENSE.txt>.
  `[ ] приложить текст Apache-2.0 / NOTICE`
- **Testcontainers (`junit-jupiter`, `postgresql` 1.21.4, scope test)** —
  **MIT** — <https://github.com/testcontainers/testcontainers-java/blob/main/LICENSE>.
  `[ ] приложить текст MIT (если тестовые компоненты распространяются)`
- **CycloneDX Maven Plugin 2.9.3** (build-time) — **Apache-2.0** —
  <https://github.com/CycloneDX/cyclonedx-maven-plugin>.

Транзитивные зависимости backend (Spring Framework, Spring Security, Hibernate
ORM, Tomcat, Jackson, Jakarta Mail, AWS SDK core и др.) перечислены в
CycloneDX SBOM, который создаётся командой `cd backend && ./mvnw -B verify` в
файле `backend/target/doghood-sbom.json` (в CI — шаг «Build, test and generate
SBOM», артефакт `backend-sbom`; на момент сверки локальный файл ещё не
сгенерирован). SBOM не включает test scope. Тексты лицензий транзитивных
компонентов нужно проверять по SBOM перед распространением.

## 2. Frontend (npm / Next.js)

Прямые зависимости из `frontend/package.json` (lock-файл:
`frontend/package-lock.json`, 406 пакетов):

- **Leaflet 1.9.4** — **BSD-2-Clause** —
  <https://github.com/Leaflet/Leaflet/blob/main/LICENSE>.
  `[ ] приложить текст BSD-2-Clause с copyright-уведомлением`
- **Next.js 16.5.3** — **MIT** — <https://github.com/vercel/next.js/blob/canary/license.md>.
- **React 19.3.1**, **React DOM 19.3.1** — **MIT** —
  <https://github.com/facebook/react/blob/main/LICENSE>.
- **TypeScript 5.9.3** (dev) — **Apache-2.0** — <https://github.com/microsoft/TypeScript/blob/main/LICENSE.txt>.
- **Playwright (`@playwright/test` 1.66.1)** (dev) — **Apache-2.0** —
  <https://github.com/microsoft/playwright/blob/main/LICENSE>.
- **ESLint 10.17.0** (dev) — **MIT** — <https://github.com/eslint/eslint/blob/main/LICENSE>.
  **eslint-config-next 16.5.3** (dev) — **MIT**.
- **`@types/leaflet` 1.9.23, `@types/node` 24.19.5, `@types/react` 19.3.4,
  `@types/react-dom` 19.3.0** (dev) — **MIT** (DefinitelyTyped).

`[ ] приложить тексты MIT/Apache-2.0/BSD-2-Clause для распространяемых
frontend-пакетов (полный набор — по package-lock.json)`

Транзитивные пакеты frontend зафиксированы в `frontend/package-lock.json`.
Среди них есть компоненты, требующие внимания юриста:

- **`@img/sharp-libvips-*` / `@img/sharp-*`** (optional-бинарники для `sharp`,
  транзитивно от Next.js) — **LGPL-3.0-or-later** (часть пакетов —
  `Apache-2.0 AND LGPL-3.0-or-later`). `[ ] проверить LGPL-обязательства или
  исключить пакеты из поставки`
- **`axe-core`** (dev-дерево линтера) — **MPL-2.0**.
- **`caniuse-lite`** — **CC-BY-4.0** (данные browserslist); **`language-subtag-registry`** —
  **CC0-1.0**; **`minimatch`** и связанные — **BlueOak-1.0.0**.
- Отдельный SBOM/SBOM-гейт для frontend отсутствует; ориентир —
  `package-lock.json` и поле `license` в `node_modules/*/package.json`.

## 3. Данные и атрибуция

- **© OpenStreetMap contributors**, данные OpenStreetMap доступны по лицензии
  **Open Database License (ODbL) 1.0** — <https://www.openstreetmap.org/copyright>,
  текст: <https://opendatacommons.org/licenses/odbl/1-0/>.
  Используется в: тайлах карты (`DogMap.tsx`, атрибуция «© OpenStreetMap
  contributors» со ссылкой на copyright и ссылкой «Сообщить об ошибке на
  карте»), результатах геокодера (Nominatim-совместимый прокси) и пилотном
  наборе мест Новосибирска `docs/pilot/novosibirsk-places-import.json` /
  `novosibirsk-places-review.csv` (60 кандидатов, выгрузка через Overpass API
  27.12.2026; атрибуция в `sourceName`/`sourceReference`).
  `[ ] приложить текст ODbL 1.0`; `[ ] согласовать с юристом формулировку
  атрибуции и share-alike для производных БД`
- **Справочник городов России `hflabs/city`** — <https://github.com/hflabs/city>
  (на основе списка городов России из Википедии), по данным репозитория
  лицензия **CC BY-SA 4.0** — <https://creativecommons.org/licenses/by-sa/4.0/>.
  Используется в `backend/src/main/resources/db/migration/V7__russian_cities.sql`
  (1116 городов; регионы, координаты и часовые пояса нормализованы для
  Doghood). Атрибуция указана в заголовке миграции, `README.md` и
  `docs/architecture.md`; в UI не выводится.
  `[ ] приложить текст CC BY-SA 4.0`; `[ ] указать изменения (нормализация)
  и проверить share-alike-обязательства`
- Демо-места в `V5__places.sql` — синтетические данные проекта, не сторонний
  материал; в production отключены (`DOG_PLACES_DEMO_FIXTURES=false`).

## 4. Сервисы и API (не библиотеки; действуют их собственные условия)

- **Публичный tile-сервер OpenStreetMap** (`tile.openstreetmap.org`, значение
  по умолчанию `NEXT_PUBLIC_MAP_TILE_URL`) — OSMF Tile Usage Policy:
  <https://operations.osmfoundation.org/policies/tiles/>. Best-effort, без SLA;
  атрибуция обязательна; массовая загрузка/prefetch/offline запрещены.
- **Публичный Nominatim** (`nominatim.openstreetmap.org`, значение по умолчанию
  `DOG_GEOCODING_BASE_URL`) — Nominatim Usage Policy:
  <https://operations.osmfoundation.org/policies/nominatim/>. Не более 1
  запроса/с, идентифицирующий User-Agent, кэширование, без autocomplete и
  массовых запросов, без SLA.
- **Overpass API** — использован только для подготовки пилотной выгрузки
  `docs/pilot/`; в рантайме не вызывается.
- **Telegram Bot API** — <https://core.telegram.org/bots/api>; условия
  Telegram: <https://telegram.org/tos>. Используется для подтверждения
  телефона через бота (`/api/v1/telegram/webhook`).
- **Web Push** — открытые протоколы W3C/IETF (Push API, RFC 8030/8291/8292);
  доставка через push-сервисы браузеров (Mozilla, Google FCM, Apple, Microsoft
  WNS), перечисленные в `DOG_PUSH_ALLOWED_HOSTS`.
- **SMTP-провайдер** — на продакшене не выбран; локально Mailpit.
- **S3-совместимое хранилище** — провайдер на продакшене не выбран; локально
  MinIO (только для разработки/тестов).

Условия и договоры с провайдерами (включая обработку персональных данных)
должны быть оформлены отдельно; см. `docs/ownership-and-assets.md`.

## 5. Локальная инфраструктура (Docker, не входит в код приложения)

- `postgis/postgis:16-3.4` — PostgreSQL License + PostGIS (GPL-2.0-or-later);
- `axllent/mailpit:v1.35` — MIT;
- `clamav/clamav:stable-debian` — ClamAV (GPL-2.0), используется как отдельный
  демон по TCP;
- `bitnamilegacy/minio:latest` — MinIO (AGPL-3.0), тег `legacy`;
- `caddy:2-alpine` — Apache-2.0;
- базовые образы сборки/рантайма: `maven:3.9-eclipse-temurin-21`,
  `eclipse-temurin:21-jre-jammy`, `node:24-alpine`.

`[ ] проверить условия образов перед поставкой/развёртыванием продукта`

## 6. Что приложить перед распространением (чек-лист)

- [ ] Текст лицензии проекта / проприетарное уведомление (решение владельца и
      юриста; в репозитории корневого `LICENSE` нет).
- [ ] Тексты Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, ISC для
      распространяемых backend- и frontend-компонентов и их copyright-уведомления.
- [ ] `NOTICE` для компонентов Apache-2.0, если он предусмотрен компонентом.
- [ ] Решение по LGPL-3.0-or-later (`@img/sharp-*`), MPL-2.0 (`axe-core`) и
      другим dev/optional-компонентам.
- [ ] Текст ODbL 1.0 и утверждённая формулировка атрибуции OSM для карты,
      геокодера и пилотного набора мест.
- [ ] Текст CC BY-SA 4.0 и атрибуция `hflabs/city` (включая решение о выводе
      в UI).
- [ ] SBOM backend (`backend/target/doghood-sbom.json`), сгенерированный
      `./mvnw -B verify`, приложен к поставке/data room.
- [ ] Результаты `npm audit` и, при необходимости, SBOM frontend.

_Полные тексты лицензий в репозитории отсутствуют; ссылки выше ведут на
официальные страницы лицензий и репозитории проектов._
