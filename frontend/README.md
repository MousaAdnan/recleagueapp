# Frontend

React + TypeScript + Vite. See the [project README](../README.md) for setup.

```bash
npm install
npm run dev     # :5173, proxies API paths to the backend on :8080 (vite.config.ts)
npm run lint
npm test        # Vitest
npm run build
```

In production the built `dist/` is served by nginx (`Dockerfile`, `nginx.conf`), which
also proxies the API. Security headers live in `security-headers.conf`.
