const {chromium}=require('playwright'),assert=require('node:assert/strict'),path=require('node:path');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME_PATH||undefined,args:['--no-sandbox']});
 try{
 for(const [width,height] of [[320,568],[412,844],[740,320]]){
  const p=await browser.newPage({viewport:{width,height}}),errors=[];
  p.on('pageerror',e=>errors.push(e.message));
  await p.addInitScript(()=>{
   const d=new Date();d.setHours(0,0,0,0);
   let state={mode:'calendar',goals:['걷기 <test>','복기','기타'].map((title,i)=>({id:i+1,min:1,c:'check',from:+d,title}))};
   window.wallet={ok:true,ids:[],passes:0,last:0,left:0,connected:true};
   window.opened=0;
   window.Native={
    reviewData:()=>JSON.stringify({ok:true,permission:true,state,usage:[],work:[]}),
    saveReview(s){state=JSON.parse(s);return '{"ok":true}'},
    dayReport:()=>JSON.stringify({ok:true,tasks:[],apps:[]}),
    refresh:()=>JSON.stringify({ok:true,records:[],permission:true,minimum:300,timer:0}),
    tasks:()=>JSON.stringify({ok:true,open:[],finished:[],today:0,now:Date.now()}),
    eatsReward(action,s){
     const obj=JSON.parse(s);wallet.earned=0;
     if(action==='set')wallet.ids=obj.ids;
     if(action==='sync'&&wallet.ids.length&&wallet.last!==obj.day&&wallet.ids.every(x=>obj.rows.at(-1).done.includes(x))){
      wallet.last=obj.day;wallet.passes++;wallet.earned=1;
     }
     if(action==='use'&&wallet.passes&&!wallet.left){wallet.passes--;wallet.left=7200000}
     return JSON.stringify(wallet);
    },openEats(){window.opened++}
   };
  });
  await p.goto('file://'+path.resolve(__dirname,'../assets/index.html'));
  p.setDefaultTimeout(3500);
  assert.equal(await p.locator('.eats').count(),0);
  await p.evaluate(()=>startApp('report'));
  const fit=async()=>assert.ok(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth&&document.documentElement.scrollHeight<=innerHeight&&
    (!document.querySelector('dialog').open||document.querySelector('dialog').scrollHeight<=document.querySelector('dialog').clientHeight+1)));
  const click=s=>p.getByRole('button',{name:s,exact:true}).click();
  await p.waitForTimeout(150);
  await click('목표 선택');await fit();await click('선택 저장');
  assert.match(await p.locator('#grError').innerText(),/한 개/);
  await p.locator('.eats-pick').nth(0).click();await p.locator('.eats-pick').nth(1).click();await click('선택 저장');
  assert.deepEqual(await p.evaluate(()=>wallet.ids),[1,2]);
  const check=()=>p.getByRole('button',{name:'체크',exact:true}).first().click();
  await check();assert.match(await p.locator('.eats').innerText(),/1\/2/);
  await check();await fit();assert.match(await p.locator('.eats').innerText(),/오늘 1장/);
  await click('이용권 사용');await fit();await p.locator('#modal button').first().click();
  assert.equal(await p.evaluate(()=>wallet.passes),1);
  await click('이용권 사용');await click('2시간 시작 · 쿠팡이츠 열기');
  assert.equal(await p.evaluate(()=>opened),1);
  assert.equal(await p.evaluate(()=>wallet.passes),0);
  assert.match(await p.locator('#eatsClock').innerText(),/남음/);
  await fit();assert.deepEqual(errors,[]);
  await p.close();
 }
 console.log('PASS: reward selection, progress, unselected goal, confirmation, countdown and 3 layouts');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
