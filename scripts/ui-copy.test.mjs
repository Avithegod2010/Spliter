import assert from 'node:assert/strict';
import test from 'node:test';
import { tabLabel, uiCopy } from '../src/lib/ui-copy.ts';

test('Spanish variants use translated labels, unsupported locales keep English', () => {
  for (const locale of ['es', 'es-ES', 'es-419', 'ES_mx']) {
    assert.equal(tabLabel('merge', locale), 'Unir');
    assert.equal(uiCopy(locale).settings, 'Ajustes');
  }
  assert.equal(tabLabel('merge', 'en-US'), 'Rejoin');
  assert.equal(tabLabel('merge', 'ja'), 'Rejoin');
  assert.equal(tabLabel('unregistered', 'es'), 'unregistered');
  assert.equal(tabLabel('constructor', 'es'), 'constructor');
});

test('both UI catalogs have identical keys and interpolation tokens', () => {
  const en = uiCopy('en');
  const es = uiCopy('es');
  const tokens = (value) => [...value.matchAll(/\{\w+\}/g)].map(([token]) => token).sort();
  assert.equal(Object.keys(en).length, 25);
  assert.deepEqual(Object.keys(en).sort(), Object.keys(es).sort());
  for (const key of Object.keys(en)) {
    assert.ok(es[key].trim());
    assert.deepEqual(tokens(en[key]), tokens(es[key]), key);
  }
});
