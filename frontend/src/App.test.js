import { resolveStoreContext } from './utils/storeResolver';
import { areVariantsEqual } from './utils/variantMatch';
import {
  canViewStorePricing,
  getPrivateAccessLabel,
  isStorePublic,
} from './utils/storeAccess';

describe('storeResolver', () => {
  test('resolves main domain and vercel/localhost hosts safely', () => {
    expect(resolveStoreContext('store.mmproperty.in', '')).toEqual({ type: 'main' });
    expect(resolveStoreContext('www.store.mmproperty.in', '')).toEqual({ type: 'main' });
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
    expect(resolveStoreContext('divyan.store.mmproperty.in', '')).toEqual({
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

describe('storeAccess', () => {
  test('fails closed until storeConfig is loaded and enforces private vs public mode', () => {
    expect(isStorePublic({ storeMode: 'public' })).toBe(true);
    expect(isStorePublic({ storeMode: 'PUBLIC' })).toBe(true);
    expect(isStorePublic({ storeMode: 'private' })).toBe(false);
    expect(isStorePublic(null)).toBe(false);

    // Unloaded or missing storeConfig hides pricing
    expect(canViewStorePricing({
      storeConfig: { storeMode: 'public' },
      storeConfigLoaded: false,
      currentUser: null,
      userData: null,
    })).toBe(false);
    expect(canViewStorePricing({
      storeConfig: null,
      storeConfigLoaded: true,
      currentUser: { uid: 'u1' },
      userData: { status: 'approved' },
    })).toBe(false);

    // Public store allows pricing even for guests
    expect(canViewStorePricing({
      storeConfig: { storeMode: 'public' },
      storeConfigLoaded: true,
      currentUser: null,
      userData: null,
    })).toBe(true);

    // Private store blocks guests, pending, rejected, and unsubmitted profiles
    const privateStore = { storeMode: 'private' };
    expect(canViewStorePricing({ storeConfig: privateStore, storeConfigLoaded: true, currentUser: null, userData: null })).toBe(false);
    expect(canViewStorePricing({ storeConfig: privateStore, storeConfigLoaded: true, currentUser: { uid: 'u1' }, userData: { status: 'pending' } })).toBe(false);
    expect(canViewStorePricing({ storeConfig: privateStore, storeConfigLoaded: true, currentUser: { uid: 'u1' }, userData: { status: 'rejected' } })).toBe(false);
    expect(canViewStorePricing({ storeConfig: privateStore, storeConfigLoaded: true, currentUser: { uid: 'u1' }, userData: { status: undefined } })).toBe(false);

    // Private store allows approved buyers
    expect(canViewStorePricing({ storeConfig: privateStore, storeConfigLoaded: true, currentUser: { uid: 'u1' }, userData: { status: 'approved' } })).toBe(true);
  });

  test('returns accurate private access labels', () => {
    expect(getPrivateAccessLabel({ currentUser: null, userData: null })).toBe('Sign in to view price');
    expect(getPrivateAccessLabel({ currentUser: { uid: 'u1' }, userData: { status: 'pending' } })).toBe('Approval pending');
    expect(getPrivateAccessLabel({ currentUser: { uid: 'u1' }, userData: { status: 'rejected' } })).toBe('Access denied');
    expect(getPrivateAccessLabel({ currentUser: { uid: 'u1' }, userData: { status: undefined } })).toBe('Request access for price');
  });
});
