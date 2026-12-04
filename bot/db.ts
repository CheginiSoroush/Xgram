import { Database } from 'bun:sqlite'
import { mkdirSync } from 'node:fs'
import { join } from 'node:path'

const dir = join(import.meta.dir, 'data')
mkdirSync(dir, { recursive: true })

export const db = new Database(join(dir, 'bot.sqlite'))
db.exec('PRAGMA journal_mode = WAL')
db.exec(`
CREATE TABLE IF NOT EXISTS users(
  id INTEGER PRIMARY KEY,
  name TEXT DEFAULT '',
  username TEXT DEFAULT '',
  joined INTEGER DEFAULT 0,
  started_at INTEGER DEFAULT 0,
  last_seen INTEGER DEFAULT 0,
  remind_count INTEGER DEFAULT 0,
  last_remind_at INTEGER DEFAULT 0,
  blocked INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE IF NOT EXISTS payments(
  charge_id TEXT PRIMARY KEY,
  user_id INTEGER DEFAULT 0,
  name TEXT DEFAULT '',
  stars INTEGER DEFAULT 0,
  ts INTEGER DEFAULT 0
);
`)

interface User {
  id: number
  name: string
  username: string
  joined: number
  started_at: number
  last_seen: number
  remind_count: number
  last_remind_at: number
  blocked: number
}

const q = {
  get: db.query<[number], User>('SELECT * FROM users WHERE id = ?'),
  all: db.query<[], User>('SELECT * FROM users'),
  insert: db.query<[number, string, string, number]>('INSERT OR IGNORE INTO users(id, name, username, started_at) VALUES (?, ?, ?, ?)'),
  touch: db.query<[string, string, number, number]>('UPDATE users SET name = ?, username = ?, last_seen = ? WHERE id = ?'),
  setJoined: db.query<[number, number]>('UPDATE users SET joined = ? WHERE id = ?'),
  setBlocked: db.query<[number, number]>('UPDATE users SET blocked = ? WHERE id = ?'),
  setReminded: db.query<[number, number]>('UPDATE users SET remind_count = remind_count + 1, last_remind_at = ? WHERE id = ?'),
  pending: db.query<[number, number], User>('SELECT * FROM users WHERE joined = 0 AND blocked = 0 AND last_remind_at < ?'),
  counts: db.query<[], { total: number; blocked: number; joined: number; pending: number; reminders: number }>(
    'SELECT COUNT(*) total, SUM(blocked) blocked, SUM(joined) joined, SUM(CASE WHEN joined = 0 AND blocked = 0 THEN 1 ELSE 0 END) pending, SUM(remind_count) reminders FROM users',
  ),
}

export function touchUser(id: number, name = '', username = '') {
  const now = Math.floor(Date.now() / 1000)
  q.insert.run(id, name, username, now)
  q.touch.run(name, username, now, id)
  return q.get.get(id)
}

export const getUser = (id: number) => q.get.get(id)
export const setJoined = (id: number, v: boolean) => q.setJoined.run(id, v ? 1 : 0)
export const markBlocked = (id: number, v = true) => q.setBlocked.run(id, v ? 1 : 0)
export const markReminded = (id: number) => q.setReminded.run(Math.floor(Date.now() / 1000), id)
export const allUsers = () => q.all.all()
export const pendingUsers = (minIntervalSec: number) => q.pending.all(Math.floor(Date.now() / 1000) - minIntervalSec)
export const stats = () => {
  const c = q.counts.get()
  return { total: c.total || 0, blocked: c.blocked || 0, joined: c.joined || 0, pending: c.pending || 0, reminders: c.reminders || 0 }
}

export function getMeta(key: string) {
  return (db.query<[string], { value: string }>('SELECT value FROM meta WHERE key = ?').get(key))?.value
}
export const setMeta = (key: string, value: string) =>
  db.query<[string, string]>('INSERT INTO meta(key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value').run(key, value)

interface Payment {
  charge_id: string
  user_id: number
  name: string
  stars: number
  ts: number
}

export function recordPayment(chargeId: string, userId: number, name: string, stars: number) {
  db.query<[string, number, string, number, number]>('INSERT OR IGNORE INTO payments(charge_id, user_id, name, stars, ts) VALUES (?, ?, ?, ?, ?)').run(
    chargeId,
    userId,
    name,
    stars,
    Math.floor(Date.now() / 1000),
  )
}
export const getPayment = (chargeId: string) =>
  db.query<[string], Payment>('SELECT * FROM payments WHERE charge_id = ?').get(chargeId)
export const deletePayment = (chargeId: string) => db.query<[string]>('DELETE FROM payments WHERE charge_id = ?').run(chargeId)
export const recentPayments = (limit = 10) => db.query<[number], Payment>('SELECT * FROM payments ORDER BY ts DESC LIMIT ?').all(limit)
export const paymentStats = () => {
  const c = db.query<[], { count: number; stars: number }>('SELECT COUNT(*) count, SUM(stars) stars FROM payments').get()
  return { count: c?.count || 0, stars: c?.stars || 0 }
}
