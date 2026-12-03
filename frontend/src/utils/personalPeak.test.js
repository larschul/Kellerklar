// SPDX-License-Identifier: AGPL-3.0-only
import { test, expect } from 'vitest';
import { suggestPersonalPeak as s } from './personalPeak.mjs';
for (const [pref, expected] of [['early',[2026,2029]],['balanced',[2029,2032]],['late',[2032,2035]]]) {
  test(pref, () => expect(s('2026','2035',pref)).toEqual({peakFrom:expected[0],peakUntil:expected[1]}));
}
for (const [a,b,p] of [['',2035,'early'],[null,2035,'early'],[2027,'','early'],[2035,2026,'late'],[1899,2035,'late'],[2026,2201,'late'],[2026.5,2035,'late'],['2e3',2035,'late'],[2026,2035,'unknown'],[true,2035,'early']]) {
  test(`rejects ${JSON.stringify([a,b,p])}`,()=>expect(s(a,b,p)).toBeNull());
}
test('same-year window',()=>expect(s(2026,2026,'late')).toEqual({peakFrom:2026,peakUntil:2026}));
test('all preferences stay within bounds, sorted',()=>{
  for(let span=0;span<=100;span++) {
    const r=['early','balanced','late'].map(p=>s(2000,2000+span,p));
    for(const x of r) expect(x.peakFrom>=2000 && x.peakUntil<=2000+span && x.peakFrom<=x.peakUntil).toBe(true);
    expect(r[0].peakFrom<=r[1].peakFrom && r[1].peakFrom<=r[2].peakFrom).toBe(true);
  }
});
