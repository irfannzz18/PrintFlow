# PrintFlow — Smart Printer by QR

PrintFlow is a customer-first QR printing app with a separate shop-owner console. The home screen is deliberately simple: four print choices in a 2×2 grid, a nearby-location map, and a small QR scanner. The only bottom tabs are **Home** and **Account**. Shop-owner tools are kept inside Account.

## Customer app

- Four quick choices: Single side, Front & back, Black & white, Full colour.
- Paper customization after choosing a print mode: A4, A3, A5, Legal, Photo 4×6, Photo 5×7 and Aadhaar Xerox.
- PDF/JPG/PNG upload, PDF page counting, copy count and estimated price.
- QR scanning using the camera or a QR image selected from the gallery.
- Current location permission and a Google Maps view for the user's current coordinates.
- Light, dark and system appearance.
- Account UI for Google, email/password and phone/SMS OTP authentication through Firebase.
- WebAuthn passkey registration and verification after account sign-in. Fingerprint/face data remains with the device authenticator.

## Shop-owner console

Open **Account → Shop owner access**. Set the shop ID and display the generated QR at the counter. The console receives live print-job notifications and provides a browser print hand-off. It is intentionally not shown as a Home button or a public admin tab.

## Local development

Requires Node.js 20+ and npm.

```bash
git clone https://github.com/irfannzz18/PrintFlow.git
cd PrintFlow
npm install
cp .env.example .env
npm run dev
```

Vite runs at `http://localhost:5173`; the Express API runs at `http://localhost:8787`.

## Firebase authentication setup

Create a Firebase project and register a Web app. In Firebase Authentication, enable **Google**, **Email/Password**, and **Phone** providers. Add the web app config values to the environment:

- `VITE_FIREBASE_API_KEY`
- `VITE_FIREBASE_AUTH_DOMAIN`
- `VITE_FIREBASE_PROJECT_ID`
- `VITE_FIREBASE_APP_ID`
- `VITE_FIREBASE_MESSAGING_SENDER_ID`

For GitHub Actions APK/EXE builds, add `VITE_FIREBASE_API_KEY` as a GitHub Actions secret and the remaining `VITE_FIREBASE_*` values as repository Actions variables (or set them all as secrets and update the workflow references). In Firebase Authentication, add the deployed domain to Authorized domains. Phone sign-in requires Firebase's reCAPTCHA flow and SMS quotas.

Passkeys require HTTPS and the exact hostname/origin. Set `WEBAUTHN_RP_ID` and `WEBAUTHN_ORIGIN` on the API service. A passkey is device-bound; the app never receives biometric images.

## Backend and Render

The included `render.yaml` describes a Node web service with a persistent disk for SQLite and uploaded print files. Deploy the Blueprint from:

`https://dashboard.render.com/blueprint/new?repo=https://github.com/irfannzz18/PrintFlow`

The Android/Windows app uses `VITE_API_URL` (defaults to `https://printflow.onrender.com`) to reach the hosted API. If your Render service has a different hostname, set `VITE_API_URL` in GitHub Actions variables and rebuild both binaries.

## Android and Windows builds

Every push to `main` triggers:
- A web TypeScript/Vite build.
- An Android debug APK build with camera and location permissions and the PrintFlow launcher icon.
- A Windows NSIS installer build.

Download `PrintFlow-Android-APK` and `PrintFlow-Windows-Installer` from the Artifacts section of the successful GitHub Actions run. These are CI test/release artifacts; Android release signing and Windows code signing have not been configured.

## Current integration limits — read before public launch

- Checkout is not yet connected to UPI/Razorpay; the app currently submits a print request and estimates its price.
- The shop print action opens the document in the operating system/browser print dialog. It does not yet guarantee direct, unattended printing to every USB, Wi-Fi, Bluetooth Classic or GATT printer.
- Shop-owner authentication/authorization and customer-to-shop job access control need a production security implementation before public deployment. Do not expose sensitive customer files on a public service.
- The current SQLite/upload flow is a development foundation, not a certified secure document-erasure service. Add encryption, strict retention/deletion, rate limiting, monitoring, backups and a security review before handling Aadhaar, identity, financial or other sensitive documents.
- The Google Maps view shows the user's current location. A verified nationwide directory of participating PrintFlow machines must be built and maintained before the app can show real machines in every city or village.
- Android asks for location/camera permissions when the feature is used. Apps cannot silently switch the phone's Wi-Fi, GPS or Bluetooth system toggles on; users must enable those controls in Android quick settings.

## License

MIT
