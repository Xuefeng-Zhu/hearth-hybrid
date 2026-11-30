/**
 * Pure settings helpers for Hearth Web:
 * - Load/save workspace preferences in localStorage (`hearth.settings.v1`)
 * - Open-Meteo geocoding URL builder & response parser (no API key, no model)
 * - Email tool declaration & toolsStatus filtering when email UI is hidden
 * - Registered Sprite device label lookup
 */

export const SETTINGS_STORAGE_KEY = 'hearth.settings.v1';
export const DEVICE_STORAGE_KEY = 'hearth_hybrid_sprite_device_v1';

export const DEFAULT_FEED_TOPICS = Object.freeze(['family activities Seattle', 'AI news']);

export const DEFAULT_SETTINGS = Object.freeze({
  routingMode: 'smart_hybrid', // 'smart_hybrid' | 'keep_on_device'
  keepOnDevice: false,
  weatherMode: 'location', // 'location' | 'city'
  city: '',
  lat: null,
  lon: null,
  showEmail: true,
  feedTopics: DEFAULT_FEED_TOPICS,
});

/**
 * Parse and bound feed topics (1 to 4 non-empty strings, <= 120 chars each).
 *
 * @param {unknown} rawTopics
 * @returns {string[]}
 */
export function normalizeFeedTopics(rawTopics) {
  let items = [];
  if (Array.isArray(rawTopics)) {
    items = rawTopics;
  } else if (typeof rawTopics === 'string') {
    items = rawTopics.split(/[\n,]+/);
  }
  const cleaned = items
    .map((item) => String(item ?? '').trim().slice(0, 120))
    .filter(Boolean)
    .slice(0, 4);
  return cleaned.length > 0 ? cleaned : [...DEFAULT_FEED_TOPICS];
}

/**
 * Normalize a partial or untrusted settings object with safe defaults.
 *
 * @param {unknown} raw
 * @returns {{
 *   routingMode: 'smart_hybrid' | 'keep_on_device',
 *   keepOnDevice: boolean,
 *   weatherMode: 'location' | 'city',
 *   city: string,
 *   lat: number | null,
 *   lon: number | null,
 *   showEmail: boolean,
 * }}
 */
export function normalizeSettings(raw) {
  const obj = raw && typeof raw === 'object' ? /** @type {Record<string, any>} */ (raw) : {};

  let keepOnDevice = DEFAULT_SETTINGS.keepOnDevice;
  if (typeof obj.keepOnDevice === 'boolean') {
    keepOnDevice = obj.keepOnDevice;
  } else if (obj.routingMode === 'keep_on_device' || obj.routingMode === 'local') {
    keepOnDevice = true;
  } else if (obj.routingMode === 'smart_hybrid' || obj.routingMode === 'hybrid') {
    keepOnDevice = false;
  }

  // If routingMode was explicitly set alongside keepOnDevice, prefer explicit keep_on_device/smart_hybrid mode
  if (
    typeof obj.keepOnDevice !== 'boolean' &&
    (obj.routingMode === 'keep_on_device' || obj.routingMode === 'local')
  ) {
    keepOnDevice = true;
  }

  const routingMode = keepOnDevice ? 'keep_on_device' : 'smart_hybrid';
  const weatherMode = obj.weatherMode === 'city' ? 'city' : 'location';

  const locObj =
    obj.weatherLocation && typeof obj.weatherLocation === 'object' ? obj.weatherLocation : obj;
  const rawCity = obj.city !== undefined ? obj.city : locObj.city;
  const city = typeof rawCity === 'string' ? rawCity.trim() : '';

  const rawLat = obj.lat !== undefined ? obj.lat : locObj.lat;
  const rawLon = obj.lon !== undefined ? obj.lon : locObj.lon;
  const numLat = rawLat === null || rawLat === undefined || rawLat === '' ? NaN : Number(rawLat);
  const numLon = rawLon === null || rawLon === undefined || rawLon === '' ? NaN : Number(rawLon);
  const hasValidCoords =
    Number.isFinite(numLat) &&
    Number.isFinite(numLon) &&
    numLat >= -90 &&
    numLat <= 90 &&
    numLon >= -180 &&
    numLon <= 180;

  const showEmail = typeof obj.showEmail === 'boolean' ? obj.showEmail : DEFAULT_SETTINGS.showEmail;
  const feedTopics = normalizeFeedTopics(obj.feedTopics);

  return {
    routingMode,
    keepOnDevice,
    weatherMode,
    city,
    lat: hasValidCoords ? numLat : null,
    lon: hasValidCoords ? numLon : null,
    showEmail,
    feedTopics,
  };
}

/**
 * Load settings from `localStorage` (`hearth.settings.v1`), falling back to defaults.
 *
 * @param {Pick<Storage, 'getItem'> | null | undefined} [storage]
 * @returns {ReturnType<typeof normalizeSettings>}
 */
export function loadSettings(storage = globalThis.localStorage) {
  try {
    const raw = storage?.getItem?.(SETTINGS_STORAGE_KEY);
    if (!raw) return normalizeSettings(DEFAULT_SETTINGS);
    return normalizeSettings(JSON.parse(raw));
  } catch {
    return normalizeSettings(DEFAULT_SETTINGS);
  }
}

/**
 * Merge a settings patch onto existing settings and persist to `hearth.settings.v1`.
 *
 * @param {Record<string, any>} nextOrPatch
 * @param {Pick<Storage, 'getItem' | 'setItem'> | null | undefined} [storage]
 * @returns {ReturnType<typeof normalizeSettings>}
 */
export function saveSettings(nextOrPatch, storage = globalThis.localStorage) {
  const current = loadSettings(storage);
  const patch =
    nextOrPatch && typeof nextOrPatch === 'object' ? { ...nextOrPatch } : {};

  if ('routingMode' in patch && !('keepOnDevice' in patch)) {
    patch.keepOnDevice =
      patch.routingMode === 'keep_on_device' || patch.routingMode === 'local';
  } else if ('keepOnDevice' in patch && !('routingMode' in patch)) {
    patch.routingMode = patch.keepOnDevice ? 'keep_on_device' : 'smart_hybrid';
  }

  const normalized = normalizeSettings({ ...current, ...patch });
  try {
    storage?.setItem?.(SETTINGS_STORAGE_KEY, JSON.stringify(normalized));
  } catch {
    // ignore storage quota or private-browsing errors
  }
  return normalized;
}

/**
 * Build the Open-Meteo geocoding request URL for a city search query.
 *
 * @param {string} city
 * @returns {string}
 */
export function buildGeocodeUrl(city) {
  return (
    'https://geocoding-api.open-meteo.com/v1/search?count=1&name=' +
    encodeURIComponent(String(city ?? '').trim())
  );
}

/**
 * Parse an Open-Meteo geocoding JSON payload (`{ results: [...] }`) into
 * `{ city, label, name, admin1, country, lat, lon }` or `null` if no match.
 *
 * @param {unknown} payload
 * @returns {{
 *   city: string,
 *   label: string,
 *   name: string,
 *   admin1: string,
 *   country: string,
 *   lat: number,
 *   lon: number,
 * } | null}
 */
export function parseGeocodeResponse(payload) {
  if (!payload || typeof payload !== 'object') return null;
  const results = /** @type {Record<string, any>} */ (payload).results;
  if (!Array.isArray(results) || results.length === 0) return null;

  const first = results[0];
  if (!first || typeof first !== 'object') return null;

  const lat = Number(first.latitude);
  const lon = Number(first.longitude);
  if (
    !Number.isFinite(lat) ||
    !Number.isFinite(lon) ||
    lat < -90 ||
    lat > 90 ||
    lon < -180 ||
    lon > 180
  ) {
    return null;
  }

  const name = typeof first.name === 'string' ? first.name.trim() : '';
  const admin1 = typeof first.admin1 === 'string' ? first.admin1.trim() : '';
  const country = typeof first.country === 'string' ? first.country.trim() : '';

  if (!name) return null;

  const label = [name, admin1, country].filter(Boolean).join(', ');
  return {
    city: label,
    label,
    name,
    admin1,
    country,
    lat,
    lon,
  };
}

/**
 * Geocode a city name via Open-Meteo's keyless search endpoint.
 *
 * @param {string} city
 * @param {typeof fetch} [fetchImpl]
 * @returns {Promise<ReturnType<typeof parseGeocodeResponse>>}
 */
export async function geocodeCity(city, fetchImpl = globalThis.fetch) {
  const trimmed = String(city ?? '').trim();
  if (!trimmed) return null;
  const res = await fetchImpl(buildGeocodeUrl(trimmed));
  if (!res.ok) {
    throw new Error(`Geocoding failed (${res.status})`);
  }
  const data = await res.json();
  return parseGeocodeResponse(data);
}

/**
 * Filter cloud function declarations according to user settings.
 * When `showEmail` is false, `draft_email` is never declared to the cloud model.
 *
 * @template {{ name?: string }} T
 * @param {Array<T>} declarations
 * @param {{ showEmail?: boolean } | null | undefined} [settings]
 * @returns {Array<T>}
 */
export function filterToolDeclarations(declarations, settings = DEFAULT_SETTINGS) {
  if (!Array.isArray(declarations)) return [];
  const showEmail = settings?.showEmail !== false;
  if (showEmail) return [...declarations];
  return declarations.filter((decl) => decl?.name !== 'draft_email');
}

/**
 * Filter cached `/v1/tools` status according to user settings so `send_email`
 * is treated as unavailable locally when email UI & drafts are turned off.
 *
 * @param {Record<string, any> | null | undefined} toolsStatus
 * @param {{ showEmail?: boolean } | null | undefined} [settings]
 * @returns {Record<string, any> | null}
 */
export function filterToolsStatus(toolsStatus, settings = DEFAULT_SETTINGS) {
  if (!toolsStatus || typeof toolsStatus !== 'object') return null;
  const showEmail = settings?.showEmail !== false;
  if (showEmail) return toolsStatus;
  return {
    ...toolsStatus,
    send_email: {
      ...(toolsStatus.send_email && typeof toolsStatus.send_email === 'object'
        ? toolsStatus.send_email
        : {}),
      available: false,
    },
  };
}

/**
 * Read the registered Sprite device label if available from stored credentials.
 *
 * @param {Pick<Storage, 'getItem'> | Record<string, any> | null | undefined} [storageOrCreds]
 * @returns {string | null}
 */
export function getRegisteredDeviceLabel(storageOrCreds = globalThis.localStorage) {
  let creds = null;
  if (storageOrCreds && typeof storageOrCreds === 'object' && 'getItem' in storageOrCreds) {
    try {
      const raw = storageOrCreds.getItem(DEVICE_STORAGE_KEY);
      creds = raw ? JSON.parse(raw) : null;
    } catch {
      creds = null;
    }
  } else if (storageOrCreds && typeof storageOrCreds === 'object') {
    creds = storageOrCreds;
  }

  if (!creds || typeof creds !== 'object') return null;
  if (typeof creds.label === 'string' && creds.label.trim()) {
    return creds.label.trim();
  }
  if (typeof creds.device_id === 'string' && creds.device_id.trim()) {
    if (creds.platform === 'web') {
      return 'Chrome Web';
    }
    return creds.device_id.trim();
  }
  return null;
}
