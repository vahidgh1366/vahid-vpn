/** Semantic version compare: numeric x.y.z (missing parts are 0), a release beats its prereleases. */
export function compareVersions(a: string, b: string): number {
  const parse = (v: string) => {
    const clean = v.trim().replace(/^v/i, '')
    const [core, pre = ''] = clean.split('-', 2)
    const nums = core.split('.').slice(0, 3).map((n) => parseInt(n, 10) || 0)
    while (nums.length < 3) nums.push(0)
    return { nums, pre: pre.split('.').filter(Boolean) }
  }
  const [x, y] = [parse(a), parse(b)]
  for (let i = 0; i < 3; i++) if (x.nums[i] !== y.nums[i]) return x.nums[i] > y.nums[i] ? 1 : -1
  if (!x.pre.length && !y.pre.length) return 0
  if (!x.pre.length) return 1
  if (!y.pre.length) return -1
  for (let i = 0; i < Math.max(x.pre.length, y.pre.length); i++) {
    if (x.pre[i] === undefined) return -1
    if (y.pre[i] === undefined) return 1
    const xn = /^\d+$/.test(x.pre[i]) ? Number(x.pre[i]) : undefined
    const yn = /^\d+$/.test(y.pre[i]) ? Number(y.pre[i]) : undefined
    if (xn !== undefined && yn !== undefined) {
      if (xn !== yn) return xn > yn ? 1 : -1
    } else if (x.pre[i] !== y.pre[i]) return x.pre[i] > y.pre[i] ? 1 : -1
  }
  return 0
}

/** True when version `a` is newer than `b` (semantic, an optional leading "v"). */
export function isNewer(a: string, b: string): boolean {
  return compareVersions(a, b) > 0
}
