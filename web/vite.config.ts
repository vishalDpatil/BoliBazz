/// <reference types="vitest/config" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// `npm run build` writes straight into the Spring Boot app, so one JAR serves screens and API.
// `npm run dev` (port 5173) proxies the API to the running app on 8080 for fast screen work.
export default defineConfig(({ mode }) => ({
  plugins: [react()],
  build: { outDir: '../app/target/classes/static', emptyOutDir: true },
  server: { proxy: { '/api': 'http://localhost:8080' } },
  publicDir: mode === 'test' ? false : 'public',
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    globals: true,
    testTimeout: 15000,
    coverage: {
      provider: 'v8',
      reporter: ['text', 'html', 'lcov'],
      reportsDirectory: './coverage',
      include: ['src/**/*.{ts,tsx}', 'public/sw.js'],
      exclude: [
        'src/generated/**',
        'src/vite-env.d.ts',
        'src/**/*.test.{ts,tsx}',
        'src/test/**',
      ],
      thresholds: {
        statements: 95,
        lines: 95,
        branches: 95,
        functions: 95,
      },
    },
  },
}));
