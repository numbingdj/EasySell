import { resolveApiBaseUrl } from './config';

describe('resolveApiBaseUrl', () => {
  test('uses same-origin on HTTPS storefronts even when configured to root domain', () => {
    expect(
      resolveApiBaseUrl(
        'https://store.mmproperty.in',
        { protocol: 'https:', hostname: 'damn.store.mmproperty.in' },
        'store.mmproperty.in'
      )
    ).toBe('');

    expect(
      resolveApiBaseUrl(
        'https://store.mmproperty.in/',
        { protocol: 'https:', hostname: 'shop.custombrand.in' },
        'store.mmproperty.in'
      )
    ).toBe('');
  });

  test('preserves local development API URL on localhost HTTP', () => {
    expect(
      resolveApiBaseUrl(
        'http://localhost:3001',
        { protocol: 'http:', hostname: 'damn.localhost' },
        'store.mmproperty.in'
      )
    ).toBe('http://localhost:3001');
  });

  test('preserves distinct external API origin when configured', () => {
    expect(
      resolveApiBaseUrl(
        'https://api.example.com',
        { protocol: 'https:', hostname: 'damn.store.mmproperty.in' },
        'store.mmproperty.in'
      )
    ).toBe('https://api.example.com');
  });
});
