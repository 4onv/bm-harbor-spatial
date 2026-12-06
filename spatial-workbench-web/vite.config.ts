/// <reference types="vitest/config" />
import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.dirname(fileURLToPath(import.meta.url));
const shared = path.resolve(root, "../shared");
const env = process.env;

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    host: env.WORKBENCH_HOST || undefined,
    port: env.WORKBENCH_PORT ? Number(env.WORKBENCH_PORT) : undefined,
    strictPort: Boolean(env.WORKBENCH_PORT),
    allowedHosts: env.WORKBENCH_ALLOWED_HOSTS === "all" ? true : undefined,
    hmr: env.WORKBENCH_HMR_CLIENT_PORT ? { clientPort: Number(env.WORKBENCH_HMR_CLIENT_PORT) } : undefined,
    fs: { allow: [root, shared] },
  },
  build: { chunkSizeWarningLimit: 2000 },
  test: { include: ["src/**/*.test.ts"], environment: "node" },
});
