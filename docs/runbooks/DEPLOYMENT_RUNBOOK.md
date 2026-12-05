# Monorepo Deployment Runbook

## 1. Firebase Rules & Indexes
```bash
firebase deploy --config firebase/firebase.json --only firestore:rules,firestore:indexes --project <new-project-id>
```

## 2. Backend (Render)
- **Repository:** `<your-new-repo>`
- **Branch:** `main`
- **Root Directory:** `backend`
- **Build Command:** `npm ci`
- **Start Command:** `npm start`
- **Health Check Path:** `/health`
- **Required Env Vars:** See `backend/.env.example` (`NODE_ENV=production`, `FIREBASE_SERVICE_ACCOUNT`, `CORS_ORIGINS`, `ROOT_STOREFRONT_DOMAIN`, `CLOUDINARY_*`, `ALLOWED_PROOF_HOST_PREFIX`).

## 3. Frontend (Vercel)
- **Repository:** `<your-new-repo>`
- **Root Directory:** `frontend`
- **Build Command:** `CI=true npm run build`
- **Output Directory:** `build`
- **Required Env Vars:** See `frontend/.env.example` (`REACT_APP_API_BASE_URL`, `REACT_APP_ROOT_DOMAIN`, `REACT_APP_FIREBASE_*`).
- **Production Setting:** `GENERATE_SOURCEMAP=false`.

## 4. Android Release Build
1. Ensure `android/app/google-services.json` and `android/secrets.properties` contain production values.
2. Build release bundle/APK:
   ```bash
   cd android
   ./gradlew :app:testProdReleaseUnitTest :app:bundleProdRelease
   ```
