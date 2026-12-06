export interface AppConfig {
  // Leaflet tile URL template, API key included.
  mapTileUrl: string;
}

// Keyless Carto basemap: renders watermarked tiles, but keeps the map usable
// when the backend has no /api/config (local dev against an older backend).
const FALLBACK_CONFIG: AppConfig = {
  mapTileUrl: 'https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png',
};

let pending: Promise<AppConfig> | null = null;

async function fetchAppConfig(): Promise<AppConfig> {
  const res = await fetch('/api/config');
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const body: Partial<AppConfig> = await res.json();
  if (typeof body.mapTileUrl !== 'string' || body.mapTileUrl === '') throw new Error('mapTileUrl missing');
  return { mapTileUrl: body.mapTileUrl };
}

// Fetched once per page load and shared. A failure resolves to the fallback
// and is not cached, so the next caller retries.
export function getAppConfig(): Promise<AppConfig> {
  pending ??= fetchAppConfig().catch(() => {
    pending = null;
    return FALLBACK_CONFIG;
  });
  return pending;
}
