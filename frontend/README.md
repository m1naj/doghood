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

Mobile-first auth/onboarding: registration creates an unverified account and
redirects to `/verify-email` (pending card with resend, loading/disabled/error/
generic-success states). The emailed link opens `/verify-email?token=...`, which
verifies once, stores the session and continues to `/onboarding` (or `/profile`
for an owner who finished onboarding); invalid/expired links show an error with
a new-link action, and `/verify-email` without parameters offers an email form
to request a new letter. `/login` explains `email_not_verified` and links to
resend without revealing anything on wrong credentials. Onboarding has a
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
reports/community posts, approve/reject, error/empty states).

Profile shows a moderation entry point only for users with the `MODERATOR`/`ADMIN`
role; the role is enforced again on the server for every moderation request.
Demo places remain explicitly labelled and unverified and cannot be reviewed.
Lost-pet reports show only an approximate zone (coordinates rounded to ~1 km,
never stored exactly). The community MVP is a text-only city feed with
pre-moderation; comments, reactions, groups, media and author display names are
not implemented. Email/push notifications beyond the P0-1 verification email
(including the push offer page), reports photos for found or
no-profile dogs, and place photos/comments are not implemented. There are no
embedded map tiles or chosen map provider yet. Playwright specs use their own
explicit API mocks and do not ship demo accounts or data. Open product questions
live in `../docs/open-questions.md`.
