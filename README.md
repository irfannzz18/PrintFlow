# PrintFlow — Smart Printer by QR

PrintFlow is a two-interface print-shop workflow: a customer portal and a shopkeeper kiosk. The same responsive app runs as two distinct routes.

## Routes
- **Customer app:** `/?view=customer`
- **Shopkeeper app:** `/?view=shop`
- **Side-by-side demo:** `/`

## Included
- React 18 + TypeScript + Vite + Tailwind styling.
- PDF page counting with pdf-lib; PNG/JPG upload validation.
- SHA-256 file fingerprint via Web Crypto.
- QR shop code and pickup token generation.
- WebAuthn passkey registration and server-side verification using the device's supported fingerprint, face unlock, or Windows Hello prompt. No biometric images are sent to PrintFlow.
- Windows NSIS installer packaging workflow; successful workflow artifacts appear under Actions.
- Express API, SQLite order metadata, temporary file uploads and Socket.IO shop notifications.
- Browser print workflow and Web Bluetooth device picker where supported.
- Capacitor Android wrapper configuration and Electron Windows packaging configuration.

## Run locally
Requires Node.js 20+ and npm.
```bash
git clone https://github.com/irfannzz18/PrintFlow.git
cd PrintFlow
npm install
cp .env.example .env
npm run dev
```
Vite is on `http://localhost:5173`; API is on `http://localhost:8787`.

## Production deployment
```bash
npm run build
npm start
```
Deploy as a Node web service. Keep a persistent disk mounted for `data/`; set `DATABASE_PATH` and `UPLOAD_DIR` to that disk. The included `render.yaml` describes a Render service.

## Android and Windows builds
Android (requires Android Studio and Android SDK):
```bash
npm run build
npx cap add android
npx cap sync android
npx cap open android
```
In Android Studio choose Build > Build Bundle(s) / APK(s).

Windows (run on Windows):
```bash
npm run desktop
npm run desktop:build
```
Electron Builder creates a Windows installer in `dist/` or `release/` according to its configuration. Native packages are built on their target OS/CI runners; APK and EXE binaries are not committed.

## Biometric sign-in setup\nPasskeys require HTTPS in production. Set `WEBAUTHN_RP_ID` to the exact hostname (for example, `printflow.example.com`) and `WEBAUTHN_ORIGIN` to the exact origin (for example, `https://printflow.example.com`). Local development defaults to `localhost` and `http://localhost:5173`. Passkeys are tied to the relying-party domain and device/platform authenticator.\n\n## Printer compatibility
The shop interface requests a Bluetooth GATT device using Web Bluetooth when the browser supports it (typically Chrome, secure HTTPS context, user gesture). This does not support every printer. Many common printers use Bluetooth Classic, proprietary protocols, USB, Wi-Fi, or operating-system drivers. Those require a native Android printer SDK/bridge or the OS print service. The browser print action opens the system print dialog; it does not silently select or guarantee a physical printer.

## Payment and privacy status
Checkout is labelled **demo payment** and does not debit a UPI account. Real payment requires a payment gateway, server-side order creation, signature verification and webhooks. Uploaded documents are stored temporarily on the API server so the shop device can print them. The current demo does not implement end-to-end AES encryption, complete production access control/session management, or a certified secure-erasure mechanism. Passkey endpoints verify device credentials, but this must not be treated as a complete production security review. Do not upload Aadhaar, identity documents, financial records or other sensitive files to a public demo. Deploy HTTPS, authentication, encrypted storage, retention controls and a reviewed privacy process before real customers use it.

## Shop configuration
The demonstration shop is `Smart Printer`, kiosk `BLR-04`, Campus Print Hub, Bengaluru. Change the `SHOP` constant in `src/App.tsx` for your shop.

## License
MIT
