const {chromium}=require('playwright');
const assert=require('node:assert/strict'),path=require('node:path');
(async()=>{
 const browser=await chromium.launch({headless:true,args:['--no-sandbox']});
 for (const [width,height] of [[320,568],[393,825],[412,440],[740,320]]){
  const page=await browser.newPage({viewport:{width,height}}),errors=[];
  page.on('pageerror',e=>errors.push(e.message));
  await page.addInitScript(()=>{
   window.items=[['com.blizzard.wtcg.hearthstone','하스스톤'],['com.coupang.mobile.eats','쿠팡이츠'],['com.navercorp.game.android.community','치지직']];
   window.approvals=[];
   window.Block={
    installed(){installedReady([...items,['org.music','뮤직'],['org.other','다른 앱']])},
    parse(s){return s.match(/^https:\/\/play\.google\.com\/store\/apps\/details\?id=([\w.]+)/)?.[1]||''},
    propose(...args){approvals.push(args)},lookup(s){lookupDone(this.parse(s),'음악 방송')},
   };
  });
  await page.goto('file://'+path.resolve(__dirname,'../assets/block.html'));
  const fit=async()=>assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth&&document.documentElement.scrollHeight<=innerHeight&&document.querySelector('main').scrollWidth<=document.querySelector('main').clientWidth),true);
  await page.evaluate(()=>{start(null);statusChanged(true,items)});
  assert.equal(await page.locator('#saved .entry').count(),3);
  assert.equal(await page.locator('#saved button').count(),0);
  await fit();
  if(width===393)await page.screenshot({path:'output/block-list.png'});
  await page.locator('nav button').nth(1).click();
  assert.equal(await page.locator('#apps button').count(),2);
  await page.fill('#search','뮤직');
  await page.locator('#apps button').click();
  assert.deepEqual(await page.evaluate(()=>approvals),[['org.music','뮤직','']]);
  await fit();
  const link='https://play.google.com/store/apps/details?id=org.live';
  await page.evaluate(s=>start(s),link);
  assert.equal(await page.evaluate(()=>approvals.length),1);
  assert.equal(await page.locator('#confirm').isDisabled(),true);
  await page.click('#lookup');await fit();
  if(width===320)await page.screenshot({path:'output/block-link.png'});
  await page.click('#confirm');
  assert.deepEqual(await page.evaluate(()=>approvals[1]),['org.live','음악 방송',link]);
  await page.evaluate(()=>{items.push(['org.live','음악 방송']);statusChanged(false,items);added('음악 방송')});
  assert.equal(await page.locator('#saved .entry').count(),4);
  assert.equal(await page.locator('#state').textContent(),'꺼짐');
  await page.evaluate(()=>showTab(2));
  await page.fill('#link',link);await page.fill('#name','다른 이름');
  assert.equal(await page.locator('#confirm').isDisabled(),true);
  await page.fill('#link','https://invalid.test');
  assert.equal(await page.locator('#lookup').isDisabled(),true);
  assert.deepEqual(errors,[]);await page.close();
 }
 await browser.close();console.log('PASS: 4 block layouts, search, share, manual/lookup, confirmation, no removal, duplicates, invalid URL');
})().catch(e=>{console.error(e);process.exit(1)});
