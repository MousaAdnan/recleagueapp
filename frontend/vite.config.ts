import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      '/players': 'http://localhost:8080',
      '/matches': 'http://localhost:8080',
      '/match_player_stats': 'http://localhost:8080',
      '/fair-teams': 'http://localhost:8080',
      '/scorecards': 'http://localhost:8080',
      '/auth': 'http://localhost:8080',
      '/league': 'http://localhost:8080',
      '/actuator': 'http://localhost:8080',
      // Exact API path only; /admin itself is a client-side route.
      '^/admin/metrics': 'http://localhost:8080',
    },
  },
})
