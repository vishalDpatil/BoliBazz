import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// `npm run build` writes straight into the Spring Boot app, so one JAR serves screens and API.
// `npm run dev` (port 5173) proxies the API to the running app on 8080 for fast screen work.
export default defineConfig({
  plugins: [react()],
  build: { outDir: '../app/target/classes/static', emptyOutDir: true },
  server: { proxy: { '/api': 'http://localhost:8080' } },
});
