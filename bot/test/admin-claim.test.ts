import { describe, expect, test } from 'bun:test'
import { resolveAdminClaim } from '../admin'

describe('resolveAdminClaim', () => {
  test('env ADMIN_ID set: only that id is admin, /admin never takes over', () => {
    expect(resolveAdminClaim(111, null, 111)).toBe('already')
    expect(resolveAdminClaim(111, null, 222)).toBe('deny')
    expect(resolveAdminClaim(111, '222', 222)).toBe('deny')
  })

  test('env unset: takeover allowed only while no admin_id is stored', () => {
    expect(resolveAdminClaim(0, null, 222)).toBe('claim')
    expect(resolveAdminClaim(0, '', 222)).toBe('claim')
  })

  test('env unset: stored admin keeps the role, strangers get NOT_ADMIN', () => {
    expect(resolveAdminClaim(0, '111', 111)).toBe('already')
    expect(resolveAdminClaim(0, '111', 222)).toBe('deny')
  })

  test('regression: a stranger can no longer overwrite the stored admin_id', () => {
    // old behaviour: `else if (!ADMIN_ID)` ignored the stored claim, so any user sending /admin
    // while env was unset replaced meta.admin_id — the takeover bug from the 2026-12-27 audit
    const verdict = resolveAdminClaim(0, '111', 222)
    expect(verdict).not.toBe('claim')
    expect(verdict).toBe('deny')
  })
})
