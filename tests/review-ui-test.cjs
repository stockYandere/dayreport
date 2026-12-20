'use strict';
// Exercise all loaded scripts and the native bridge boundary without a device.
const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const assets=path.resolve(__dirname,'../assets');
const start=+new Date('2026-12-21T00:00:00');
let now=start+15*3600000;
const elems=new Map();
function el(k){
 if(!elems.has(k))elems.set(k,{value:'',innerHTML:'',style:{},dataset:{},classList:{remove(){},toggle(){}},
  addEventListener(){},insertAdjacentHTML(_,txt){this.innerHTML+=txt},showModal(){this.open=true},close(){this.open=false}});
 return elems.get(k);
}
let state={},permission=true;
const ctx=vm.createContext({
 document:{body:el('body'),documentElement:el('root'),querySelector:el,querySelectorAll:()=>[]},
 Native:{reviewData(){return JSON.stringify({ok:true,permission,state,work:[],usage:permission?[{day:start,apps:[['yt','YouTube <img>',2]],runs:[[start,start+3600000,0]],until:now}]:[]})},
  saveReview(s){state=JSON.parse(s);return '{"ok":true}'},dayReport(){return JSON.stringify({ok:true,tasks:[],apps:[]})}},
 innerHeight:800,addEventListener(){},setTimeout(){},clearTimeout(){},setInterval(){},Date:class extends Date{static now(){return now}}
});
ctx.window=ctx;
const run=code=>vm.runInContext(code,ctx);
for(const [,file] of fs.readFileSync(path.join(assets,'index.html'),'utf8').matchAll(/script src="([^"]+)"/g))
 vm.runInContext(fs.readFileSync(path.join(assets,file),'utf8'),ctx,{filename:file});
const html=()=>el('#content').innerHTML;
assert.match(html(),/자동 복기/);assert.match(html(),/YouTube &lt;img&gt;/);
run('Growth.goals()');el('#grGoalType').value='check';el('#grTitle').value='복기 <test>';
run('Growth.addGoal()');assert.match(html(),/복기 &lt;test&gt;/);
run('Growth.check('+now+')');assert.match(html(),/100%/);
run('Growth.go(1);Growth.start("study")');
assert.ok(state.running);now+=10*60000;
run('Growth.reset();render();Growth.stop()');assert.equal(state.running,null);
assert.match(html(),/10분/);assert.equal(state.logs.length,1);
run('Growth.apps()');el('#grApp0').value='learn';run('Growth.saveApps()');
assert.equal(state.map.yt,'learn');assert.match(html(),/학습/);
run('Growth.go(2)');assert.match(html(),/근무일과 휴무일/);assert.match(html(),/생활 패턴/);
run('Growth.move(1);Growth.go(3)');assert.match(html(),/day-flow/);
run('Growth.go(0);Growth.setMode("calendar")');assert.equal(state.mode,'calendar');
permission=false;run('Growth.reset();render()');assert.match(html(),/권한 설정/);
assert.doesNotMatch(html(),/YouTube/);
console.log('PASS: loaded UI scripts, daily review, goal, timer restart, classification, weekly panels, legacy report, permission off');
