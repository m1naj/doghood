# Doghood — провайдеры и доступы для P0-06

Обновлено: 27.12.2026. Пока реальные домен/хостинг недоступны, P0-06
выполняется **локально** (Docker Compose + dev-профиль). Ниже — что уже
работает локально, какие внешние провайдеры понадобятся позже и какие
переменные окружения им соответствуют.

> Секреты не присылать в чат и не коммитить. Для реального стенда они
> передаются через менеджер секретов/защищённый env-файл на сервере.

## 1. Локальный режим (сейчас)

Уже есть в репозитории:

- PostgreSQL 16 + PostGIS, MinIO (S3 API), Mailpit (SMTP + веб-интерфейс),
  ClamAV — сервисы `docker-compose.yml`;
- backend запускается локально `./mvnw spring-boot:run` или из jar;
- frontend — `npm run dev`/`npm run build && npm run start`;
- проверка: `node scripts/ops/smoke.mjs --api http://127.0.0.1:8080 --web http://127.0.0.1:3000`;
- письма видны в Mailpit (`http://127.0.0.1:8025`), файлы — в MinIO.

**Что локально не проверяется по-настоящему:** доставка писем наружу,
SPF/DKIM/DMARC, реальный HTTPS/домен, Telegram webhook из интернета,
браузерный Web Push через push-сервисы, production S3 lifecycle/versioning,
PITR/offsite-бэкапы, внешний uptime-мониторинг. Локальный стенд нельзя
называть production. Для локального пилота без внешних участников можно
использовать только синтетические данные.

## 2. Что нужно для внешнего staging/pilot (когда появится возможность)

Минимальный набор:

| # | Что | Зачем | Примеры (не обязательны) | Что нужно от владельца |
|---|---|---|---|---|
| 1 | **Домен + DNS** | HTTPS, письма, webhook, CORS | любой аккредитованный регистратор; DNS-панель | домен (например `app.example.ru`), доступ к DNS или человеку, который внесёт A/AAAA/CNAME/TXT (SPF/DKIM/DMARC) |
| 2 | **VPS/хостинг в РФ** | API, web, Caddy, ClamAV, мониторинг | Selectel, Timeweb Cloud, Yandex Cloud, VK Cloud, REG.RU и аналоги | SSH/доступ к серверу, 2 vCPU / 4 ГБ RAM минимум (лучше 4 vCPU / 8 ГБ), 40+ ГБ SSD, порты 80/443 |
| 3 | **PostgreSQL 16 + PostGIS** | основная БД и PITR | managed PostgreSQL с PostGIS и PITR у российского провайдера; иначе self-hosted PostgreSQL на VPS + pgBackRest/WAL-G | `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, подтверждение PITR/бэкапов |
| 4 | **S3-совместимое хранилище в РФ** | приватные файлы, аватары, quarantine | Selectel Object Storage, Yandex Object Storage, VK Object Storage, Timeweb S3 | endpoint/region/bucket/access key/secret key; private ACL; versioning/lifecycle |
| 5 | **SMTP в РФ** | подтверждение email, сброс пароля, приглашения, уведомления | Yandex 360 для бизнеса, Mail.ru для бизнеса, Selectel, Timeweb, Unisender, SendPulse и аналоги | host/port/username/password, from-адрес, подтверждение владения доменом, DNS-записи SPF/DKIM/DMARC |
| 6 | **Telegram-бот** (опционально, бесплатно) | верификация телефона | @BotFather | token, username бота, webhook secret; публичный HTTPS для webhook. Telegram — иностранный сервис, нужна юридическая оценка трансграничной передачи |
| 7 | **Web Push VAPID** (бесплатно) | push-уведомления | генерируется локально (`npx web-push generate-vapid-keys` или скрипт) | ничего покупать не нужно; нужен контакт `mailto:`/URL; помнить, что доставка идёт через push-сервисы браузеров (иностранные) |
| 8 | **OSM-тайлы и геокодер** | карта и поиск адресов | для локального/staging — публичные OSM/Nominatim с лимитами; для production — self-hosted OSM-стек или российский геопровайдер/тайлы | решение: публичные или платные/self-hosted; контактный User-Agent и атрибуция; для публичных сервисов нет SLA |
| 9 | **Мониторинг/алерты** | доступность, ошибки, бэкапы | self-hosted Uptime Kuma на VPS + проверка `/api/v1/health`; при желании российский мониторинг | контакт для алертов (Telegram/email) и ответственный |
| 10 | **Второе хранилище для бэкапов** | offsite-копии БД/S3 | второй бакет S3 в другом регионе или защищённый SFTP | доступ/бакет; политика хранения и RPO/RTO |
| 11 | **Менеджер секретов** | хранение ключей | на старте — env-файл с правами 600 на VPS / Docker secrets; позже — Yandex Lockbox, Selectel Secrets, Vault | способ выдачи секретов; не в git |

Не требуется покупать: ClamAV (self-hosted контейнер), VAPID-ключи
(генерируются), reverse proxy/TLS (Caddy + Let's Encrypt на VPS),
PostgreSQL-клиент, CI (GitHub Actions уже есть).

## 3. Соответствие переменным окружения

Шаблон: `.env.production.example`; пример стека: `docker-compose.prod.example.yml`
(API, web, ClamAV, Caddy); webhook Telegram:
`node scripts/ops/telegram-webhook.mjs set --url https://<домен>/api/v1/telegram/webhook`.

| Сервис | Переменные |
|---|---|
| PostgreSQL | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` |
| S3 | `DOG_STORAGE_ENDPOINT`, `DOG_STORAGE_REGION`, `DOG_STORAGE_ACCESS_KEY`, `DOG_STORAGE_SECRET_KEY`, `DOG_STORAGE_BUCKET` |
| SMTP | `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_SMTP_AUTH`, `SPRING_MAIL_STARTTLS`, `DOG_MAIL_FROM`, `DOG_MAIL_FROM_NAME` |
| URLs/CORS | `APP_DOMAIN`, `DOG_NOTIFICATIONS_FRONTEND_BASE_URL`, `DOG_AUTH_VERIFICATION_URL_BASE`, `DOG_AUTH_PASSWORD_RESET_URL_BASE`, `DOG_HOUSEHOLD_INVITE_URL_BASE`, `DOG_CORS_ALLOWED_ORIGINS` |
| Telegram | `DOG_TELEGRAM_BOT_USERNAME`, `DOG_TELEGRAM_BOT_TOKEN`, `DOG_TELEGRAM_WEBHOOK_SECRET` |
| Web Push | `DOG_PUSH_VAPID_PUBLIC_KEY`, `DOG_PUSH_VAPID_PRIVATE_KEY`, `DOG_PUSH_VAPID_SUBJECT`, `DOG_PUSH_ALLOWED_HOSTS` |
| Геокодер | `DOG_GEOCODING_ENABLED`, `DOG_GEOCODING_BASE_URL`, `DOG_GEOCODING_USER_AGENT`; фронтенд: `NEXT_PUBLIC_MAP_TILE_URL` |
| Секреты приложения | `DOG_RATE_LIMIT_PEPPER`, `DOG_PHONE_CODE_PEPPER` (независимые длинные случайные значения) |
| Проверки | `SPRING_PROFILES_ACTIVE=prod` (guard), `DOG_PLACES_DEMO_FIXTURES=false`, `DOG_FILES_ANTIVIRUS_MODE=clamav`, `DOG_FILES_ANTIVIRUS_QUARANTINE_ENABLED=true` |

## 4. Что важно с точки зрения 152-ФЗ (до выбора провайдеров)

- Основная БД с ПДн граждан РФ должна находиться в РФ (ст. 18(5) 152-ФЗ);
  локальный Docker вне РФ — только разработка/синтетика.
- Telegram, Web Push, публичные OSM/Nominatim и иностранные SMTP/S3 —
  потенциальная трансграничная передача (ст. 12 152-ФЗ): нужно отдельное
  уведомление РКН и оценка. Для пилота безопаснее российские SMTP/S3/хостинг,
  а Telegram/Push/внешние карты включать только после юридического решения.
- Заключить поручения на обработку ПДн с провайдерами (ст. 6(3), 18.1 152-ФЗ).
- До публичного запуска — уведомление РКН (ст. 22) и отдельное уведомление о
  трансграничной передаче при её наличии (ст. 12). См.
  `docs/legal/COMPLIANCE_REVIEW_REPORT.md`.

## 5. Минимум, чтобы стартовать P0-06, когда появится возможность

1. Домен + DNS.
2. VPS в РФ с SSH.
3. PostgreSQL 16 + PostGIS (managed с PITR или self-hosted с бэкапами).
4. S3-бакет в РФ (ключи).
5. SMTP-аккаунт с доменом и доступом к DNS.
6. Решение по картам: публичные OSM/Nominatim для staging или self-hosted/
   российский провайдер.
7. Контакт для алертов.

После этого можно поднять staging, пройти `ProductionReadinessGuard`,
выполнить `scripts/ops/smoke.mjs`, restore drill, реальные проверки
SMTP/Push/Telegram и только затем приглашать пилотных пользователей.
