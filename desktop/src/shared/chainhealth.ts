// Chain health: turning per-hop probe results into one state. Pure, so the
// self-test can cover it and the window can render the same words.
import type { ChainHealth, ChainHopHealth } from './types'

/**
 * Hops are probed outer first; each inner probe also passes the outer hops, so the
 * first hop that does not answer is the one at fault. All answering is 'ok'; the
 * last hop answering while an earlier probe failed (a flaky probe) is 'degraded';
 * the last hop silent is 'down'.
 */
export function summarizeChainHealth(hops: ChainHopHealth[], checkedAt = Date.now()): ChainHealth {
  if (!hops.length || hops.every((h) => h.ok === undefined)) return { state: 'unknown', hops, checkedAt }
  const failing = hops.find((h) => h.ok === false)
  const last = hops[hops.length - 1]
  if (!failing) return { state: 'ok', hops, checkedAt }
  if (last.ok) return { state: 'degraded', hops, checkedAt, failingHop: failing.label }
  return { state: 'down', hops, checkedAt, failingHop: failing.label }
}
