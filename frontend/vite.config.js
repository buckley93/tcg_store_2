import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// In dev, /api is proxied to the Spring Boot backend so you don't fight CORS.
export default defineConfig({
  plugins: [react()],
  test: { environment: 'jsdom', globals: true },
  server: { port: 5173, proxy: { '/api': 'http://localhost:8080' } },
});
