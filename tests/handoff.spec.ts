import {test,expect} from '@playwright/test';
const items=[{id:'one',name:'Test kanal',kind:'live',url:'http://127.0.0.1:5176/sample/sintel.mp4',category:'Test',categoryId:'1'}];
for(const size of [{width:390,height:844},{width:800,height:480}]){
 test(`Phone selection forwards metadata ${size.width}`,async({page})=>{
  await page.setViewportSize(size);
  await page.addInitScript(({items})=>{
   (window as any).calls=[];(window as any).KareDevice={isAndroidAutoActive:()=>true,prepareMedia:(json:string)=>(window as any).calls.push(['prepare',JSON.parse(json)]),loadMedia:()=>{},loadMediaRequest:(...args:any[])=>(window as any).calls.push(['load',args]),stopMedia:()=>{},getMediaState:()=>JSON.stringify({ready:0}),getState:()=>JSON.stringify({brightness:1,volume:1}),systemDarkTheme:()=>false};
   const r=indexedDB.open('kare-app',1);r.onupgradeneeded=()=>r.result.createObjectStore('workspace');r.onsuccess=()=>{const tx=r.result.transaction('workspace','readwrite');tx.objectStore('workspace').put({items,source:null,form:{name:'',address:'',username:'',password:''},savedAt:0},'active');};
  },{items});
  await page.goto('/iptv.html');await expect(page.locator('h1')).toHaveText('BMW IPTV');await expect(page.locator('.home button')).toHaveCount(4);
  await page.getByRole('button',{name:'Canlı Yayın',exact:true}).click();await page.getByRole('button',{name:'Test kanal'}).click();
  await expect(page.locator('.player.remote')).toBeVisible();
  await expect.poll(()=>page.evaluate(()=>(window as any).calls)).toContainEqual(['prepare',items[0]]);
  const calls=await page.evaluate(()=>(window as any).calls);expect(calls.map((c:any)=>c[0])).toEqual(['prepare','load']);
 });
}
test('Car consumes pending selection and switches cleanly to YouTube',async({page})=>{
 await page.addInitScript(({item})=>{
  (window as any).__BMW_PENDING_MEDIA__={...item,__handoffId:'test-handoff'};
  (window as any).calls=[];(window as any).KareDevice={isAndroidAutoActive:()=>true,prepareMedia:()=>{},loadMedia:()=>{},loadMediaRequest:()=>{},stopMedia:()=>(window as any).calls.push('stop'),getMediaState:()=>JSON.stringify({ready:0}),openYouTube:(url:string)=>(window as any).calls.push(url),getState:()=>JSON.stringify({brightness:1,volume:1}),systemDarkTheme:()=>false};
 },{item:items[0]});
 await page.goto('/iptv.html?car=1');await expect(page.locator('.player h2')).toHaveText('Test kanal');await expect(page.locator('.player')).not.toHaveClass(/remote/);
 await page.evaluate(()=>{(window as any).__BMW_PENDING_YOUTUBE__='https://m.youtube.com/watch?v=test';window.dispatchEvent(new Event('bmw:remote-youtube'));});
 await expect(page.locator('.player')).toHaveCount(0);
 await expect.poll(()=>page.evaluate(()=>(window as any).calls)).toEqual(['stop','https://m.youtube.com/watch?v=test']);
});
