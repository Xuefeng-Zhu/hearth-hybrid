import test from 'node:test';
import assert from 'node:assert/strict';
import {
  DEFAULT_SETTINGS, normalizeSettings, loadSettings, saveSettings,
  buildGeocodeUrl, parseGeocodeResponse, filterToolDeclarations, filterToolsStatus,
} from '../src/settings.js';

function mem() { const m = new Map(); return { getItem: (k) => m.get(k) ?? null, setItem: (k, v) => m.set(k, String(v)), removeItem: (k) => m.delete(k) }; }

test('defaults', () => {
  const s = normalizeSettings(null);
  assert.equal(s.showEmail, true);
  assert.equal(s.keepOnDevice, false);
  assert.equal(s.weatherMode, 'location');
  assert.deepEqual(loadSettings(mem()), normalizeSettings(DEFAULT_SETTINGS));
});

test('save and load round trip', () => {
  const st = mem();
  saveSettings({ showEmail: false, weatherMode: 'city', city: 'Redmond', lat: 47.67, lon: -122.12 }, st);
  const s = loadSettings(st);
  assert.equal(s.showEmail, false);
  assert.equal(s.weatherMode, 'city');
  assert.equal(s.lat, 47.67);
});

test('geocode url and parse', () => {
  assert.match(buildGeocodeUrl(' San Francisco '), /name=San%20Francisco$/);
  const r = parseGeocodeResponse({ results: [{ name: 'Redmond', admin1: 'Washington', country: 'United States', latitude: 47.67, longitude: -122.12 }] });
  assert.equal(r.label, 'Redmond, Washington, United States');
  assert.equal(parseGeocodeResponse({ results: [] }), null);
  assert.equal(parseGeocodeResponse({ results: [{ name: 'X', latitude: 200, longitude: 0 }] }), null);
});

test('email off removes draft_email', () => {
  const decls = [{ name: 'web_search' }, { name: 'draft_email' }];
  assert.deepEqual(filterToolDeclarations(decls, { showEmail: false }).map((d) => d.name), ['web_search']);
  assert.equal(filterToolDeclarations(decls, { showEmail: true }).length, 2);
  assert.equal(filterToolsStatus({ send_email: { available: true } }, { showEmail: false }).send_email.available, false);
});
