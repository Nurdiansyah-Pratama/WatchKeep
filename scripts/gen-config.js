const fs = require('fs')
const path = require('path')

const rootDir = path.resolve(__dirname, '..')
const envPath = path.join(rootDir, '.env')
const watchOut = path.join(rootDir, 'watch-app', 'src', 'config.js')
const androidOut = path.join(rootDir, 'android-app', 'src', 'com', 'watchkeep', 'app', 'KeepConfig.java')

function parseEnv(content) {
  const result = {}
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim()
    if (!line || line.startsWith('#')) continue
    const idx = line.indexOf('=')
    if (idx === -1) continue
    const key = line.slice(0, idx).trim()
    let val = line.slice(idx + 1).trim()
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1)
    }
    result[key] = val
  }
  return result
}

if (!fs.existsSync(envPath)) {
  console.error('\n[ERROR] File .env tidak ditemukan! Salin .env.example menjadi .env lalu isi KEEP_TOPIC.\n')
  process.exit(1)
}

const env = parseEnv(fs.readFileSync(envPath, 'utf8'))
const keepTopic = env.KEEP_TOPIC || ''
const port = parseInt(env.KEEP_PORT || '18767', 10) || 18767

if (!keepTopic || keepTopic.startsWith('ganti_dengan_')) {
  console.error('\n[ERROR] KEEP_TOPIC di .env masih placeholder!\n')
  process.exit(1)
}

fs.mkdirSync(path.dirname(watchOut), { recursive: true })
fs.mkdirSync(path.dirname(androidOut), { recursive: true })

const watchJs = `// AUTO-GENERATED dari .env oleh scripts/gen-config.js — JANGAN di-commit!
export const RELAY_URL = ${JSON.stringify('https://textdb.dev/api/data/' + keepTopic)}
export const LOCAL_PORT = ${port}
`

const androidJava = `package com.watchkeep.app;

// AUTO-GENERATED dari .env oleh scripts/gen-config.js — JANGAN di-commit!
public final class KeepConfig {
    public static final String KEEP_TOPIC = ${JSON.stringify(keepTopic)};
    public static final String RELAY_URL = ${JSON.stringify('https://textdb.dev/api/data/' + keepTopic)};
    public static final String CLOUD_UPLOAD_URL = "https://uguu.se/upload?output=text";
    public static final int PORT = ${port};
}
`

fs.writeFileSync(watchOut, watchJs, 'utf8')
fs.writeFileSync(androidOut, androidJava, 'utf8')
console.log('[gen-config] watch-app/src/config.js & KeepConfig.java berhasil dibuat dari .env')
