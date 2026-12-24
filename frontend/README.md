# Doghood frontend

Next.js 16 + React 19 + TypeScript PWA shell and app flows.

## Commands

```bash
npm install
npm run dev        # http://localhost:3000
npm run lint
npm run typecheck
npm run build
npm test           # Playwright E2E (mobile + desktop)
```

Playwright browsers are required once: `npx playwright install chromium`.

## Current scope

Searchable auth/onboarding: registration creates an unverified account and
redirects to `/verify-email` (pending card with resend, loading/disabled/error/
generic-success states). The emailed link opens `/verify-email?token=...`, which
verifies once, stores the session and continues to `/onboarding` (or `/profile`
for an owner who finished onboarding); invalid/expired links show an error with
a new-link action, and `/verify-email` without parameters offers an email form
to request a new letter. `/login` explains `email_not_verified`/`account_blocked`
without revealing anything on wrong credentials. Upload hints on dog profile
and health pages state that files are antivirus-scanned and image metadata
(EXIF/GPS) is removed; `file_infected`, `file_scan_unavailable` and `invalid_file`
errors are shown with retry. Onboarding has a
searchable city picker (four featured test
cities + all cities of Russia), profile city change, dog profiles with optional
photo and opt-in public card, private health journal with attachments,
reminders, the places directory (`/map` list-based PostGIS search with filters,
demo labels and geolocation opt-in; `/places/{id}` detail with source,
verification status, unknown-field labels, a disabled-unless-configured external
route action, published reviews and review submission; `/places/suggest` place
suggestion form with own suggestion statuses), the lost-pet board at `/lost-pets`
with `/lost-pets/new` (local active feed, own report statuses, close action,
LOST/FOUND form with linked own dog, opt-in geolocation rounded before sending,
manual approximate coordinates and validation; `/community` and home link to
it), the city-local community feed at `/community` with `/community/new` post
form (load-more, own post statuses, delete, validation/error/success states),
and the moderator queue at `/moderation` (type filter including
`LOST_PET_REPORT` and `COMMUNITY_POST`, cards for places/reviews/lost-pet
reports/community posts, 24 h SLA due/overdue text, approve, inline reject form
with required reason + optional comment, error/empty states). Rejected own
items on `/community`, `/lost-pets`, `/places/suggest` and the own review on
`/places/{id}` show the rejection reason/comment and a single appeal form or
appeal status; published reviews, lost-pet feed cards and community feed posts
offer a "Пожаловаться" form for other users' content. The ADMIN-only panel at
`/admin` (linked from `/profile` for admins) shows overview counters and tabs
Жалобы (resolve/dismiss with note), Апелляции (uphold/overturn), Публикации
(type/state filters, SLA, approve, reject with reason), Пользователи (search,
status/role filters, USER↔MODERATOR, block with reason, unblock), Карантин
(metadata-only infected uploads with confirm/cancel purge, no download links)
and Журнал (audit journal), with loading/empty/error/success/disabled states and
mobile/desktop layouts.

Profile shows a moderation entry point only for users with the `MODERATOR`/`ADMIN`
role and an admin-panel entry only for `ADMIN`; both roles are enforced again on
the server for every request (and `/admin` itself re-checks the role). Every
owner also has a profile data-export card («Скачать мои данные»: authenticated
JSON download with retry/error/success states and a notice about 1-hour file
links) and an account-deletion danger zone (current password + `УДАЛИТЬ`,
client validation, server errors for `invalid_password`/`confirmation_mismatch`,
cancel, disabled/loading states, cleared in-memory session and an «Аккаунт
удалён» screen with a fresh-registration link).

Public read (P0-5): `/map`, `/places/{id}`, `/community`, `/lost-pets` and
`/dogs/{id}` open without login. Guests choose a city through
`PublicCityChooser` (public cities API, reusing `CityPicker`) before loading
community/lost-pet feeds or a map center; `/map` also works with browser
geolocation without choosing a city. Guests see published/active/public content
only and get login CTAs instead of create/report/review/appeal/close controls or
personal «Мои …» sections; `/community/new`, `/lost-pets/new`, `/places/suggest`
and private areas still require sign-in. API `429 rate_limited` responses are
shown as «Слишком много запросов. Попробуйте чуть позже.» with the normal retry
state.
Demo places remain explicitly labelled and unverified and cannot be reviewed.
Lost-pet reports show only an approximate zone (coordinates rounded to ~1 km,
never stored exactly). The community MVP is a text-only city feed with
pre-moderation; comments, reactions, groups, media and author display names are
not implemented. Email/push notifications beyond the P0-1 verification email
(including the push offer page), automatic SLA escalation, post-report takedown
of published content, audit export, production AV operations/signature
monitoring, quarantine retention/release policy, human media moderation, PDF
metadata rewriting, reports photos for found or
no-profile dogs, and place photos/comments are not implemented. There are no
embedded map tiles or chosen map provider yet. Playwright specs use their own
explicit API mocks and do not ship demo accounts or data. Open product questions
live in `../docs/open-questions.md`.
