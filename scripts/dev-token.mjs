#!/usr/bin/env node
// Prints a Supabase-style access token signed with a LOCAL HS256 secret, so the app can be
// clicked through without a real Supabase project. Never use a real project's secret here.
//
//   SUPABASE_URL=http://localhost:9999 SUPABASE_JWT_SECRET=<local secret> \
//     node scripts/dev-token.mjs --sub admin-1 --email admin@example.test --organizer
//
// The backend must run with the same SUPABASE_URL and SUPABASE_JWT_SECRET. In the dev
// frontend, paste the token into the browser console:
//   localStorage.dev_access_token = '<token>'
import { createHmac } from 'node:crypto';

const args = process.argv.slice(2);
const opt = (name, fallback) => {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] && !args[i + 1].startsWith('--') ? args[i + 1] : fallback;
};
const flag = (name) => args.includes(`--${name}`);

const url = (process.env.SUPABASE_URL || '').replace(/\/+$/, '');
const secret = process.env.SUPABASE_JWT_SECRET || '';
if (!url || !secret) {
  console.error('Set SUPABASE_URL and SUPABASE_JWT_SECRET (the same local values the backend uses).');
  process.exit(1);
}

const now = Math.floor(Date.now() / 1000);
const hours = Number(opt('hours', '12'));
const payload = {
  iss: `${url}/auth/v1`,
  aud: 'authenticated',
  sub: opt('sub', 'dev-user'),
  email: opt('email', 'dev@example.test'),
  role: 'authenticated',
  iat: now,
  exp: now + Math.round(hours * 3600),
  app_metadata: flag('organizer') ? { role: 'organizer' } : {},
  user_metadata: {},
};

const b64 = (obj) => Buffer.from(JSON.stringify(obj)).toString('base64url');
const unsigned = `${b64({ alg: 'HS256', typ: 'JWT' })}.${b64(payload)}`;
const sig = createHmac('sha256', secret).update(unsigned).digest('base64url');
console.log(`${unsigned}.${sig}`);
