import 'dotenv/config';
import express from 'express';
import http from 'node:http';
import path from 'node:path';
import fs from 'node:fs';
import crypto from 'node:crypto';
import cors from 'cors';
import multer from 'multer';
import { Pool } from 'pg';
import { Server } from 'socket.io';
import { generateRegistrationOptions, verifyRegistrationResponse, generateAuthenticationOptions, verifyAuthenticationResponse } from '@simplewebauthn/server';

const app = express();
const server = http.createServer(app);
const io = new Server(server, { cors: { origin: true } });
const port = Number(process.env.PORT || 8787);
const dir = process.env.UPLOAD_DIR || './data/uploads';
fs.mkdirSync(dir, { recursive: true });
if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required. Configure the Render PostgreSQL connection string.');
const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.PGSSL === 'true' ? { rejectUnauthorized: false } : undefined,
  max: 8,
  idleTimeoutMillis: 30000,
  connectionTimeoutMillis: 10000
});

async function initializeDatabase() {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS shops (
      shop_id TEXT PRIMARY KEY, display_name TEXT NOT NULL DEFAULT 'Print shop',
      available BOOLEAN NOT NULL DEFAULT TRUE, color_available BOOLEAN NOT NULL DEFAULT TRUE,
      bw_available BOOLEAN NOT NULL DEFAULT TRUE,
      paper_sizes JSONB NOT NULL DEFAULT '["A4","A3","A5","Legal","Photo 4×6","Photo 5×7","Aadhaar Xerox"]'::jsonb,
      printer_type TEXT NOT NULL DEFAULT 'system', printer_address TEXT,
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE TABLE IF NOT EXISTS jobs (
      id TEXT PRIMARY KEY, token TEXT NOT NULL, shop_id TEXT NOT NULL,
      file_path TEXT NOT NULL, file_name TEXT NOT NULL, mime_type TEXT NOT NULL,
      payload JSONB NOT NULL, status TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );
    CREATE INDEX IF NOT EXISTS jobs_shop_created_idx ON jobs(shop_id, created_at DESC);
    CREATE TABLE IF NOT EXISTS passkeys (
      username TEXT PRIMARY KEY, credential_id TEXT NOT NULL, public_key TEXT NOT NULL,
      counter BIGINT NOT NULL, transports JSONB
    );
    CREATE TABLE IF NOT EXISTS passkey_challenges (
      username TEXT PRIMARY KEY, challenge TEXT NOT NULL, purpose TEXT NOT NULL,
      created_at TIMESTAMPTZ NOT NULL
    );
  `);
}
const upload = multer({
  storage: multer.diskStorage({
    destination: dir,
    filename: (_req, _file, cb) => cb(null, crypto.randomUUID())
  }),
  limits: { fileSize: 25 * 1024 * 1024 },
  fileFilter: (_req, file, cb) => cb(null, ['application/pdf', 'image/png', 'image/jpeg'].includes(file.mimetype))
});
app.use(cors());
app.use(express.json({ limit: '1mb' }));
app.get('/api/health', async (_req, res) => {
  try { await pool.query('SELECT 1'); res.json({ ok: true, database: 'connected', service: 'PrintFlow API' }); }
  catch { res.status(503).json({ ok: false, database: 'unavailable' }); }
});

app.post('/api/jobs', upload.single('file'), async (req, res) => {
  if (!req.file) return res.status(400).json({ error: 'Valid PDF or image required' });
  try {
    const p = JSON.parse(String(req.body.job));
    if (!p.id || !p.shopId || !p.token || !Number.isFinite(p.price) || p.price < 0) throw new Error('Invalid job');
    if (!/^[A-Z0-9-]{2,20}$/.test(p.shopId)) throw new Error('Invalid shop code');
    const now = new Date().toISOString();
    const job = { ...p, fileName: req.file.originalname, mimeType: req.file.mimetype, createdAt: now, status: 'payment_pending', fileUrl: '/api/jobs/' + p.id + '/file' };
    await pool.query(
      'INSERT INTO jobs(id,token,shop_id,file_path,file_name,mime_type,payload,status,created_at) VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9)',
      [p.id, p.token, p.shopId, req.file.path, req.file.originalname, req.file.mimetype, JSON.stringify(p), 'payment_pending', now]
    );
    io.to('shop:' + p.shopId).emit('job:new', job);
    res.status(201).json({ id: p.id, fileUrl: job.fileUrl, status: job.status });
  } catch (error) {
    fs.unlink(req.file.path, () => {});
    res.status(400).json({ error: error instanceof Error ? error.message : 'Invalid order' });
  }
});

app.post('/api/connector/register', async (req, res) => {
  try {
    const displayName = String(req.body?.displayName || 'PrintFlow Shop').slice(0, 80);
    const printerType = ['bluetooth','network','usb','ipp','escpos','system'].includes(req.body?.printerType) ? req.body.printerType : 'system';
    const printerAddress = typeof req.body?.printerAddress === 'string' ? req.body.printerAddress.slice(0,200) : null;
    let shopId = '';
    for (let attempt=0; attempt<5; attempt++) {
      shopId = 'PF-' + crypto.randomBytes(3).toString('hex').toUpperCase();
      const exists = await pool.query('SELECT 1 FROM shops WHERE shop_id=$1', [shopId]);
      if (!exists.rowCount) break;
      shopId = '';
    }
    if (!shopId) return res.status(503).json({error:'Could not allocate a unique shop QR. Retry.'});
    await pool.query('INSERT INTO shops(shop_id,display_name,printer_type,printer_address) VALUES($1,$2,$3,$4)', [shopId,displayName,printerType,printerAddress]);
    res.status(201).json({shopId,displayName,printerType});
  } catch (error) { res.status(500).json({error:error instanceof Error?error.message:'Shop registration failed'}); }
});
app.get('/api/shops/:shopId', async (req, res) => {
  if (!/^[A-Z0-9-]{2,20}$/.test(req.params.shopId)) return res.status(400).json({ error: 'Invalid shop code' });
  const result = await pool.query('SELECT shop_id,display_name,available,color_available,bw_available,paper_sizes,printer_type,updated_at FROM shops WHERE shop_id=$1', [req.params.shopId]);
  if (!result.rowCount) return res.json({ shopId: req.params.shopId, displayName: 'Print shop', available: true, colorAvailable: true, bwAvailable: true, paperSizes: ['A4','A3','A5','Legal','Photo 4×6','Photo 5×7','Aadhaar Xerox'], printerType: 'system' });
  const row = result.rows[0];
  res.json({ shopId: row.shop_id, displayName: row.display_name, available: row.available, colorAvailable: row.color_available, bwAvailable: row.bw_available, paperSizes: row.paper_sizes, printerType: row.printer_type, updatedAt: row.updated_at });
});
app.get('/api/admin/shops', async (req, res) => {
  const key = process.env.PRINTFLOW_ADMIN_KEY;
  if (!key || req.get('x-admin-key') !== key) return res.sendStatus(401);
  const result = await pool.query('SELECT shop_id,display_name,available,color_available,bw_available,paper_sizes,printer_type,printer_address,updated_at FROM shops ORDER BY updated_at DESC');
  res.json(result.rows.map(row => ({ shopId: row.shop_id, displayName: row.display_name, available: row.available, colorAvailable: row.color_available, bwAvailable: row.bw_available, paperSizes: row.paper_sizes, printerType: row.printer_type, printerAddress: row.printer_address, updatedAt: row.updated_at })));
});
app.put('/api/admin/shops/:shopId', async (req, res) => {
  const key = process.env.PRINTFLOW_ADMIN_KEY;
  if (!key || req.get('x-admin-key') !== key) return res.sendStatus(401);
  const shopId = req.params.shopId.toUpperCase();
  if (!/^[A-Z0-9-]{2,20}$/.test(shopId)) return res.status(400).json({ error: 'Invalid shop code' });
  const body = req.body || {};
  const sizes = Array.isArray(body.paperSizes) ? body.paperSizes.filter((x: unknown) => typeof x === 'string' && x.length <= 40).slice(0, 20) : ['A4'];
  const result = await pool.query(
    'INSERT INTO shops(shop_id,display_name,available,color_available,bw_available,paper_sizes,printer_type,printer_address,updated_at) VALUES($1,$2,$3,$4,$5,$6,$7,$8,NOW()) ON CONFLICT(shop_id) DO UPDATE SET display_name=EXCLUDED.display_name,available=EXCLUDED.available,color_available=EXCLUDED.color_available,bw_available=EXCLUDED.bw_available,paper_sizes=EXCLUDED.paper_sizes,printer_type=EXCLUDED.printer_type,printer_address=EXCLUDED.printer_address,updated_at=NOW() RETURNING shop_id,display_name,available,color_available,bw_available,paper_sizes,printer_type,updated_at',
    [shopId, String(body.displayName || 'Print shop').slice(0,80), body.available !== false, body.colorAvailable !== false, body.bwAvailable !== false, JSON.stringify(sizes), ['system','network','bluetooth','usb','ipp','escpos'].includes(body.printerType) ? body.printerType : 'system', typeof body.printerAddress === 'string' ? body.printerAddress.slice(0,200) : null]
  );
  const row = result.rows[0];
  io.emit('shop:settings', { shopId, updatedAt: row.updated_at });
  res.json({ shopId: row.shop_id, displayName: row.display_name, available: row.available, colorAvailable: row.color_available, bwAvailable: row.bw_available, paperSizes: row.paper_sizes, printerType: row.printer_type, updatedAt: row.updated_at });
});

app.get('/api/shops/:shopId/jobs', async (req, res) => {
  if (!/^[A-Z0-9-]{2,20}$/.test(req.params.shopId)) return res.status(400).json({ error: 'Invalid shop code' });
  const result = await pool.query('SELECT payload, status, created_at, file_name FROM jobs WHERE shop_id=$1 ORDER BY created_at DESC LIMIT 100', [req.params.shopId]);
  res.json(result.rows.map(row => ({ ...row.payload, status: row.status, createdAt: row.created_at, fileName: row.file_name, fileUrl: '/api/jobs/' + row.payload.id + '/file' })));
});
app.patch('/api/jobs/:id/payment', async (req, res) => {
  const result = await pool.query("UPDATE jobs SET status='paid' WHERE id=$1 AND status='payment_pending' RETURNING id", [req.params.id]);
  if (!result.rowCount) return res.status(409).json({ error: 'Payment is not awaiting verification' });
  io.emit('job:status', { id: req.params.id, status: 'paid' });
  res.json({ ok: true, status: 'paid' });
});
app.patch('/api/jobs/:id/status', async (req, res) => {
  const status = String(req.body?.status || '');
  if (!['printing', 'completed', 'cancelled'].includes(status)) return res.status(400).json({ error: 'Invalid job status' });
  const result = await pool.query('UPDATE jobs SET status=$1 WHERE id=$2 RETURNING id', [status, req.params.id]);
  if (!result.rowCount) return res.sendStatus(404);
  io.emit('job:status', { id: req.params.id, status });
  res.json({ ok: true, status });
});
app.get('/api/jobs/:id/file', async (req, res) => {
  const result = await pool.query('SELECT file_path,mime_type,file_name FROM jobs WHERE id=$1', [req.params.id]);
  const file = result.rows[0] as { file_path: string; mime_type: string; file_name: string } | undefined;
  if (!file || !fs.existsSync(file.file_path)) return res.sendStatus(404);
  res.type(file.mime_type).set('Content-Disposition', `inline; filename="${file.file_name.replace(/["\\r\\n]/g, '_')}"`).sendFile(path.resolve(file.file_path));
});
app.delete('/api/jobs/:id', async (req, res) => {
  const result = await pool.query('DELETE FROM jobs WHERE id=$1 RETURNING file_path', [req.params.id]);
  const file = result.rows[0] as { file_path: string } | undefined;
  if (file) { try { fs.unlinkSync(file.file_path); } catch {} }
  res.json({ ok: true, deleted: !!file });
});

io.on('connection', socket => {
  socket.on('shop:join', (id: string) => { if (/^[A-Z0-9-]{2,20}$/.test(id)) socket.join('shop:' + id); });
  socket.on('job:update', async (p: { id: string; status: string }) => {
    if (p?.id && ['printing', 'completed', 'cancelled'].includes(p.status)) {
      await pool.query('UPDATE jobs SET status=$1 WHERE id=$2', [p.status, p.id]);
      io.emit('job:status', p);
    }
  });
});

const rpName = 'PrintFlow';
const rpID = process.env.WEBAUTHN_RP_ID || 'localhost';
const expectedOrigin = process.env.WEBAUTHN_ORIGIN || 'http://localhost:5173';
const putChallenge = (username: string, challenge: string, purpose: string) =>
  pool.query('INSERT INTO passkey_challenges(username,challenge,purpose,created_at) VALUES($1,$2,$3,NOW()) ON CONFLICT(username) DO UPDATE SET challenge=EXCLUDED.challenge,purpose=EXCLUDED.purpose,created_at=NOW()', [username, challenge, purpose]);
const getChallenge = (username: string) => pool.query('SELECT challenge,purpose,created_at FROM passkey_challenges WHERE username=$1', [username]);
const deleteChallenge = (username: string) => pool.query('DELETE FROM passkey_challenges WHERE username=$1', [username]);

app.post('/api/passkeys/register/options', async (req, res) => {
  try {
    const username = String(req.body?.username || '').trim().toLowerCase();
    if (!/^(?:[a-z0-9._-]{3,40}|[a-f0-9]{64})$/.test(username)) return res.status(400).json({ error: 'Account name must be 3–40 letters, numbers, dots, underscores or hyphens' });
    const options = await generateRegistrationOptions({ rpName, rpID, userName: username, userID: new TextEncoder().encode(username), attestationType: 'none', authenticatorSelection: { residentKey: 'preferred', userVerification: 'required' } });
    await putChallenge(username, options.challenge, 'register');
    res.json(options);
  } catch (error) { res.status(500).json({ error: error instanceof Error ? error.message : 'Unable to create registration options' }); }
});
app.post('/api/passkeys/register/verify', async (req, res) => {
  try {
    const username = String(req.body?.username || '').trim().toLowerCase();
    const saved = (await getChallenge(username)).rows[0];
    if (!saved || saved.purpose !== 'register' || Date.now() - Date.parse(saved.created_at) > 300000) return res.status(400).json({ error: 'Registration expired. Try again.' });
    const verification = await verifyRegistrationResponse({ response: req.body.response, expectedChallenge: saved.challenge, expectedOrigin, expectedRPID: rpID, requireUserVerification: true });
    await deleteChallenge(username);
    if (!verification.verified || !verification.registrationInfo) return res.status(400).json({ verified: false, error: 'Device verification was not completed' });
    const credential = verification.registrationInfo.credential;
    await pool.query('INSERT INTO passkeys(username,credential_id,public_key,counter,transports) VALUES($1,$2,$3,$4,$5) ON CONFLICT(username) DO UPDATE SET credential_id=EXCLUDED.credential_id,public_key=EXCLUDED.public_key,counter=EXCLUDED.counter,transports=EXCLUDED.transports', [username, credential.id, Buffer.from(credential.publicKey).toString('base64'), credential.counter, JSON.stringify(credential.transports || [])]);
    res.json({ verified: true });
  } catch (error) { res.status(400).json({ verified: false, error: error instanceof Error ? error.message : 'Passkey registration failed' }); }
});
app.post('/api/passkeys/login/options', async (req, res) => {
  try {
    const username = String(req.body?.username || '').trim().toLowerCase();
    const saved = (await pool.query('SELECT credential_id,transports FROM passkeys WHERE username=$1', [username])).rows[0];
    if (!saved) return res.status(404).json({ error: 'No passkey found for this account. Set it up first.' });
    const options = await generateAuthenticationOptions({ rpID, userVerification: 'required', allowCredentials: [{ id: saved.credential_id, transports: saved.transports || [] }] });
    await putChallenge(username, options.challenge, 'login');
    res.json(options);
  } catch (error) { res.status(500).json({ error: error instanceof Error ? error.message : 'Unable to start sign-in' }); }
});
app.post('/api/passkeys/login/verify', async (req, res) => {
  try {
    const username = String(req.body?.username || '').trim().toLowerCase();
    const saved = (await getChallenge(username)).rows[0];
    const credential = (await pool.query('SELECT credential_id,public_key,counter,transports FROM passkeys WHERE username=$1', [username])).rows[0];
    if (!saved || saved.purpose !== 'login' || !credential || Date.now() - Date.parse(saved.created_at) > 300000) return res.status(400).json({ verified: false, error: 'Sign-in expired. Try again.' });
    const verification = await verifyAuthenticationResponse({ response: req.body.response, expectedChallenge: saved.challenge, expectedOrigin, expectedRPID: rpID, credential: { id: credential.credential_id, publicKey: Buffer.from(credential.public_key, 'base64'), counter: Number(credential.counter), transports: credential.transports || [] }, requireUserVerification: true });
    await deleteChallenge(username);
    if (verification.verified) await pool.query('UPDATE passkeys SET counter=$1 WHERE username=$2', [verification.authenticationInfo.newCounter, username]);
    res.json({ verified: verification.verified });
  } catch (error) { res.status(400).json({ verified: false, error: error instanceof Error ? error.message : 'Passkey sign-in failed' }); }
});

const dist = path.resolve('dist');
if (fs.existsSync(dist)) { app.use(express.static(dist)); app.get('*', (_req, res) => res.sendFile(path.join(dist, 'index.html'))); }
initializeDatabase().then(() => server.listen(port, '0.0.0.0', () => console.log('PrintFlow API listening on ' + port))).catch(error => { console.error('Database initialization failed', error); process.exit(1); });
