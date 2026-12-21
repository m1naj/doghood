# Doghood frontend

Next.js 16 + TypeScript + React 19, mobile-first PWA shell.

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

Only the app shell: design-system tokens, bottom navigation, and honest
`empty / loading / error / disabled` states. There are no fake actions and no
invented places, reviews or activity. Domain screens arrive in later slices.
