const assert=require('node:assert/strict');const L=require('../assets/logic.js');
const ms=s=>+new Date(s);let r=[{state:'confirmed',kind:'sleep',start:ms('2026-10-10T23:00:00+09:00'),end:ms('2026-10-11T07:00:00+09:00')},{state:'confirmed',kind:'sleep',start:ms('2026-10-12T01:00:00+09:00'),end:ms('2026-10-12T09:00:00+09:00')},{state:'candidate',kind:'sleep',start:ms('2026-10-12T22:00:00+09:00'),end:ms('2026-10-13T07:00:00+09:00')}];let s=L.stats(r,ms('2026-10-10T00:00:00+09:00'),ms('2026-10-14T00:00:00+09:00'));assert.equal(s.count,2);assert.equal(s.avg,8*3600000);assert.equal(L.averageTime(s.bed),'00:00');assert.equal(L.averageTime(s.wake),'08:00');let p=L.segments(r,L.day(ms('2026-10-11T12:00:00+09:00')));assert.equal(p[0].left,0);assert.equal(Math.round(p[0].width),29);assert.equal(L.circular([0,720]),null);assert.equal(L.validate(1,86400002,1e12),false);assert.equal(L.validate(NaN,5,1e12),false);assert.equal(L.key(L.shift(ms('2026-12-31T00:00:00+09:00'),1)),'2027-01-01');console.log('PASS: statistics, midnight splitting, midnight averaging, validation, calendar boundaries');
const day=L.day(ms('2026-12-18T10:00:00')),H=3600000,M=60000;
const sleep={state:'confirmed',kind:'sleep',start:day+10*H,end:day+18*H,checks:[
 {start:day+13*H,end:day+13*H+3*M,app:'카카오톡'},
 {start:day+13*H+3*M,end:day+13*H+8*M,app:'YouTube'}]};
assert.equal(L.duration(L.sleepMs(sleep)),'7시간 52분');
assert.equal(L.stats([sleep],day,day+24*H).avg,8*H-8*M);
assert.equal(L.checks(sleep).apps.get('카카오톡'),3*M);
assert.equal(L.checks(sleep).apps.get('YouTube'),5*M);
assert.equal(L.checks(sleep,day+13*H+4*M,day+18*H).used,4*M);
global.Logic=L;
const report=require('../assets/day.js');
assert.equal(report.sleepFor([sleep],day).total,8*H-8*M);
console.log('PASS: app totals, edited interval, pattern and report agree');
