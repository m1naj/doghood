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

Mobile-first auth/onboarding, dog profiles with optional photo and opt-in public
card, private health journal with attachments, reminders, and the places
directory (`/map` list-based PostGIS search with filters, demo labels and
geolocation opt-in; `/places/{id}` detail with source, verification status,
unknown-field labels and a disabled-unless-configured external route action).

There are no embedded map tiles or chosen map provider yet. Demo cards are
explicitly labelled and unverified; Playwright specs use their own explicit API
mocks and do not ship demo accounts or data. Open product questions live in
`../docs/open-questions.md`.
