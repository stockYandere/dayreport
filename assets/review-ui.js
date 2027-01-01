'use strict';
const Growth=(()=>{
 const R=Review,M=R.M,H=R.H;
 const tabs=['복기','활동','주간','기록'];
 const pretty=ms=>ms==null?'—':ms>0&&ms<M?'1분 미만':Logic.duration(ms).replace('시간 0분','시간');
 const pct=v=>v==null?'—':Math.round(v*100)+'%';
 const date=t=>{let d=new Date(t);return (d.getMonth()+1)+'/'+d.getDate()};
 const time=t=>String(new Date(t).getHours()).padStart(2,'0')+':'+String(new Date(t).getMinutes()).padStart(2,'0');
 const clock=(t,base)=> (Logic.day(t)!==base?date(t)+' ':'')+time(t);
 const delta=v=>Math.abs(v)<M?'비슷함':pretty(Math.abs(v))+(v>0?' 증가':' 감소');
 const supported=()=>typeof window.Native?.reviewData==='function';
 let raw=null,model=null,view=0,offset=0,week=0;
 function read(){
  const v=call('reviewData');
  if(!v?.ok)return false;
  raw={...v,state:R.state(v.state)}; model=null; return true;
 }
 function reset(){if(!$('#modal').open)raw=model=null}
 function enter(){view=0;offset=0;week=0;reset()}
 function commit(change){
  const next=JSON.parse(JSON.stringify(raw.state));
  change(next);
  const result=call('saveReview',JSON.stringify(next));
  if(!result?.ok){toast(result?.message||'저장하지 못했어.');return false}
  raw.state=R.state(next);model=null;
  if($('#modal').open)closeModal();
  render();return true;
 }
 function nav(){
  return tabs.map((label,i)=>`<button class="${view===i?'active':''}" onclick="Growth.go(${i})">${label}</button>`).join('');
 }
 function go(i){
  if(i===3&&model)reportDay=model.rows[offset].d;
  view=i;week=0;render();
 }
 function move(n){
  if(view===2)week=Math.min(3,Math.max(0,week+n));
  else offset=Math.min(29,Math.max(0,offset+n));
  render();
 }
 function block(title,body,action=''){
  return `<section class="gr-box"><div class="row between"><b>${title}</b>${action}</div>${body}</section>`;
 }
 function button(title,action,cls=''){
  return `<button class="small ${cls}" onclick="Growth.${action}">${title}</button>`;
 }
 let reward=null,expires=0;
 const epochDay=t=>Date.parse(Logic.key(t)+'T00:00:00Z')/86400000;
 function rewards(action,params={}){
  return call('eatsReward',action,JSON.stringify({day:epochDay(model.current),...params}));
 }
 function syncReward(){
  // Initial render happens before sleep records arrive. Wait for the wake-day boundary.
  if(typeof window.Native?.eatsReward!=='function'||!data.ok||busy)return;
  const rows=model.rows.map(r=>({d:epochDay(r.d),done:r.goals.filter(g=>g.done).map(g=>g.id)})).reverse();
  reward=rewards('sync',{rows});
  if(!reward?.ok)return;
  expires=Date.now()+reward.left;
  if(reward.earned)toast('쿠팡이츠 이용권 '+reward.earned+'장 적립!');
 }
 function rewardCard(){
  if(!reward)return '';
  if(!reward.ok)return '<p class="gr-warn">이용권을 확인하지 못했어. 새로고침해 줘.</p>';
  const ids=reward.ids,goals=model.rows[0].goals.filter(g=>ids.includes(g.id));
  const done=goals.filter(g=>g.done).length,paid=reward.last===epochDay(model.current);
  const hint=!ids.length?'목표를 모두 달성한 날마다 2시간 이용권 1장':
   goals.length!==ids.length?'종료한 목표가 있어. 보상 목표를 다시 골라 줘.':
   paid?'오늘 1장 적립 완료':'오늘 '+done+'/'+ids.length+' · '+(ids.length-done)+'개 남음';
  const clock=reward.left>0?'<span id="eatsClock" class="gr-good">'+remaining()+'</span>':'';
  const use=reward.left>0?button('열기','openEats()','marked'):
   reward.passes?button(reward.connected?'이용권 사용':'차단 켜기','redeem()','marked'):'';
  const action=button(ids.length?'목표 변경':'목표 선택','pickReward()');
  return '<section class="gr-box eats"><div class="row between"><b>쿠팡이츠 이용권 · '+reward.passes+'장</b>'+action+'</div>'+
   '<div class="row between"><span>'+hint+(clock?'<br>'+clock:'')+'</span>'+use+'</div></section>';
 }
 function remaining(){
  const sec=Math.max(0,Math.ceil((expires-Date.now())/1000));
  return Math.floor(sec/3600)+':'+String(Math.floor(sec/60)%60).padStart(2,'0')+':'+String(sec%60).padStart(2,'0')+' 남음';
 }
 setInterval(()=>{
  if(document.hidden||tab!=='report'||!reward?.ok)return;
  if(raw?.state.running && reward.ids.length && !$('#modal').open && $('#grClock') &&
     model && Date.now()-model.rows[0].e>=15000 && reward.last!==epochDay(model.current)){
   const scroll=$('.gr-scroll')?.scrollTop||0;
   render();
   if($('.gr-scroll'))$('.gr-scroll').scrollTop=scroll;
  }
  if(!reward?.left||!$('#eatsClock'))return;
  if(Date.now()>=expires){if(!$('#modal').open)render();return}
  $('#eatsClock').textContent=remaining();
 },1000);
 function pickReward(){
  const list=model.rows[0].goals;
  dialog('쿠팡이츠 보상 목표',
   '<p>고른 목표를 모두 달성하면 하루 한 번 2시간 이용권이 쌓여. 사용할 때만 차단이 풀려.</p>'+
   (list.length?list.map(g=>`<label class="eats-pick"><input type="checkbox" value="${g.id}" ${reward.ids.includes(g.id)?'checked':''}><span>${esc(g.title)}${g.c==='check'?'':' · '+g.min+'분'}</span></label>`).join('')+
    '<p class="muted">오늘부터 적용돼. 이미 받은 이용권은 유지돼.</p>'+button('선택 저장','saveReward()','primary'):
    '<p class="muted">아직 목표가 없어. 최소 목표를 추가한 뒤 골라 줘.</p>'+button('목표 추가','goals()','primary')));
 }
 function saveReward(){
  const ids=Array.from(document.querySelectorAll('.eats-pick input:checked'),el=>Number(el.value));
  if(!ids.length)return fail('목표를 한 개 이상 골라 줘.');
  const result=rewards('set',{ids});
  if(!result?.ok)return fail(result?.message||'목표를 저장하지 못했어.');
  closeModal();render();
 }
 function redeem(){
  if(!reward.connected){call('openBlockSettings');return}
  dialog('이용권 1장을 쓸까?',
   '<p>지금부터 2시간 동안 쿠팡이츠만 설치하고 열 수 있어. 주문 횟수와 금액은 제한되지 않아.</p>'+
   '<p class="muted">설치 시간도 포함돼. 앱을 닫아도 시간은 계속 흘러.</p>'+
   button('2시간 시작 · 쿠팡이츠 열기','startReward()','primary'));
 }
 function startReward(){
  const r=rewards('use');
  if(!r?.ok)return fail(r?.message||'이용권을 사용하지 못했어.');
  closeModal();render();openEats();
 }
 function openEats(){call('openEats')}
 function report(r){
  const prior=model.rows.slice(offset+1,offset+8),base=r.current?prior.map(x=>x.comparable).filter(Boolean):prior.filter(x=>x.covered);
  const normal=R.avg(base,'phone'),usual=R.avg(base,'focus');
  const missed=r.goals.find(g=>!g.done);
  const ranked=[...r.apps].sort((a,b)=>b[1]-a[1]);
  const top=ranked[0],topName=top?model.apps.find(x=>x.pkg===top[0])?.label:'';
  const lines=[];
  if(r.focus>0)lines.push('공부·운동·창작에 '+pretty(r.focus)+' 썼어.'+(r.wakeDelay!=null?' 기상 '+(r.wakeDelay<M?'직후':pretty(r.wakeDelay)+' 뒤')+'에 시작했어.':''));
  if(r.complete.length)lines.push('완료한 일 '+r.complete.length+'개 · '+r.complete[0].title);
  if(r.done)lines.push('목표 '+r.goals.length+'개 중 '+r.done+'개를 달성했어.');
  if(top)lines.push('가장 오래 쓴 앱은 '+topName+'('+pretty(top[1])+')이야.');
  const compare=[];
  if(base.length>=2&&r.covered){
   compare.push('최근 '+base.length+'일 평균'+(r.current?'(같은 경과 시간)':'')+' 대비 휴대폰 '+delta(r.phone-normal)+' · 공부·운동·창작 '+delta(r.focus-usual));
   if(r.focus-usual>=5*M&&r.done===r.goals.length&&r.done>0)
    lines.unshift('평소보다 활동 시간을 늘리고 목표도 모두 마쳤어.');
   if(usual-r.focus>=5*M&&r.phone-normal>=15*M)compare.push('휴대폰 사용은 늘고 공부·운동·창작 시간은 줄었어.');
  }else compare.push('시간을 비교할 수 있는 지난 기록이 2일 이상 쌓이면 변화를 보여줄게.');
  const comparableGoals=prior.filter(x=>x.rate!=null);
  if(!r.current&&r.rate!=null&&comparableGoals.length>=2)
   compare.push('이전 '+comparableGoals.length+'일 평균 달성률 '+pct(R.avg(comparableGoals,'rate'))+' · 이 날 '+pct(r.rate));
  if(r.totals.other>=30*M)compare.push('미분류 '+pretty(r.totals.other)+'은 공부나 오락으로 평가하지 않았어.');
  if(missed&&missed.c!=='check'&&(r.covered||r.manual))compare.push(missed.title+' 목표까지 '+Math.ceil(missed.min-missed.value)+'분 남았어.');
  const biggest=R.focus.slice().sort((a,b)=>r.totals[b]-r.totals[a])[0];
  let tip=missed?(missed.c==='check'?'‘'+missed.title+'’부터 한 번 해보자.':R.names[missed.c]+' 타이머를 '+Math.min(5,Math.max(1,Math.ceil(missed.min-missed.value)))+'분만 켜 보자.'):
    r.done?'달성한 목표 ‘'+r.goals[0].title+'’을 다음에도 이어가자.':
    r.totals.game+r.totals.video>r.focus?'첫 오락 앱을 열기 전에 차트 한 장만 복기해 보자.':
    r.focus?R.names[biggest]+' 5분을 다음 최소 목표로 정해 보자.':'최소 목표를 하나 정해 보자. 예를 들면 차트 한 장 복기.';
  const list=xs=>xs.map(x=>`<p>${esc(x)}</p>`).join('');
  return `<div class="gr-stats">${[['목표 달성',pct(r.rate)],['휴대폰',r.seen?pretty(r.phone):'—'],['수면',pretty(r.sleep)]].map(([a,b])=>`<div>${a}<strong>${b}</strong></div>`).join('')}</div>`+
   (r.current?rewardCard():'')+block('자동 복기',list(lines.length?lines:['아직 평가할 활동이 없어. 기록이 쌓이면 여기에 정리할게.'])+
   `<div class="muted gr-base">${list(compare)}</div><div class="gr-tip"><b>${r.current?'다음 행동':'다음에 해볼 일'}</b> ${esc(tip)}</div>`,
   `<small>${r.current?'진행 중':'기록 기준'}</small>`)+goalList(r)+breakdown(r);
 }
 function goalList(r){
  let rows=r.goals.map(g=>{
   let status=g.c==='check'?(g.done?'완료':'체크'):Math.floor(g.value)+' / '+g.min+'분';
   return `<div class="gr-goal"><span>${esc(g.title)}${r.current&&reward?.ids?.includes(g.id)?'<small class="gr-good">쿠팡이츠 목표</small>':''}</span>${g.c==='check'?button(status,'check('+g.id+')',g.done?'marked':''):`<b class="${g.done?'gr-good':''}">${g.done?'✓ ':''}${status}</b>`}</div>`;
  }).join('');
  return block('최소 목표'+(r.goals.length?' · '+r.done+'/'+r.goals.length:''),rows||'<p class="muted">매일 체크할 일이나 활동별 최소 시간을 등록해.</p>',button('목표 관리','goals()'));
 }
 function breakdown(r){
  let bars=R.codes.filter(c=>r.totals[c]>0).sort((a,b)=>r.totals[b]-r.totals[a]);
  return block('활동별 시간',bars.map(c=>`<div class="gr-bar"><span>${R.names[c]}</span><i><i style="width:${r.totals[c]/r.totals[bars[0]]*100}%;background:${R.focus.includes(c)?'var(--nap)':c==='other'?'#8996ac':'var(--sleep)'}"></i></i><b>${pretty(r.totals[c])}</b></div>`).join('')+
    '<p class="muted">직접 기록을 우선하고 겹친 시간은 한 번만 계산해. 휴대폰 합계는 별도야.</p>',button('앱 분류','apps()'));
 }
 function activities(r){
  const active=raw.state.running;
  const buttons=R.codes.filter(c=>c!=='other').map(c=>button(R.names[c],`start('${c}')`)).join('');
  const logs=raw.state.logs.map((l,i)=>({...l,i})).filter(l=>l.s<r.e&&l.e>r.s).sort((a,b)=>b.s-a.s);
  const timer=active?`<div class="row between gr-timer"><span>${R.names[active.c]} · <b id="grClock">${elapsed(active.s)}</b></span>${button('기록 종료','stop()','primary')}</div>`:`<div class="gr-grid">${buttons}</div>`;
  return block('지금 활동',timer,button('직접 입력','edit(-1)'))+
   block('직접 기록 · '+pretty(r.manual),logs.map(l=>`<div class="gr-goal"><span>${R.names[l.c]} · ${clock(l.s,r.d)} – ${clock(l.e,r.d)}</span>${button('수정','edit('+l.i+')')}</div>`).join('')||'<p class="muted">활동을 누르면 타이머가 시작돼. 앱을 닫아도 유지돼.</p>')+breakdown(r);
 }
 function elapsed(s){
  let sec=Math.max(0,Math.floor((Date.now()-s)/1000));
  return [Math.floor(sec/3600),Math.floor(sec/60)%60,sec%60].map(x=>String(x).padStart(2,'0')).join(':');
 }
 setInterval(()=>{const t=$('#grClock');if(t&&raw?.state.running)t.textContent=elapsed(raw.state.running.s)},1000);
 function weekly(){
  let idx=1+7*week,all=model.rows.slice(idx,idx+7),prev=model.rows.slice(idx+7,idx+14);
  const good=all.filter(r=>r.covered),old=prev.filter(r=>r.covered);
  let comparison='';
  for(const [key,label] of [['focus','공부·운동·창작'],['phone','휴대폰'],['game','게임'],['sleep','수면'],['rate','목표 달성률']]){
   const usage=!['sleep','rate'].includes(key);
   const metric=rows=>rows.map(r=>key==='game'?r.totals.game:r[key]).filter(Number.isFinite);
   let a=metric(usage?good:all),b=metric(usage?old:prev);
   let mean=arr=>arr.length?arr.reduce((i,j)=>i+j,0)/arr.length:null;
   let x=mean(a),y=mean(b),fmt=key==='rate'?pct:pretty;
   let change=x==null||y==null?'—':key==='rate'?((x>y?'+':'')+Math.round(100*(x-y))+'%p'):delta(x-y);
   comparison+=`<tr><td>${label}</td><td>${fmt(x)}<small>${a.length}일</small></td><td>${fmt(y)}<small>${b.length}일</small></td><td>${change}</td></tr>`;
  }
  const group=work=>{
   const subset=all.filter(r=>!!r.work===work),known=subset.filter(r=>r.covered);
   return `<tr><td>${work?'근무일':'휴무일'} ${subset.length}일</td><td>${pretty(R.avg(known,'focus'))}<small>${known.length}일</small></td><td>${pretty(R.avg(subset,'sleep'))}</td><td>${pct(R.avg(subset,'rate'))}</td></tr>`;
  };
  let pattern=model.rows.slice(1,29);
  const relation=(a,b,label,rows)=>{
   let {r,n}=R.corr(rows,a,b);
   return `<div class="gr-goal"><span>${label}<small>${n}일</small></span><b>${r==null?(n<7?'7일 필요':'변화 부족'):'r = '+r.toFixed(2)}</b></div>`;
  };
  return block('하루 평균 · 완료된 7일',`<table><thead><tr><th>항목</th><th>선택 주</th><th>직전 주</th><th>변화</th></tr></thead><tbody>${comparison}</tbody></table>
   <p class="muted">기록이 있는 날만 계산해. 휴대폰 자료가 빠진 날은 활동 비교에서도 제외해.</p>`)+
   block('근무일과 휴무일',`<table><tr><th>일정</th><th>공부 등</th><th>수면</th><th>달성률</th></tr>${group(true)}${group(false)}</table><p class="muted">현재 근무 일정과 겹치는 날을 근무일로 계산해. 공부 등은 공부·운동·창작 합계야.</p>`,button('근무 설정','work()'))+
   block('생활 패턴 · 최근 28일',relation('sleep','rate','수면 ↔ 목표 달성률',pattern)+relation('sleep','focus','수면 ↔ 공부·운동·창작',pattern.filter(r=>r.covered))+relation('phone','rate','휴대폰 ↔ 목표 달성률',pattern.filter(r=>r.covered))+
   '<p class="muted">상관계수 r이 +1에 가까우면 함께 늘고, −1에 가까우면 반대로 움직였어. 0 근처는 뚜렷한 직선 관계가 없어. 원인을 알려주는 수치는 아니야.</p>');
 }
 function renderPage(){
  if(view===3||!supported())return renderReport();
  if(!raw&&!read())return html('<p>분석 자료를 읽지 못했어. 새로고침해 줘.</p>');
  model=R.build(raw,data.records,taskData.finished||[]);
  syncReward();
  const r=model.rows[offset],weeklyView=view===2;
  const index=weeklyView?week:offset,first=1+week*7;
  const title=weeklyView?date(model.rows[first+6].d)+' – '+date(model.rows[first].d):dateLabel(r.d);
  const stamp=weeklyView?'완료된 날 기준':(r.wake?'기상':raw.state.mode==='wake'?'기상 기록 없음 · 자정':'자정')+' '+time(r.s)+' – '+clock(r.e,r.d)+' · '+(r.work?'근무일':'휴무일');
  const warning=!raw.permission?'사용정보 접근을 허용하면 앱 사용도 분석해.':!r.seen?'이 날의 앱 사용 자료가 없어.':!r.covered?'일부 시간의 자료가 없어. 확인한 구간만 표시해.':'';
  html(`<div class="row between gr-nav"><div class="row"><button class="small" onclick="Growth.move(1)" ${index===(weeklyView?3:29)?'disabled':''} aria-label="이전">‹</button><b>${title}</b><button class="small" onclick="Growth.move(-1)" ${!index?'disabled':''} aria-label="다음">›</button></div>${button('하루 기준','mode()')}</div>
   <div class="muted gr-stamp">${stamp}</div>
   <div class="gr-scroll">${!weeklyView&&warning?`<p class="gr-warn">${warning} ${!raw.permission?'<button class="small" onclick="call(\'permission\')">권한 설정</button>':''}</p>`:''}
   ${view===0?(raw.state.running?`<div class="row between gr-timer"><span>${R.names[raw.state.running.c]} · <b id="grClock">${elapsed(raw.state.running.s)}</b></span>${button('기록 종료','stop()')}</div>`:'')+report(r):view===1?activities(r):weekly()}</div>`);
 }
 function dialog(title,body){
  if($('#modal').open)closeModal();
  modal(`<div class="row between"><h2>${title}</h2><button class="small" onclick="closeModal()">닫기</button></div><div class="gr-form">${body}<p class="gr-warn" id="grError"></p></div>`);
 }
 function fail(msg){$('#grError').textContent=msg}
 function options(current,all=false){
  return R.codes.filter(c=>all||c!=='other').map(c=>`<option value="${c}" ${current===c?'selected':''}>${R.names[c]}</option>`).join('');
 }
 function start(c){
  if(raw.state.running||!R.codes.includes(c))return;
  offset=0;commit(s=>s.running={s:Date.now(),c});
 }
 function stop(){
  const t=raw.state.running,now=Date.now();if(!t)return;
  if(now-t.s>12*H||now<=t.s)return edit(-2);
  if(commit(s=>{s.logs.push({...s.running,e:now});s.running=null}))toast(R.names[t.c]+' '+pretty(now-t.s)+' 기록 완료');
 }
 function edit(i){
  const r=model.rows[offset],end=Math.min(Date.now(),r.e);
  const x=i===-2?{...raw.state.running,e:Date.now()}:raw.state.logs[i]||{s:Math.max(r.s,end-15*M),e:end,c:'study'};
  dialog(i===-2?'타이머 시간 확인':'활동 기록',`<label>활동<select id="grType">${options(x.c)}</select></label>
   <label>시작<input type="datetime-local" id="grStart" value="${Logic.input(x.s)}"></label>
   <label>종료<input type="datetime-local" id="grEnd" value="${Logic.input(x.e)}"></label>
   <div class="row">${i!==-1?button(i===-2?'타이머 취소':'삭제','removeLog('+i+')'):''}${button('저장','saveLog('+i+')','primary grow')}</div>`);
 }
 function saveLog(i){
  const x={s:+new Date($('#grStart').value),e:+new Date($('#grEnd').value),c:$('#grType').value};
  if(!Logic.validate(x.s,x.e,Date.now())||x.e>Date.now())return fail('시작부터 종료까지 24시간 이내로 과거 시각을 입력해 줘.');
  if(raw.state.logs.some((l,n)=>n!==i&&x.s<l.e&&l.s<x.e)||(i!==-2&&raw.state.running&&x.e>raw.state.running.s))return fail('다른 직접 기록이나 타이머와 시간이 겹쳐.');
  commit(s=>{if(i===-2)s.running=null;if(i<0)s.logs.push(x);else s.logs[i]=x});
 }
 function removeLog(i){dialog('활동을 지울까?',button('지우기','confirmLog('+i+')','primary'))}
 function confirmLog(i){commit(s=>{if(i===-2)s.running=null;else s.logs.splice(i,1)})}
 function check(id){
  const key=id+':'+model.rows[offset].d;
  commit(s=>{if(s.checks.includes(key))s.checks=s.checks.filter(k=>k!==key);else s.checks.push(key)});
 }
 function goals(){
  let list=model.rows[0].goals;
  dialog('매일 최소 목표',list.map(g=>`<div class="gr-goal"><span>${esc(g.title)}${g.c!=='check'?' · '+g.min+'분':''}</span>${button('종료','endGoal('+g.id+')')}</div>`).join('')+
   `<p class="muted">추가·종료는 현재 하루부터 적용돼. 지난 기록은 유지돼.</p>
   <label>달성 기준<select id="grGoalType" onchange="document.getElementById('grMinutes').hidden=this.value==='check'"><option value="check">직접 체크</option>${options('')}</select></label>
   <label>목표 이름<input id="grTitle" maxlength="50" placeholder="예) 차트 한 장 복기"></label>
   <div id="grMinutes" hidden><label>최소 시간(분)<input type="number" id="grMin" value="5" min="1" max="1440"></label></div>
   ${button('목표 추가','addGoal()','primary')}`);
 }
 function addGoal(){
  const c=$('#grGoalType').value,min=c==='check'?1:Number($('#grMin').value);
  let title=$('#grTitle').value.trim()||R.names[c];
  if(!title||!Number.isInteger(min)||min<1||min>1440)return fail('목표 이름과 1~1440분 사이의 정수를 확인해 줘.');
  if(model.rows[0].goals.some(g=>g.title===title))return fail('같은 이름의 목표가 있어.');
  offset=0;commit(s=>s.goals.push({id:Date.now(),from:model.current,c,min,title}));
 }
 function endGoal(id){commit(s=>{const g=s.goals.find(g=>g.id===id);if(g)g.until=model.current})}
 function apps(){
  dialog('앱 분류',`<p class="muted">최근 32일에 사용한 앱이야. 변경하면 지난 분석에도 적용돼. 앱 안에서 본 내용은 읽지 않아.</p>
   ${model.apps.map((a,i)=>`<label class="gr-map"><span>${esc(a.label)}<small>${pretty(a.ms)}</small></span><select id="grApp${i}"><option value="">자동 · ${R.names[a.auto]}</option>${options(raw.state.map[a.pkg],true)}</select></label>`).join('')||'<p>사용 기록이 없어.</p>'}`);
  $('#modalContent').insertAdjacentHTML('beforeend',button('분류 저장','saveApps()','primary'));
 }
 function saveApps(){
  commit(s=>model.apps.forEach((a,i)=>{let v=$('#grApp'+i).value;if(v)s.map[a.pkg]=v;else delete s.map[a.pkg]}));
 }
 function mode(){
  dialog('하루 기준',`<p class="muted">기상 기준은 가장 긴 확정 수면에서 깬 시각부터 다음 주된 수면 시작까지야. 수면이 없으면 자정 기준을 써. 시간대·기록·일기는 달력 날짜를 유지해.</p>
   ${['wake','calendar'].map(m=>button(m==='wake'?'기상 기준':'자정 기준',`setMode('${m}')`,raw.state.mode===m?'primary':'')).join('')}
   <p class="muted">실행 중인 타이머는 활동 탭에서 멈출 수 있어. 앱 분류는 직접 바꿀 수 있고 복기는 저장된 기록에서 다시 계산돼.</p>`);
 }
 function setMode(mode){offset=week=0;commit(s=>s.mode=mode)}
 function work(){workHours()}
 function swipe(n){if(view===3||!supported())return false;move(n);return true}
 return {pickReward,saveReward,redeem,startReward,openEats,supported,reset,enter,nav,go,move,renderPage,start,stop,edit,saveLog,removeLog,confirmLog,check,goals,addGoal,endGoal,apps,saveApps,mode,setMode,work,swipe};
})();
function reviewReady(){
 if($('#modal').open)return;
 Growth.reset();
 if(tab==='report'&&!busy)render();
}
