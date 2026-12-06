# Custom Domain Support for Vyparsetu / EasySell Storefronts

Allow store owners to use their own custom domain (e.g., `www.mystore.com`) alongside the `*.store.mmproperty.in` subdomain system.

## How It Works

Vercel's Hobby plan allows adding custom domains manually via the dashboard UI.

```text
                        ┌─ <handle>.store.mmproperty.in ─→ resolveStoreContext() → { type: 'subdomain', handle }
User visits URL ────────┤
                        └─ www.mystore.com ─────────→ resolveStoreContext() → { type: 'customDomain', domain }
                                                       → Firestore /stores lookup by customDomain
                                                       → resolves effectiveStoreHandle
```

## Step-by-Step: Adding a Custom Domain

1. **Vercel Dashboard:** Go to Project **Settings -> Domains** -> Add `www.mystore.com`.
2. **DNS Registrar:** Add a `CNAME` (`www` -> `cname.vercel-dns.com`) or `A` record (`76.76.21.21`).
3. **Store Public Projection (`/stores/{storeHandle}`):** Set `customDomain: "www.mystore.com"` via seller settings / claim sync.
4. **Firebase Authorized Domains & CORS:** Add the custom domain to Firebase Authentication Authorized Domains and `CORS_ORIGINS` on Render.
