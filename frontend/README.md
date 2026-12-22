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

Mobile-first auth/onboarding with searchable city picker (four featured test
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
it), and the moderator queue at `/moderation` (type filter including
`LOST_PET_REPORT`, lost-pet cards, approve/reject, error/empty states).

Profile shows a moderation entry point only for users with the `MODERATOR`/`ADMIN`
role; the role is enforced again on the server for every moderation request.
Demo places remain explicitly labelled and unverified and cannot be reviewed.
Lost-pet reports show only an approximate zone (coordinates rounded to ~1 km,
never stored exactly); email/push notifications, reports photos for found or
no-profile dogs, and place photos/comments are not implemented. There are no
embedded map tiles or chosen map provider yet. Playwright specs use their own
explicit API mocks and do not ship demo accounts or data. Open product questions
live in `../docs/open-questions.md`.
