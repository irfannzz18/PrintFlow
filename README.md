# PrintFlow — Smart Printer by QR

Two-sided virtual print shop platform: a customer portal and a shopkeeper kiosk, backed by an Express/Socket.IO API.

## Apps
- Customer: `/?view=customer` — join a shop by QR/code, upload PDF/images, configure paper, colour, sides and copies, then submit an order.
- Shopkeeper: `/?view=shop` — shop QR, live queue, printer connection status, order workflow and daily totals.
- Demo: `/` — side-by-side customer and shop views.

## Stack
React 18, TypeScript, Vite, Tailwind, pdf-lib, QRCode, Express, Socket.IO, SQLite (better-sqlite3), Capacitor Android wrapper and Electron desktop wrapper.

## Run locally
```bash
npm install
cp .env.example .env
npm run dev
```
Vite runs on http://localhost:5173 and API on http://localhost:8787. The Vite server proxies /api and /socket.io to the API.

## Production
```bash
npm run build
npm start
```
Set `PORT`, `CLIENT_ORIGIN` and `DATABASE_PATH` on your host. Deploy the Node service with persistent disk storage for SQLite. The app serves the built frontend from Express.

## Android / Windows
```bash
npm run build
npx cap add android
npx cap sync android
npx cap open android
```
Build the APK from Android Studio (Build > Build Bundle(s) / APK(s)). For Windows, install dependencies on Windows and run `npm run desktop:build`; the Electron builder produces an installer. Native builds require the Android SDK / Windows build environment.

## Printer connectivity
The shop app offers Web Bluetooth where supported (Chrome on Android/desktop, HTTPS, user gesture, compatible GATT printer). Many receipt printers use Bluetooth Classic or vendor-specific protocols and are not exposed by Web Bluetooth. For those devices use a manufacturer Android SDK/native bridge; the UI never reports a connection unless the browser confirms one. Standard A4 printers can use the system print dialog / OS printer driver. The shopkeeper can print a PDF/image using the browser print dialog.

## Security and privacy
Uploads are validated and stored temporarily on the server so the shop device can retrieve them. This is not end-to-end AES encryption: use HTTPS, restrict access, configure short retention, and do not upload Aadhaar or other sensitive identity documents until you have deployed authentication, authorization, encrypted object storage, and a legally reviewed privacy process. The demo uses a local shop access code and expiring file records; production deployment should add account authentication and payment-provider webhooks.

## Payments
Checkout is explicitly marked **demo payment** and does not collect money. Integrate Razorpay/UPI with server-side order creation, signature verification and webhooks before accepting real payments.

## GitHub
Create an empty repository, then:
```bash
git clone https://github.com/irfannzz18/PrintFlow.git
cd PrintFlow
npm install
npm run dev
```

## License
MIT
