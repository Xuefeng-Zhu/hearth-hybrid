/**
 * Sprite backend HTTP client per shared/api.openapi.yaml.
 * Base URL comes from VITE_SPRITE_URL (defaults to http://localhost:8080).
 *
 * Private memory notes are strictly rejected from ever leaving the device.
 */

import { getAppCheckToken } from './firebase.js';

const DEVICE_STORAGE_KEY = 'hearth_hybrid_sprite_device_v1';

function buildApiError(method, path, status, errText) {
  let detail = errText;
  try {
    const parsed = JSON.parse(errText);
    if (parsed?.error) detail = parsed.error;
  } catch {
    // keep raw text
  }
  const err = new Error(
    detail
      ? `Sprite ${method} ${path} failed (${status}): ${detail}`
      : `Sprite ${method} ${path} failed (${status})`
  );
  err.status = status;
  err.detail = detail;
  return err;
}

export class SpriteClient {
  constructor(baseUrl, options = {}) {
    this.baseUrl = (
      baseUrl ||
      import.meta.env?.VITE_SPRITE_URL ||
      'http://localhost:8080'
    ).replace(/\/+$/, '');
    this._hearthKey = options.hearthKey;
    this._credentials = this._loadCredentials();
    this._registerPromise = null;
    this._toolsStatus = null;
  }

  get toolsStatus() {
    return this._toolsStatus;
  }

  _loadCredentials() {
    try {
      const raw = globalThis.localStorage?.getItem(DEVICE_STORAGE_KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (parsed?.device_id && parsed?.token) return parsed;
    } catch {
      // ignore storage errors
    }
    return null;
  }

  _saveCredentials(creds) {
    this._credentials = creds;
    try {
      globalThis.localStorage?.setItem(DEVICE_STORAGE_KEY, JSON.stringify(creds));
    } catch {
      // ignore storage errors
    }
  }

  _clearCredentials() {
    this._credentials = null;
    try {
      globalThis.localStorage?.removeItem(DEVICE_STORAGE_KEY);
    } catch {
      // ignore storage errors
    }
  }

  get deviceId() {
    return this._credentials?.device_id ?? null;
  }

  async _headers({ authenticated = true, extraHeaders } = {}) {
    const headers = {
      'Content-Type': 'application/json',
    };
    if (authenticated && this._credentials?.token) {
      headers.Authorization = `Bearer ${this._credentials.token}`;
    }
    const appCheckToken = await getAppCheckToken();
    if (appCheckToken) {
      headers['X-Firebase-AppCheck'] = appCheckToken;
    }
    if (extraHeaders && typeof extraHeaders === 'object') {
      Object.assign(headers, extraHeaders);
    }
    return headers;
  }

  async _request(path, { method = 'GET', body, authenticated = true, extraHeaders } = {}) {
    if (authenticated && !this._credentials?.token) {
      await this.registerDevice();
    }
    const usedToken = authenticated ? this._credentials?.token ?? null : null;
    const headers = await this._headers({ authenticated, extraHeaders });
    const res = await fetch(`${this.baseUrl}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });

    if (res.status === 401 && authenticated) {
      // Device token may have been reset on Sprite; clear stored token and re-register once.
      if (!this._credentials?.token || this._credentials.token === usedToken) {
        this._clearCredentials();
        await this.registerDevice();
      } else if (this._registerPromise) {
        await this._registerPromise;
      }
      const retryHeaders = await this._headers({ authenticated: true, extraHeaders });
      const retry = await fetch(`${this.baseUrl}${path}`, {
        method,
        headers: retryHeaders,
        body: body !== undefined ? JSON.stringify(body) : undefined,
      });
      if (!retry.ok) {
        const errText = await retry.text().catch(() => '');
        throw buildApiError(method, path, retry.status, errText);
      }
      return retry.json();
    }

    if (!res.ok) {
      const errText = await res.text().catch(() => '');
      throw buildApiError(method, path, res.status, errText);
    }
    return res.json();
  }

  /** GET /healthz */
  async healthz() {
    return this._request('/healthz', { authenticated: false });
  }

  /** POST /v1/devices */
  async registerDevice({ label = 'Chrome Web', push_token = null } = {}) {
    if (this._registerPromise) return this._registerPromise;
    this._registerPromise = (async () => {
      try {
        const rawKey = this._hearthKey ?? import.meta.env?.VITE_HEARTH_KEY;
        const hearthKey = typeof rawKey === 'string' ? rawKey.trim() : rawKey ? String(rawKey).trim() : '';
        const extraHeaders = hearthKey ? { 'X-Hearth-Key': hearthKey } : undefined;
        const data = await this._request('/v1/devices', {
          method: 'POST',
          authenticated: false,
          extraHeaders,
          body: {
            platform: 'web',
            label,
            push_token,
          },
        });
        this._saveCredentials({
          device_id: data.device_id,
          token: data.token,
          platform: data.platform,
          created_at: data.created_at,
        });
        return data;
      } finally {
        this._registerPromise = null;
      }
    })();
    return this._registerPromise;
  }

  /** GET /v1/memory */
  async listMemory() {
    const data = await this._request('/v1/memory');
    return data.notes ?? [];
  }

  /** PUT /v1/memory (strictly non-private notes only) */
  async putMemory({ key, value, tags = [], private: isPrivate = false }) {
    if (isPrivate) {
      throw new Error('Private memory notes must never be sent to the Sprite backend.');
    }
    return this._request('/v1/memory', {
      method: 'PUT',
      body: {
        key,
        value,
        tags,
        private: false,
      },
    });
  }

  /** GET /v1/reminders */
  async listReminders(status) {
    const qs = status ? `?status=${encodeURIComponent(status)}` : '';
    const data = await this._request(`/v1/reminders${qs}`);
    return data.reminders ?? [];
  }

  /** POST /v1/reminders */
  async createReminder({ title, body = '', due_at, repeat = 'none', device_id }) {
    const payload = { title, body, due_at, repeat: repeat || 'none' };
    if (device_id) payload.device_id = device_id;
    return this._request('/v1/reminders', {
      method: 'POST',
      body: payload,
    });
  }

  /** GET /v1/timeline */
  async listTimeline(limit = 50) {
    const data = await this._request(`/v1/timeline?limit=${encodeURIComponent(limit)}`);
    return data.events ?? [];
  }

  /** POST /v1/timeline/{id}/undo */
  async undoCheckpoint(id) {
    return this._request(`/v1/timeline/${encodeURIComponent(id)}/undo`, {
      method: 'POST',
    });
  }

  /** POST /v1/route-log */
  async postRouteLog({
    platform = 'web',
    intended_route,
    actual_side,
    tokens_local = 0,
    tokens_cloud = 0,
    latency_ms = 0,
  }) {
    return this._request('/v1/route-log', {
      method: 'POST',
      body: {
        platform,
        intended_route,
        actual_side,
        tokens_local,
        tokens_cloud,
        latency_ms,
      },
    });
  }

  /** GET /v1/route-log */
  async getRouteLog() {
    return this._request('/v1/route-log');
  }

  /** GET /v1/weather?lat=&lon= */
  async getWeather({ lat, lon }) {
    const qs = `?lat=${encodeURIComponent(lat)}&lon=${encodeURIComponent(lon)}`;
    return this._request(`/v1/weather${qs}`);
  }

  async weather(latOrOpts, lon) {
    if (latOrOpts && typeof latOrOpts === 'object') {
      return this.getWeather(latOrOpts);
    }
    return this.getWeather({ lat: latOrOpts, lon });
  }

  /** GET /v1/inbox */
  async getInbox() {
    return this._request('/v1/inbox');
  }

  async inbox() {
    return this.getInbox();
  }

  /** GET /v1/inbox/{id} */
  async getInboxMessage(id) {
    return this._request(`/v1/inbox/${encodeURIComponent(id)}`);
  }

  async inboxMessage(id) {
    return this.getInboxMessage(id);
  }

  /** GET /v1/skills */
  async getSkills() {
    const data = await this._request('/v1/skills');
    return data.skills ?? [];
  }

  async skills() {
    return this.getSkills();
  }

  /** GET /v1/artifacts */
  async listArtifacts() {
    const data = await this._request('/v1/artifacts');
    return data.artifacts ?? [];
  }

  async artifacts() {
    return this.listArtifacts();
  }

  /** POST /v1/artifacts */
  async createArtifact({ title, kind = 'note', content }) {
    return this._request('/v1/artifacts', {
      method: 'POST',
      body: { title, kind, content },
    });
  }

  /**
   * GET /v1/tools
   * Caches connector tool availability at startup; pass { refresh: true } on reconnect.
   */
  async getToolsStatus({ refresh = false } = {}) {
    if (!refresh && this._toolsStatus) {
      return this._toolsStatus;
    }
    const status = await this._request('/v1/tools');
    this._toolsStatus = status;
    return status;
  }

  /** POST /v1/tools/web_search */
  async webSearch({ query, max_results } = {}) {
    const payload = { query };
    if (max_results !== undefined && max_results !== null) {
      payload.max_results = max_results;
    }
    return this._request('/v1/tools/web_search', {
      method: 'POST',
      body: payload,
    });
  }

  /** POST /v1/tools/send_email (strictly requires explicit user confirmation) */
  async sendEmail({ to, subject, text, confirmed = false } = {}) {
    if (confirmed !== true) {
      throw new Error('User confirmation is required before sending an email.');
    }
    return this._request('/v1/tools/send_email', {
      method: 'POST',
      body: {
        to,
        subject,
        text,
        confirmed: true,
      },
    });
  }
}

export const spriteApi = new SpriteClient();
