import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// The production build is written straight into the API Gateway's static resources,
// so the gateway serves the UI and the API from the same origin (no CORS needed).
// `npm run dev` proxies every API path to the gateway on :8080.
const api = ["/auth", "/users", "/elections", "/votes", "/results", "/system", "/actuator"];

export default defineConfig({
  plugins: [react()],
  build: {
    outDir: "../api-gateway/src/main/resources/static",
    emptyOutDir: true,
    chunkSizeWarningLimit: 900,
  },
  server: {
    port: 5173,
    proxy: Object.fromEntries(api.map((p) => [p, { target: "http://localhost:8080", changeOrigin: true }])),
  },
});
