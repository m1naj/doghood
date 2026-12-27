# Doghood design system (D1 refresh)

Status: first full design refresh (2026-12-26). Mobile-first for iOS/Android
web/PWA at `--content-width: 560px`, with a calm, minimal look and complete
light/dark theming on every page. Functionality and server-side permissions are
unchanged unless noted.

## 1. Visual direction

- **Calm, tactile, airy:** warm sage background in light mode (`#F4F6F3`),
  deep charcoal-green in dark mode (`#0B100E`), subtle ambient radial glows,
  large rounded cards (up to 26px radius on cards, 32px pills for actions),
  hairline borders and soft depth instead of heavy outlines.
- **Brand:** forest/mint primary (`#1D7A63` light, `#5ED3B0` dark), warm apricot
  accent (`#E99A4F` / `#FFB877`) sparingly for discovery/promo accents; danger
  and warning colors are theme-aware.
- **Typography:** system SF Pro/Inter/Segoe stack; bold display titles (clamp
  1.9–2.35rem, tight tracking), 13.5px muted subtitles, 15.5px body; no web
  fonts requested so Russian text renders natively and offline-first.
- **Touch ergonomics:** 44px minimum tap targets, pill buttons, bottom sheets
  style inputs, safe-area padding for notched phones, floating glass bottom dock
  above `env(safe-area-inset-bottom)`.
- **No overload:** home is a compact dashboard (greeting, nearest reminders,
  discovery tiles), feed posts are full-bleed with hairline separators instead
  of stacked cards, long helper copy is clamped or hidden where not essential,
  secondary destructive/reporting actions are small pills.

## 2. Theme system and session persistence

- **Tokens:** `frontend/src/design-system/tokens.css` defines every color,
  spacing, radius, typography, shadow and navigation token for light; the same
  names are overridden under `:root[data-theme="dark"]`. `ui.css` was migrated
  off hardcoded colors to these tokens, and `redesign.css` adds the new
  component language on top.
- **No flash of wrong theme:** `app/layout.tsx` renders a tiny inline boot
  script in `<head>` that reads `localStorage["doghood-theme"]`
  (`system`/`light`/`dark`, default `system`), resolves `prefers-color-scheme`
  and sets `data-theme`, `data-theme-preference` and `color-scheme` before paint.
- **Runtime store:** `lib/theme-store.tsx` uses `useSyncExternalStore`: theme
  preference persists locally (device UI preference only — not auth/personal
  data), "Системная" follows live `prefers-color-scheme` changes, explicit
  choices apply immediately, cross-tab storage changes stay in sync, and the
  meta `theme-color` follows the resolved theme. OS/browser controls inherit
  `color-scheme` for native inputs/scrollbars.
- **Session:** the bearer token is stored in tab-scoped
  `sessionStorage["doghood-session-token"]` by `AuthProvider` and revalidated
  with `GET /api/v1/me` after reload/hard navigation, so client-side and full
  page transitions no longer drop the logged-in user (logout, deletion, expired
  tokens and closing the tab clear it).
- **Tests:** Playwright `tests/settings-theme.spec.ts` switches dark/light,
  checks `data-theme`, computed `--color-bg` (`#0b100e`), `localStorage`
  persistence across reload and mobile+desktop overflow; existing pages were
  run in both theme-capable projects.

## 3. Settings (`/settings`)

A real settings hub reached from the **gear icon** in the header of the owner's
public profile (`/u/{username}`, self only) and `/profile` (account editor).

1. **Оформление** — three large accessible buttons: «Системная», «Светлая»,
   «Тёмная» (`aria-pressed`), current resolved theme pill, live preview.
2. **Безопасность** — change-password form: current password, new password
   (8–128 chars), repeat; client validation for empty/short/unchanged/mismatch,
   server errors localized (`invalid_password`, `password_unchanged`,
   `validation_error`, `rate_limited`), busy/disabled state, success banner and
   cleared fields.
   - Backend: `PATCH /api/v1/me/password` `{currentPassword, newPassword}`
     (owner-only, session required). Verifies the current password with BCrypt,
     rejects the same password, updates the hash, **keeps the current session
     and revokes all other active sessions**, returns `204`; limits attempts to
     5/hour per user via `change-password-user` (hashed identifier), never logs
     passwords. `ChangePasswordIntegrationTest` covers validation, wrong current
     password, same password, success, old/new login, revoked sibling sessions,
     current-session survival and 429 rate limiting.
3. **Уведомления** — row/link to the existing full `/notifications` screen
   (topics × email/Push, device subscriptions, remove-all), preserving all
   existing functionality; guests are sent to `/login?next=/notifications`.
4. **Аккаунт и профиль** — link to `/profile` (public profile editor, city,
   Telegram phone/trusted status, export, family, delete).
5. **Заблокированные авторы** — link to `/blocks`.
6. **Staff links (moved from `/profile`):** `MODERATOR`/`ADMIN` see
   «Модерация» → `/moderation`; `ADMIN` also sees «Админ-панель» → `/admin`.
   Regular users never see these rows; `/profile` no longer duplicates them.

## 4. Navigation and key screens

- **Bottom dock:** floating translucent glass bar with five tabs (Главная,
  Карта, Собака, Сообщество, Профиль), active tab highlighted with a soft
  primary pill; labels remain visible; desktop centers the dock over the app
  column. «Профиль» opens the owner's public profile (`/u/{username}`) for
  onboarded users and falls back to `/profile` for guests/incomplete profiles;
  `/profile` stays the account/settings editor via «Редактировать профиль».
- **Home:** greeting header, compact hero for guests (sign-in/register),
  nearest-reminders card (`Напоминаний пока нет` empty state or 3 nearest with
  due date), and four discovery tiles (Места рядом, Потеряшки, Публичные
  собаки). All previous paths remain reachable and mobile/desktop tests pass.
- **Feed (`/community`):** seamless Instagram/VK-style list: no card wrapper per
  post, hairline dividers, author chip + date, readable 15px body, edge-to-edge
  photo grid (1 photo 4:5, multiple 1:1 tiles, 20px outer radius), inline
  comments panel. Under each post there are only icons: heart (SUPPORT), paw
  (PAW) with numeric counts and a comment bubble — no visible
  «Поддержать»/«Лапа» labels. Secondary actions live in a three-dot menu at the
  top-right of every post: own posts get «Удалить публикацию»; other authors'
  posts get «Пожаловаться» and «Заблокировать автора», opening the report form
  or block confirmation inline below the post. Published own posts in «Мои
  публикации» show the text immediately (no «Опубликовано» badge or hint),
  expose the same three-dot delete menu and, once published, the same reaction
  and comment icons; pending/rejected posts keep their status, explanation and
  appeal UI. «Мои комментарии» remains below with its existing actions.
- **Public/own profile (`/u/{username}`):** gradient-tinted identity card,
  76px avatar, badges, bio, three-stat row, single column of pill actions,
  2/3-column post grid; own profile shows gear → `/settings`.
- **Photo attachment UI:** posts and comments use a compact paperclip icon
  button (`PhotoAttachButton`) that opens the hidden native file picker; there
  is no visible «Выбрать файл» control and no format/size helper paragraph
  (`Фото к комментарию (необязательно, до 2)`, `JPEG, PNG или WebP…` are
  removed). Selected files still show as compact filename chips/count, and
  validation/upload/retry errors remain visible.
- **Other pages:** every screen receives the new header, card, button, form,
  badge, pill and empty/error/loading language through shared tokens/CSS:
  map/places, lost pets, dogs catalogue, family, notifications, blocks,
  moderation, admin and auth/onboarding. `redesign.css` includes theme-aware
  Leaflet popup/tooltip/control overrides.

## 5. Tests and verification

- Backend `./mvnw -B verify`: **136 tests** (includes
  `ChangePasswordIntegrationTest` and `TelegramBotApiClientTest`), 0
  failures/errors.
- Frontend `npm run build`, `npm run typecheck`, `npm run lint`: clean.
- Full Playwright: **194 tests passed** (mobile + desktop), including
  `settings-theme.spec.ts` (gear → settings, theme persistence, password
  validation/error/success) and all existing functional suites.
- No server-side permission or moderation rules changed in D1; only the new
  password-change endpoint/rate-limit rule and UI/visual system.

## 6. Open design/UX follow-ups

- Brand logo/wordmark, app icon set and splash screens; custom illustration
  system for empty/error states (current states use clean typographic panels).
- Component-level visual regression baselines (screenshot snapshots) and
  accessibility audit with VoiceOver/TalkBack.
- Motion polish (shared-element/photo viewer, haptic-like feedback) respecting
  `prefers-reduced-motion`.
- A blocking CSP must be designed together with the theme boot script, service
  worker and OSM tiles (see `security-release-audit.md`).

## 7. D2 prototype alignment (27.12.2026)

The current interface follows `docs/doghood-prototype.html`: topbar with brand
and theme toggle, desktop sidebar with grouped navigation (220 px sticky rail)
and mobile-only glass bottom dock, 760 px desktop content column (560 px on
mobile), 24 px cards with soft shadow, eyebrow screen headers, gradient home
hero, tile grids, compact divided row lists, rounded 14 px buttons, 13 px
inputs on the page background and chip-style tabs.

Key implementation points:

- `frontend/src/app/layout.tsx` loads `design-system/prototype.css` after the
  existing token/ui/redesign layers and renders `AppTopbar`, `AppSidebar`,
  `BottomNav` and the footer note.
- `AppTopbar` (brand + desktop «Настройки» button + theme toggle) and
  `AppSidebar` (groups «Основное», «Мои сервисы», «Ещё») are client components;
  both hide themselves on `/login`, `/register` and `/onboarding`.
- `Screen` renders an uppercase eyebrow above every page title, mapped from
  the route (optional `eyebrow` prop overrides it).
- `BottomNav` is hidden on desktop and shown as the floating dock on mobile;
  the sidebar carries `aria-label="Основная навигация"` on desktop so the shell
  keeps one visible navigation landmark per viewport.
- Sidebar «Профиль» uses the same own-public-profile link as the mobile tab
  (`/u/{username}` for onboarded users, `/profile` otherwise); the mobile
  profile gear keeps its «Настройки» link while the desktop sidebar owns the
  single desktop «Настройки» link.
- No backend or permission behavior changed. Functional tests remained green:
  full Playwright run — **214/214 passed** (mobile + desktop) after the visual
  layer update.
