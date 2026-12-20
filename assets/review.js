'use strict';
// All ranges are half-open. Device usage and explicitly timed activities are separate measures.
const Review = (() => {
 const M=60000,H=60*M;
 const names={study:'주식 공부',learn:'학습',exercise:'운동',create:'창작',game:'게임',video:'오락',life:'생활',work:'근무',rest:'휴식',other:'미분류'};
 const codes=Object.keys(names), focus=['study','learn','exercise','create'];
 const valid=c=>codes.includes(c);
 const span=x=>x&&Number.isSafeInteger(x.s)&&x.s>0&&Number.isSafeInteger(x.e)&&x.e>x.s&&valid(x.c);
 const day=Logic.day.bind(Logic),shift=Logic.shift.bind(Logic);
 function state(raw={}){
  const list=x=>Array.isArray(x)?x:[];
  const map=Object.create(null);
  for(const [key,val] of Object.entries(raw.map||{}))if(valid(val))map[key]=val;
  const goals=list(raw.goals).filter(g=>g&&Number.isSafeInteger(g.id)&&Number.isSafeInteger(g.from)&&
    (!g.until||Number.isSafeInteger(g.until))&&typeof g.title==='string'&&g.title.length<=60&&
    (g.c==='check'||valid(g.c))&&Number.isInteger(g.min)&&g.min>0&&g.min<=1440);
  return {version:1,mode:raw.mode==='calendar'?'calendar':'wake',map,
   logs:list(raw.logs).filter(span),goals,checks:list(raw.checks).filter(x=>typeof x==='string'&&/^\d+:\d+$/.test(x)),
   running:raw.running&&valid(raw.running.c)&&Number.isSafeInteger(raw.running.s)&&raw.running.s>0?raw.running:null};
 }
 function guess(pkg,label,category){
  const id=(pkg+' '+label).toLowerCase();
  if(category===0)return 'game';
  if(/youtube|유튜브|browser|chrome|브라우저|internet|firefox|네이버|chatgpt/.test(id))return 'other';
  if(/swing[ ._-]?lab|스윙랩/.test(id))return 'study';
  if(/capcut|naipocket|nai pocket|mvtool|mv tool|storyboard|lyricsnote|사건게임에디터/.test(id))return 'create';
  if(/duolingo|class101|inflearn|밀리의 서재|인프런|quizlet|anki(droid)?\b/.test(id))return 'learn';
  if(/samsung health|삼성 헬스|google fit|strava/.test(id))return 'life';
  if(/netflix|disneyplus|tving|넷플릭스|치지직|tiktok/.test(id))return 'video';
  if([4,6].includes(category)||/카카오톡|계산기|메시지|카메라|뱅크|페이/.test(id))return 'life';
  return 'other';
 }
 function schedule(work,a,b){
  let end=0,ms=0;
  for(let d=shift(day(a),-1);d<b;d=shift(d,1)){
   let w=work[(new Date(d).getDay()+6)%7];
   if(!w?.on)continue;
   const time=m=>{let t=new Date(d);t.setMinutes(m);return +t};
   let s=Math.max(a,time(w.start),end),e=Math.min(b,time(w.end+(w.end<w.start?1440:0)));
   if(s<e){ms+=e-s;end=e}
  }
  return ms;
 }
 // Split at every foreground change. A manual timer wins. Simultaneous apps count once.
 function count(runs,logs,start,end){
  const events=[],totals=Object.fromEntries(codes.map(c=>[c,0])),apps=new Map();
  function include(row,manual){
   const s=Math.max(row.s,start),e=Math.min(row.e,end);
   if(s>=e)return;
   const item={...row,manual};
   events.push([s,1,item],[e,0,item]);
  }
  runs.forEach(x=>include(x,false));logs.forEach(x=>include(x,true));
  events.sort((a,b)=>a[0]-b[0]||a[1]-b[1]);
  const phones=new Set(),timers=new Set();
  let last=start,phone=0,manual=0,first=0;
  const latest=set=>{let top;for(const x of set)if(!top||x.s>=top.s)top=x;return top};
  for(const [at,on,row] of events){
   if(at>last){
    let app=latest(phones),timer=latest(timers),primary=timer||app,ms=at-last;
    if(app){phone+=ms;apps.set(app.pkg,(apps.get(app.pkg)||0)+ms)}
    if(timer)manual+=ms;
    if(primary){totals[primary.c]+=ms;if(!first&&focus.includes(primary.c))first=last}
   }
   let set=row.manual?timers:phones;
   if(on)set.add(row);else set.delete(row);
   last=at;
  }
  return {totals,apps,phone,manual,first,focus:focus.reduce((n,c)=>n+totals[c],0)};
 }
 function build(raw,records,tasks,now=Date.now()){
  const st=raw.state,main=new Map(),sleep=new Map(),cache=new Map(),apps=new Map(),today=day(now);
  for(const r of records){
   if(r.state!=='confirmed'||r.end>now)continue;
   const k=day(r.end);
   sleep.set(k,(sleep.get(k)||0)+Logic.sleepMs(r));
   if(r.kind==='sleep'&&(!main.has(k)||Logic.sleepMs(r)>Logic.sleepMs(main.get(k))))main.set(k,r);
  }
  for(const row of raw.usage||[]){
   const runs=[];
   for(const [pkg,label,cat] of row.apps){
    if(!apps.has(pkg))apps.set(pkg,{pkg,label,auto:guess(pkg,label,cat),ms:0});
   }
   for(const [s,e,i] of row.runs){
    const pkg=row.apps[i][0],app=apps.get(pkg);
    app.ms+=e-s;
    runs.push({s,e,pkg,c:st.map[pkg]||app.auto});
   }
   cache.set(row.day,{runs,until:row.until});
  }
  const logs=st.logs.slice();
  if(st.running&&st.running.s<now)logs.push({...st.running,e:now});
  // Until another main sleep is confirmed, a late wake can carry into the next morning.
  const yesterday=shift(today,-1),last=main.get(yesterday);
  const carry=st.mode==='wake'&&!main.has(today)&&last&&now-last.end<24*H;
  const current=carry?yesterday:today;
  const rows=[];
  for(let n=0;n<30;n++){
   const d=shift(current,-n),next=shift(d,1),r=main.get(d),tomorrow=main.get(next);
   const wake=st.mode==='wake'&&!!r;
   const s=wake?r.end:d;
   let limit=next;
   if(st.mode==='wake'){
    if(tomorrow)limit=wake?tomorrow.start:Math.min(next,tomorrow.start);
    else if(d===current&&wake)limit=Math.max(next,now+1);
   }
   const e=Math.max(s,Math.min(now,limit)),runs=[];
   let covered=e>s,seen=false;
   for(let k=day(s);k<e;k=shift(k,1)){
    const q=cache.get(k);
    if(q){runs.push(...q.runs);seen=true}
    if(!q||q.until+5*M<Math.min(e,shift(k,1)))covered=false;
   }
   const a=count(runs,logs,s,e),goals=st.goals.filter(g=>g.from<=d&&(!g.until||d<g.until)).map(g=>{
    let value=g.c==='check'?Number(st.checks.includes(g.id+':'+d)):a.totals[g.c]/M;
    return {...g,value,done:value>=g.min};
   });
   const done=goals.filter(g=>g.done).length,work=schedule(raw.work||[],s,limit);
   const uncertain=goals.some(g=>!g.done&&g.c!=='check'&&!covered&&!a.manual);
   // Compare a day in progress with the same elapsed portion of prior days.
   let comparable=null;
   if(n>0&&n<=7&&covered&&rows[0].covered){
    const elapsed=rows[0].e-rows[0].s;
    if(e-s>=elapsed){
     const sample=count(runs,logs,s,s+elapsed);
     comparable={phone:sample.phone,focus:sample.focus};
    }
   }
   const complete=tasks.filter(t=>t.state==='done'&&s<=t.finished&&t.finished<e);
   rows.push({...a,d,s,e,wake,work,goals,done,covered,seen,comparable,complete,current:n===0,sleep:sleep.get(d)??null,
    wakeDelay:wake&&a.first?a.first-s:null,rate:goals.length&&!uncertain?done/goals.length:null});
  }
  return {current,rows,apps:[...apps.values()].sort((a,b)=>b.ms-a.ms)};
 }
 function avg(rows,key){
  const values=rows.map(r=>r[key]).filter(Number.isFinite);
  return values.length?values.reduce((n,v)=>n+v,0)/values.length:null;
 }
 function corr(rows,key,other){
  const pairs=rows.filter(r=>Number.isFinite(r[key])&&Number.isFinite(r[other]));
  let n=pairs.length,x=avg(pairs,key),y=avg(pairs,other),xx=0,yy=0,xy=0;
  for(const p of pairs){
   const a=p[key]-x,b=p[other]-y; xx+=a*a;yy+=b*b;xy+=a*b;
  }
  return {n,r:n>=7&&xx>0&&yy>0?Math.max(-1,Math.min(1,xy/Math.sqrt(xx*yy))):null};
 }
 return {M,H,names,codes,focus,state,guess,build,count,avg,corr,schedule};
})();
if(typeof module!=='undefined')module.exports=Review;
