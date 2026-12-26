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

## Design refresh D1 (mobile-first, 2026-12-26)

- **Theme:** complete light/dark tokens in `src/design-system/tokens.css`;
  `redesign.css` loaded after `ui.css` defines the new component language;
  `ThemeProvider` (`src/lib/theme-store.tsx`) + pre-paint inline script in
  `app/layout.tsx` support «Системная / Светлая / Тёмная» (localStorage
  `doghood-theme`, default system, live `prefers-color-scheme`, no theme flash).
- **Settings `/settings`:** opened by the gear icon `SettingsGearLink` in the
  header of own `/u/{username}` and `/profile`. Contains theme picker,
  change-password form (`PATCH /api/v1/me/password`), notifications link
  (`/notifications`), account/profile link and blocked authors link.
- **Shell:** floating glass bottom dock (5 tabs, active pill, safe-area
  aware); max content width 560px; centered dock on desktop.
- **Pages:** home dashboard (guest hero, reminders, discovery tiles), seamless
  community feed (hairline-separated posts, full-bleed photo grid, icon-only
  heart/paw/comment controls with counts, three-dot `PostMenu` for delete,
  report and block, rounded comments panel), modern own/public profile with
  post grid, and token-driven restyling of all existing screens via shared
  card/button/form/state components. Published own posts start with the text
  (no «Опубликовано» badge/hint). Staff links for `/moderation` and `/admin`
  live in `/settings` (gear), not in `/profile`. No functionality was removed;
  helper copy is clamped/hidden where non-essential. Follow-up pass added
  tab-scoped `sessionStorage` session restore (reload/hard navigation keeps the
  signed-in user after `/api/v1/me` validation), paperclip-only photo
  attachment without format helper copy, and the Telegram webhook helper
  script plus Bot API payload test.
- **Tests:** `tests/settings-theme.spec.ts` covers gear → settings, theme
  switch/persistence/computed color and password validation/error/success.
  Full Playwright suite: **194 passed** (mobile + desktop).
- Design rationale and open visual follow-ups: `../docs/design-system.md`.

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
reminders, the places directory (`/map` interactive Leaflet/OSM map plus
list-based PostGIS search with filters, address-search geocoder card, demo
labels and geolocation opt-in; `/places/{id}` detail with source,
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

Public read (P0-5): `/map`, `/places/{id}`, `/community`, `/lost-pets`, `/dogs`
and `/dogs/{id}` open without login. Guests choose a city through
`PublicCityChooser` (public cities API, reusing `CityPicker`) before loading
community/lost-pet feeds or a map center; `/map` also works with browser
geolocation without choosing a city. Guests see published/active/public content
only and get login CTAs instead of create/report/review/appeal/close controls or
personal «Мои …» sections; `/community/new`, `/lost-pets/new`, `/places/suggest`
and private areas still require sign-in. API `429 rate_limited` responses are
shown as «Слишком много запросов. Попробуйте чуть позже.» with the normal retry
state.

Maps (P1-1): `/map` renders `DogMap` with Leaflet 1.9.4 and OSM raster tiles
from `NEXT_PUBLIC_MAP_TILE_URL` (default `https://tile.openstreetmap.org/{z}/{x}/{y}.png`;
an empty value disables the tile layer for tests/offline while keeping
attribution). The map shows the anchor and result `circleMarker`s with DOM-text
tooltips/popups linking to place cards, always displays OSM/ODbL attribution
and a «Сообщить об ошибке на карте» link, never prefetches/downloads tiles for
offline use, and animations are disabled to avoid pending frames on unmount.
The «Поиск по адресу» card is enabled after choosing a city, calls the public
`/api/v1/geo/search` proxy only on explicit «Найти адрес» submit (no
autocomplete), renders loading/unavailable/empty/result states, and selecting
a result sets the `address` anchor, runs the existing nearby search from its
coordinates and updates markers. Playwright `webServer.env` sets
`NEXT_PUBLIC_MAP_TILE_URL=""` so tests make no OSM tile requests.
Family access (P1-2): `/family` (linked from `/profile` for every owner) shows
members of the caller's household with role badges and owner actions (change
role between `FAMILY_ADMIN`/`MEMBER`, remove with confirm/cancel), the invite
form (email + role) and sent invitations with status and revoke, plus
«Доступ, открытый мне». `/family?invite=<token>` shows a guest login/register
prompt (login keeps a safe relative `next` path back to the invite link) or,
when logged in, the invitation preview with accept/decline and success notice.
Dog list shows role badges for shared dogs; dog/health/reminders pages render
read-only copy for `MEMBER` and hide owner-only visibility/delete/access
controls; `FAMILY_ADMIN` can edit profile/photo and health/reminders;
`MEMBER` can still mark reminders completed. All household/invitation errors
are localized (`household_conflict`, `invitation_email_mismatch`,
`invitation_expired`, `invitation_conflict`, `invitation_not_found`,
`household_member_not_found`).
Notifications (P1-3): `/notifications` (linked from `/profile` as «Настроить
уведомления») loads settings with loading/error/retry states, shows a push
device card (disabled explanation when VAPID keys are absent, browser
unsupported or permission denied; connect via `Notification.requestPermission`
+ service-worker `PushManager.subscribe`; disconnect this device by endpoint;
confirmed delete-all; saved-subscription counter) and a four-topic × Email/Push
checkbox matrix (Напоминания, Потеряшки, Модерация, Жизнь сообщества) with
dirty/saving/saved/reset/error states and localized `push_unavailable`,
`invalid_push_subscription`, `push_subscription_limit` errors. `public/sw.js`
(cache v2) handles `push` JSON payloads (`topic/title/body/url/tag`, safe
relative URLs, generic fallback) and `notificationclick` (focus/navigate an
existing same-origin window or open one). Service-worker registration remains
production-only; enabling push in development registers `/sw.js` on demand.
Lost-pet improvements (P1-4): `/lost-pets` shows report photos (signed URL,
AV/EXIF note) or linked-dog preview, a one-time «Продлить на 30 дней» action on
active non-extended own reports (notice + `Продлено` fact, error handling),
closing after found, and `LostPetPhotoControl` on pending reports without a
linked dog (file input for JPEG/PNG/WebP ≤10 MB, upload/replace/delete with
loading/error/success states, signed preview). `/lost-pets/new` offers an
optional photo for `FOUND`/no-profile reports, uploads it right after creating
the report, and keeps the created report with a clear fallback error if the
photo fails scanning/upload; linked-dog reports hide the separate photo field.
`/moderation` lost-pet cards show the signed report photo when present; `/admin`
quarantine shows either the dog id or lost-pet report id. Localized errors:
`report_already_extended`, `report_photo_locked`, `report_photo_not_allowed`.
Public dog card discovery (P1-5): `/dogs` is the city-scoped opt-in directory
(guests pick a city via `PublicCityChooser`, signed-in users use their profile
city; explicit-submit search by name/breed, sex filter, reset, summary
«Найдено карточек…», loading/error/empty/load-more states and tiles linking to
`/dogs/{id}`); `ReportForm` on `/dogs/{id}` reports `PUBLIC_DOG_CARD` with
validation/error/success states and a «Войти, чтобы пожаловаться» link for
guests. The home screen has a «Публичные карточки» entry, the dog page hints at
directory visibility and links to the catalog, and `/admin` shows
«Публичная карточка собаки» in the shared reports queue. Localized errors
include `invalid_filter` and `rate_limited`; Playwright covers the directory,
429 retry/load-more, reporting and admin safe preview.
User-level blocking (P2-1/P2-2): `/community` post cards, `/lost-pets` feed
cards, review cards on `/places/{id}` and `/dogs/{id}` show «Заблокировать
автора» for authenticated visitors (never for own content or guests) with
inline confirm/cancel, pending and error states; success shows a notice and
reloads the surface (lost-pet feed, reviews with updated total/average and own
review state), while a blocked public dog card shows a «Карточка скрыта» state
with a catalog link. Blocking via any of the four target types hides the author
mutually across all four surfaces. `/blocks` (linked from `/profile` as
«Открыть блокировки») lists own blocked authors with all four neutral source
labels and dates, unblock with per-row error/success, loading/error/retry,
empty and guest login states. Localized errors: `block_target_not_found`,
`block_own_content`, `block_already_exists`, `block_not_found`. Playwright
`tests/blocks.spec.ts` covers the community inline flow and blocks page;
`tests/cross-blocking.spec.ts` covers lost-pet, place-review and dog-card block
flows plus all four `/blocks` labels.
Trusted publishers (P2-3): `/profile` shows «Телефон и доверенный автор» with
trusted badge/source and a verified-phone note (initially a request-code/verify
email test-mode form; since P2-7 the phone flow is the Telegram bot described
below; `MODERATOR`/`ADMIN` show the automatic source «по роли
модератора/администратора»); successful verification refreshes the profile and shows the
auto-granted trusted status. Trusted users
see tailored copy and buttons on `/community/new`, `/lost-pets/new`,
`/places/suggest` and review submission on `/places/{id}`, with instant
publication success states (and trusted active lost-pet reports keep the photo
control). `/admin` user cards show «Доверенный автор»/«Телефон подтверждён»
badges, phone/trust facts and «Выдать доверенного»/«Отозвать доверенного»
buttons (for `MODERATOR`/`ADMIN` the flag is automatic: «автоматически по роли»
and a disabled «Доверенный по роли» control); audit labels cover trust
grant/revoke. The bottom nav «Профиль» tab opens the own public profile
`/u/{username}` for onboarded users; «Редактировать профиль» there leads to
`/profile` (account/settings and public-profile editor). Playwright
`tests/trusted-publishers.spec.ts` covers profile phone verification auto-trust,
admin manual grant/revoke and trusted community instant publication.
Community comments (P2-4): each published post on `/community` has a
«Комментарии» toggle that lazily loads an oldest-first list with
loading/empty/error/retry states, «Показать ещё комментарии» pagination, neutral
author labels, and «Пожаловаться»/«Заблокировать автора» actions on other
authors' comments (guests see a login hint instead of the form). Authenticated
users get a comment form with validation, disabled/pending states, localized
errors and success notices: regular comments say they are sent for moderation,
trusted authors see the instant-publication hint and notice and the new comment
appears immediately. A «Мои комментарии» section (after «Мои публикации») lists
own comments with moderation statuses, pending/published hints, rejection reason
with an appeal form and «Удалить комментарий». `/moderation` adds
«Комментарии сообщества» to the type filter and renders comment cards with post
preview, approve/reject decisions and rejection reasons; `/admin` publications
filter and report/appeal/audit labels cover comments. Playwright
`tests/comments.spec.ts` covers the untrusted comment/delete/error flow, trusted
instant publication with blocking a comment author, and moderator
approve/reject from the queue.
Reactions (P2-5): every published post card and every published comment shows
reaction chips/buttons «Поддержать» and «Лапа» with aggregated counts. Guests
see read-only counts (accessible labels include the count); authenticated users
can set a reaction, switch to the other one, or press the active reaction again
to remove it; buttons are disabled while a request is pending, the active
reaction is highlighted with `aria-pressed`, and server errors (e.g. 429) are
shown inline without losing the previous state. Counts already exclude authors
blocked by the viewer (computed server-side). Playwright `tests/reactions.spec.ts`
covers set/switch/remove on a post and a comment with the error state, and the
guest read-only view.
Place comments (P2-6): the place card `/places/{id}` has a «Комментарии к месту»
section for non-demo places with a lazy-loaded newest-first public list
(loading/empty/error/retry, «Показать ещё комментарии», neutral author label,
report and block-author actions), a form for authenticated users (validation,
disabled/pending states, localized errors, trusted-author instant hint/notice
or moderation-pending notice, server-error retention), guest hint with login
link, and «Мои комментарии к месту» with statuses, pending/published hints,
rejection reason + appeal form (`PLACE_COMMENT`) and delete. Comments do not
affect the place rating. `/moderation` adds «Комментарии к местам» to the type
filter with comment-to-place cards (place name, body, approve/reject);
`/admin` publications filter and report/appeal/audit labels cover place
comments, and `/blocks` labels the new «Автор комментария к месту» source.
Playwright `tests/place-comments.spec.ts` covers the regular moderation/error/
delete flow, trusted instant publication + blocking a commenter, the guest
read-only view, and moderator approve/reject from the queue.
Telegram phone verification (P2-7): «Телефон и доверенный автор» on `/profile`
now uses the free Telegram bot instead of the removed email-code form. The user
presses «Подтвердить через Telegram» (disabled while a link is prepared; inline
`telegram_unavailable` error with retry), gets an «Открыть Telegram-бота» link
(`target="_blank"` deep link), «Отменить» and a pending hint with the link
expiry, then the page polls `/api/v1/me/phone/telegram/status` every 1.5 s. On
`VERIFIED` it refreshes the profile and shows the trusted-author success notice;
`FAILED` (`phone_already_used` mapped to a clear message) and `EXPIRED` show
inline errors. Playwright `tests/trusted-publishers.spec.ts` covers start retry,
deep link presence, polling and auto-granted trust.
Community post photos (P2-8): `/community/new` has an optional multi-file photo
picker (JPEG/PNG/WebP, up to 4 files ≤10 MB each; client-side count/size
validation), uploads photos sequentially after the post is created, shows
progress and keeps the created-post panel with failed filenames plus
«Повторить загрузку фото» after partial failure, and explains AV/EXIF/GPS
handling. Published feed cards, own posts and the moderation queue render
signed photo grids via `PostPhotoGrid`; all images use the API-provided
short-lived URLs (never storage keys/filenames). «Мои публикации» shows each
own photo with an «Удалить фото N» button, inline error recovery and updates
both the own list and a matching feed card after deletion. Playwright
`tests/community.spec.ts` adds photo-picker/validation/retry and feed/mine
delete-with-error-recovery scenarios; `tests/moderation.spec.ts` checks the
moderation photo preview.
Author profiles, follows and personal feed (P2-9): `/u/[username]` is a public
Instagram-like profile (avatar or initial, display name, `@username`, trusted
badge, bio, publications/followers/following counters, published posts grid,
follow/unfollow with pending/error/success states, guest login CTA and
blocked/missing profile error/retry). `/profile` adds «Публичный профиль»:
avatar upload (auto file picker, AV/EXIF hint, error/retry) and removal, plus
`@username`, display name and bio with client validation, inline server errors
(username taken) and success notice linking to the own public profile.
Community feed cards and comments use `AuthorLink` (avatar/name/@handle/link to
profile; neutral fallback for legacy mocks); «Мои публикации» own cards keep
their existing layout. For signed-in users `/community` calls `feed=for-you`
and shows «Подписки» / «Рекомендации города» source badges; guests keep the
public city feed. Playwright `tests/author-profiles.spec.ts` covers the editor +
validation/conflict + avatar error retry/removal + own profile, feed source
badges → public profile → follow error retry/unfollow, and the guest profile
login CTA.
Community comment photos (P2-10): `CommunityComments` adds an optional photo
picker (JPEG/PNG/WebP, up to 2 files ≤10 MB each, client-side count/size
validation with inline errors), uploads selected photos sequentially after the
comment is created, shows progress, keeps already uploaded photos and failed
filenames with «Повторить загрузку фото» after partial failure, and renders
comment photos in a signed `PostPhotoGrid` (both others' and own). «Мои
комментарии» show own comment photos with «Удалить фото N», inline error
recovery and feed refresh; `/moderation` comment cards preview photos with the
AV/EXIF hint. All photos use only API-provided short-lived signed URLs (never
storage keys/filenames). Playwright `tests/comment-photos.spec.ts` covers the
regular pending-comment validation/partial-failure retry/photo-delete error
retry flow, trusted immediate comment photos plus public comment photo
rendering, and the moderator queue preview with empty-photo omission.
Public author links outside community (P2-11): place review cards on
`/places/{id}`, public place comments in `PlaceComments`, public lost-pet cards
on `/lost-pets`, directory tiles on `/dogs` and the public dog card on
`/dogs/{id}` render `AuthorLink` (avatar/name/@handle/trusted badge) linking to
`/u/{username}`; missing/null `author` summaries keep the neutral «Пользователь
Doghood» fallback. No guest write controls changed. Playwright
`tests/author-links.spec.ts` covers guest author links + neutral fallback +
profile navigation for place reviews/comments and author links + fallback for
lost-pet cards and public dog directory/card.
Follower/following lists (P2-12): profile counters on `/u/[username]` link to
`/u/[username]/followers` and `/u/[username]/following`; `AuthorRelationsList`
renders public paginated lists with `AuthorLink` rows, loading/error/retry,
empty state, «Показать ещё», guest login hint, self badge «Это вы», and inline
follow/unfollow controls for authenticated viewers with pending/localized error/
success states. Playwright `tests/author-follow-lists.spec.ts` covers guest
error/retry+pagination+empty next list and signed-in flags/unfollow/follow
error retry/self row.
Moderated place photos (P2-13): non-demo `/places/[id]` renders `PlacePhotos`
with the public published gallery (loading/error/retry/empty, guest login hint),
a signed-in upload picker (client ≤10 MB check, pending state, AV/EXIF hints,
localized error), own photo cards with status badges, rejection reason + appeal
form and «Удалить фото» with inline error recovery. `/moderation` adds «Фото
мест» filter/cards with signed preview and «Опубликовать фото»; `/admin`
publications/appeals/audit/quarantine labels cover place photos. Playwright
`tests/place-photos.spec.ts` covers guest gallery error/retry + login hint,
signed-in upload validation/error retry/delete error retry, rejected photo
appeal, and moderator queue preview/approve/filter.
Pilot launch city (P3-1): `CityPicker` (onboarding and `PublicCityChooser`)
shows the «Пилотный город» badge on Новосибирск from `city.isLaunchCity`,
heading «Города» and a hint that Новосибирск is the pilot city while the other
featured cities remain test cities. Playwright `tests/launch-city.spec.ts`
covers the badge, heading, hint and selection.
Real place import (P3-2): `/admin` adds the ADMIN-only «Импорт мест» tab with
a real-data/permitted-source policy notice, «Название источника» and «Ссылка или
идентификатор источника» inputs (length/no-control-char validation), a
«Места (JSON-массив, 1–100 записей)» textarea, collapsible JSON format +
category-slug reference, row-level client validation, loading/disabled state,
inline error with retry keeping the entered data, and a success summary
(created/skipped counts + created suggestion ids) that refreshes the overview.
Imported rows are moderated through the existing «Публикации» tab or
`/moderation` place-suggestion cards, which display `sourceName`/`sourceReference`
attribution when present; public `/places/{id}` shows «Источник импорта» when
present. Only verified real data from permitted sources should be imported (no
fabricated places). Playwright `tests/place-import.spec.ts` covers the guest/
non-admin gate, client validation, server-error retry, success summary and
queue attribution/approval using explicit synthetic mocks.
Demo places remain explicitly labelled and unverified and cannot be reviewed.
Lost-pet reports show only an approximate zone (coordinates rounded to ~1 km,
never stored exactly). The community is a city feed with optional photos and
pre-moderation (bypassed for trusted publishers), P2-1/P2-2 user-level blocking
across community posts, lost pets, place reviews and public dog cards, P2-3
trusted publishers, P2-4 top-level comments on published posts with
moderation/trusted bypass, reports and blocking, P2-5 reactions on posts and
comments, P2-6 comments on published non-demo place cards, P2-7 free
Telegram-bot phone verification, P2-8 community post photos, P2-9 author
profiles/follows/composed personal feed, P2-10 comment photos, P2-11 public
author links on reviews, place comments, lost pets and public dog cards and
P2-12 follower/following list screens and P2-13 moderated place photos, plus
the P3-1 pilot-city badge for Новосибирск, the P3-2 ADMIN-only real place
import tab and the P3-3 «Готовность» production-readiness tab (summary counts,
PASS/WARN/FAIL badges, per-check details, refresh and error/retry, no secret
values). P3-5 adds baseline browser hardening headers in `next.config.ts`
(nosniff, frame deny, referrer policy keeping OSM origin, permissions policy,
COOP same-origin) covered by `tests/security-headers.spec.ts`; a blocking CSP
is intentionally not enabled yet. Comment replies/editing, reactions on other content,
groups,
change-verified-phone UI, admin block visibility and guest-visible blocking are
not implemented, and phone verification currently requires a Telegram account
with that phone number (the legacy email test mode is disabled by default and
an SMS fallback is not connected yet). Automatic SLA escalation notifications, post-report takedown
of published content, audit export, production AV operations/signature
monitoring, quarantine retention/release policy, human media moderation, PDF
metadata rewriting, ranked/fuzzy public card search, CAPTCHA/WAF anti-scraping
and automatic card takedown after reports (the city-scoped opt-in directory,
`PUBLIC_DOG_CARD` reports and dedicated search/card rate limits are implemented
in P1-5), radius-based lost-pet alerts (current alerts are city-local),
post-publication report photo editing is not implemented
(place photos were added in P2-13; place comments were added in P2-6). Maps use
configurable public OSM tiles and a Nominatim-compatible proxy; the production
provider choice, SLA-dependent self-hosting/commercial option and Новосибирск
coverage review remain open. Family access uses owner-managed invitations and
roles; member leave/ownership transfer/per-dog sharing, role-change
notifications and shared-dog export for members remain follow-ups. Notification
topics use the backend `notification_preferences`/`push_subscriptions` APIs;
production VAPID subject/contact/key rotation and SMTP provider remain
operational open items, and real browser push-service delivery is covered by
backend gateway unit tests rather than the mocked Playwright specs. Playwright specs use their own
explicit API mocks and do not ship demo accounts or data. Open product questions
live in `../docs/open-questions.md`.
