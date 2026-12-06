# New Firebase Project, Key Provisioning & Legacy Revocation Runbook

Follow these steps before deploying or pushing live configuration:

## 1. Create a Brand-New Firebase Project
1. Open [Firebase Console](https://console.firebase.google.com/) -> **Add project** -> create your new project (`<new-project-id>`).
2. Enable **Authentication** -> Sign-in method -> enable **Email/Password** and **Google**.
3. Create **Cloud Firestore** (Native mode, choose region closest to your Render backend & users).
4. Verify **Firebase Cloud Messaging (FCM v1)** is enabled in Project Settings -> Cloud Messaging.
5. Copy `firebase/.firebaserc.example` to `firebase/.firebaserc` (gitignored or project-specific) and set `"default": "<new-project-id>"`.
6. Deploy rules & indexes:
   ```bash
   firebase deploy --config firebase/firebase.json --only firestore:rules,firestore:indexes --project <new-project-id>
   ```

## 2. Generate New Firebase Admin SDK Key (Backend Only)
1. Open Google Cloud Console for `<new-project-id>` -> **IAM & Admin -> Service Accounts**.
2. Select the Firebase Admin SDK service account -> **Keys -> Add Key -> Create new key -> JSON**.
3. Save the downloaded JSON **outside** this repository (for local CLI scripts via `GOOGLE_APPLICATION_CREDENTIALS`).
4. Paste its minified single-line JSON into your Render backend service's `FIREBASE_SERVICE_ACCOUNT` environment variable.
5. **Revoke the old key**: In the legacy `easysell-hashu` GCP Console -> Service Accounts -> `firebase-adminsdk-fbsvc@easysell-hashu.iam.gserviceaccount.com` -> **Delete** key `bc4364e9c64a1fe292c2782f4938221c0d25d856`.

## 3. Register New Web & Android Apps (New API Keys & OAuth Clients)
1. **Web App (`frontend/`):**
   - In `<new-project-id>` Firebase Console -> **Project Settings -> Add App -> Web**.
   - Put the new values into Vercel Environment Variables (and local `frontend/.env`, gitignored) using `REACT_APP_FIREBASE_*` keys from `frontend/.env.example`.
   - In GCP Console -> **APIs & Services -> Credentials**, restrict the new Web API key by **HTTP referrers** (`https://store.mmproperty.in/*`, `https://*.store.mmproperty.in/*`, plus your custom domains) and restrict APIs to Firebase Auth, Firestore, Installations, and FCM.
2. **Android App (`android/`):**
   - Register `com.easysell` (and `com.easysell.dev` for the `dev` flavor) in `<new-project-id>` Firebase Console, adding your **debug + release / Play App Signing SHA-1 and SHA-256** fingerprints.
   - Download the new `google-services.json` into `android/app/google-services.json` (gitignored; never commit real keys if keeping repo project-agnostic).
   - `SignInActivity` reads `R.string.default_web_client_id` automatically from `google-services.json`.
   - Restrict the new Android API key in GCP Console to package `com.easysell` + your SHA-1 and Firebase APIs only.

## 4. Provision New Cloudinary Credentials (Signed Uploads)
1. Create a new Cloudinary account/environment (or regenerate **API Key** & **API Secret** under Settings -> Access Keys).
2. Disable legacy unsigned upload presets (`easysell_preset`, `easysell_unsigned`) once clients migrate to signed uploads (`POST /api/media/upload-signature`) or create new restricted presets (`jpg,jpeg,png,webp`, max 5 MB, folder isolation).
3. Configure `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, and `ALLOWED_PROOF_HOST_PREFIX` in Render env vars, and update `android/secrets.properties` (gitignored).

## 5. Fresh Push to New GitHub Repository
1. Run the pre-push verification script (`git status`, `git log`, and secret scan) confirming zero old keys, zero nested `.git` directories, and zero PII/logs/backups.
2. Add your new remote and push:
   ```bash
   git remote add origin https://github.com/<your-org>/<your-new-repo>.git
   git push -u origin main
   ```
3. Archive/make private or delete the legacy repositories (`EasySellHarshu`, `EasySell-WEB`, `EasySell-Backend`).
