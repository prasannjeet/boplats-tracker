import { defineConfig } from '@playwright/test';

// Layout regression check: `pnpm test:layout` against a running app.
//   BASE_URL          app to test (default: the Vite dev server)
//   PW_CHROMIUM_PATH  use an already installed Chromium instead of the build
//                     this Playwright version would download
const viewports = [
  [360, 640],
  [390, 844],
  [412, 915],
  [430, 932],
  [768, 1024],
  [1280, 800],
  [1440, 900],
  [1920, 1080],
] as const;

export default defineConfig({
  testDir: './tests',
  fullyParallel: true,
  reporter: [['list']],
  timeout: 60_000,
  use: {
    baseURL: process.env.BASE_URL || 'http://localhost:5173',
    browserName: 'chromium',
    launchOptions: { executablePath: process.env.PW_CHROMIUM_PATH || undefined },
  },
  projects: viewports.map(([width, height]) => ({
    name: `${width}x${height}`,
    use: { viewport: { width, height } },
  })),
});
