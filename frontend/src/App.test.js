import { resolveStoreContext } from './utils/storeResolver';
import { areVariantsEqual } from './utils/variantMatch';

describe('storeResolver', () => {
  test('resolves main domain and vercel/localhost hosts safely', () => {
    expect(resolveStoreContext('store.bydj.dev', '')).toEqual({ type: 'main' });
    expect(resolveStoreContext('www.store.bydj.dev', '')).toEqual({ type: 'main' });
    expect(resolveStoreContext('localhost', '')).toEqual({ type: 'main' });
    expect(resolveStoreContext('127.0.0.1', '')).toEqual({ type: 'main' });
    expect(resolveStoreContext('my-preview.vercel.app', '')).toEqual({ type: 'main' });
  });

  test('resolves ?store= dev override on localhost and vercel preview', () => {
    expect(resolveStoreContext('127.0.0.1', '?store=Acme')).toEqual({
      type: 'subdomain',
      handle: 'acme',
    });
    expect(resolveStoreContext('preview.vercel.app', '?store=demo')).toEqual({
      type: 'subdomain',
      handle: 'demo',
    });
  });

  test('resolves production subdomains and real custom domains', () => {
    expect(resolveStoreContext('divyan.store.bydj.dev', '')).toEqual({
      type: 'subdomain',
      handle: 'divyan',
    });
    expect(resolveStoreContext('shop.custombrand.in', '')).toEqual({
      type: 'customDomain',
      domain: 'shop.custombrand.in',
    });
  });
});

describe('variantMatch', () => {
  test('matches objects regardless of property key order', () => {
    expect(areVariantsEqual({ size: 'M', color: 'Blue' }, { color: 'Blue', size: 'M' })).toBe(true);
    expect(areVariantsEqual({ size: 'L', color: 'Blue' }, { color: 'Blue', size: 'M' })).toBe(false);
    expect(areVariantsEqual(null, null)).toBe(true);
  });
});
