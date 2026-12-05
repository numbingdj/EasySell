# Vyparsetu / EasySell Monorepo

Single unified repository containing the Seller Android App, Buyer Web Storefront, Node/Express Payment & Ordering Backend, and Firebase Rules/Indexes.

## Repository Layout

- `android/` — Android Seller App (Java 11, Material 3, ViewBinding, `dev` / `prod` flavors)
- `frontend/` — Web Buyer Storefront (React 18, Chakra UI v2, React Router v7, Vercel)
- `backend/` — Express 5 API Server (authoritative checkout, UPI bucket/suffix allocation, reconciliation, signed media uploads, analytics, FCM)
- `firebase/` — Firestore security rules (`firestore.rules`), composite indexes (`firestore.indexes.json`), emulator config (`firebase.json`), and maintenance scripts (`scripts/`)
- `docs/` — Architecture guides, API contracts, key setup/rotation runbooks, and deployment runbooks
- `.github/workflows/` — Path-filtered CI workflows for Android, Frontend, Backend, and Firebase

## Quick Start (New Firebase Project & Fresh Keys)

1. **Firebase Project (`firebase/`):**
   - Copy `firebase/.firebaserc.example` to `firebase/.firebaserc` and set your **new** Firebase project ID.
   - Deploy rules & indexes: `firebase deploy --config firebase/firebase.json --only firestore:rules,firestore:indexes`
2. **Backend (`backend/`):**
   - Copy `backend/.env.example` to `backend/.env` and set `FIREBASE_SERVICE_ACCOUNT`, `CORS_ORIGINS`, `ROOT_STOREFRONT_DOMAIN`, and `CLOUDINARY_*`.
   - `cd backend && npm ci && npm test && npm start`
3. **Frontend (`frontend/`):**
   - Copy `frontend/.env.example` to `frontend/.env` and populate `REACT_APP_API_BASE_URL` and `REACT_APP_FIREBASE_*`.
   - `cd frontend && npm ci && npm run lint && npm test -- --watchAll=false && npm run build`
4. **Android (`android/`):**
   - Download your **new** `google-services.json` from Firebase Console into `android/app/` (gitignored).
   - Copy `android/secrets.properties.example` to `android/secrets.properties` (gitignored).
   - `cd android && ./gradlew :app:testDevDebugUnitTest :app:assembleDevDebug`

See [docs/runbooks/KEY_ROTATION_AND_NEW_PROJECT_SETUP.md](docs/runbooks/KEY_ROTATION_AND_NEW_PROJECT_SETUP.md) for the complete new-project provisioning and key setup checklist.
