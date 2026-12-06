import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import path from 'node:path';

// In dev, /api requests go to the Spring Boot backend on :8080, or to
// API_PROXY_TARGET when set (e.g. a staging deployment, to work on the UI
// against real data without running the backend locally).
// In prod, the SPA is served from Spring Boot itself, so same-origin works as-is.
const apiProxyTarget = process.env.API_PROXY_TARGET || 'http://localhost:8080';

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, 'src'),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: apiProxyTarget,
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
  },
});
