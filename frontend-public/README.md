# ForkMyFolio Public Site (Nuxt 4 SSR)

Server-rendered public portfolio site for ForkMyFolio. Anonymous visitors
see each published portfolio at `/:slug` (home, projects + project detail,
skills, experience, qualifications, testimonials, contact form), with
per-portfolio SEO metadata, `robots.txt` and a generated `sitemap.xml`.
The logged-in owner navbar mirrors the admin SPA menu (Dashboard, Export
Settings, Presentation, Job Applications, Additional Projects, Analytics)
via plain anchors to SPA routes — client-side `NuxtLink`s to those routes
would be swallowed by the `[slug]` catch-all.

See the [root README](../README.md) for deployment, and
[`docs/FEATURES.md`](../docs/FEATURES.md) for the full feature list.

## Configuration

Runtime config (`nuxt.config.ts`), all env-driven:

| Variable | Purpose | Default |
|---|---|---|
| `NUXT_API_BASE_URL` | Server-side (SSR) backend API base the server fetches from | `http://app:8080/api/v1` |
| `NUXT_PUBLIC_API_BASE_URL` | Browser-side API base | `/api/v1` |
| `NUXT_PUBLIC_INDEXABLE` | `true` allows search-engine crawling of public sites | `false` |

## Development

Requires Node 22 (matches the Dockerfile base image).

```bash
npm ci
npm run dev        # http://localhost:3000
```

Point `NUXT_API_BASE_URL` at a running backend (e.g.
`http://localhost:8080/api/v1`) for local development outside Docker.

## Production

```bash
npm run build      # .output/ server bundle
npm run preview    # local preview of the production build
npx vitest run     # unit tests
```

In the Docker stack this app runs behind the bundled nginx proxy, which
routes public paths here and `/api/**` + `/oauth2/**` to the backend.
