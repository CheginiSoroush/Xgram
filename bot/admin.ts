// xgram: single source of truth for /admin claim decisions, shared by index.ts and unit-tested
// in test/admin-claim.test.ts. Semantics mirror bot/cloudflare/worker.js:
//   1) ADMIN_ID env set  -> that id is the only admin; /admin never takes over
//   2) env unset         -> takeover allowed only while NO admin_id is stored
//   3) every other case  -> 'deny' (the caller sends NOT_ADMIN)
// This closes the takeover bug where any user could overwrite the stored admin_id by sending
// /admin whenever the env var was unset.
export type AdminClaimVerdict = 'already' | 'claim' | 'deny'

export function resolveAdminClaim(envAdminId: number, storedAdminId: string | null, userId: number): AdminClaimVerdict {
  if (envAdminId > 0) return userId === envAdminId ? 'already' : 'deny'
  const stored = Number(storedAdminId || 0)
  if (stored > 0) return stored === userId ? 'already' : 'deny'
  return 'claim'
}
