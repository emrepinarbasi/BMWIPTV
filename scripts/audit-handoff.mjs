import {execFileSync} from 'node:child_process';
import fs from 'node:fs/promises';
import http from 'node:http';
const adb=process.env.HOME+'/Library/Android/sdk/platform-tools/adb';
const sh=(...a)=>execFileSync(adb,['-s','emulator-5570',...a],{encoding:'utf8'}).trim();
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const bytes=await fs.readFile('/tmp/bmw-test-video.mp4');
const server=http.createServer((req,res)=>{
 const u=new URL(req.url,'http://127.0.0.1:18099');
 if(u.pathname==='/player_api.php'){
  const data={get_live_categories:[{category_id:'1',category_name:'Test'}],get_live_streams:[{stream_id:1,name:'Test kanal 1',category_id:'1'},{stream_id:2,name:'Test kanal 2',category_id:'1'}],get_vod_categories:[{category_id:'1',category_name:'Test'}],get_vod_streams:[{stream_id:3,name:'Test film',category_id:'1',container_extension:'mp4'}],get_series_categories:[{category_id:'1',category_name:'Test'}],get_series:[{series_id:4,name:'Test dizi',category_id:'1'}],get_series_info:{episodes:{1:[{id:5,title:'Test bölüm',container_extension:'mp4',episode_num:1}]}}};
  res.setHeader('Content-Type','application/json');res.end(JSON.stringify(data[u.searchParams.get('action')]||{user_info:{auth:1,status:'Active',allowed_output_formats:['ts']}}));
 }else{
  const range=req.headers.range?.match(/bytes=(\d+)-(\d*)/);let start=range?+range[1]:0,end=range&&range[2]?+range[2]:bytes.length-1;
  if(start>=bytes.length){res.writeHead(416);res.end();return;}
  res.writeHead(range?206:200,{'Content-Type':'video/mp4','Accept-Ranges':'bytes','Content-Length':end-start+1,...(range?{'Content-Range':`bytes ${start}-${end}/${bytes.length}`}:{})});res.end(bytes.subarray(start,end+1));
 }
});
await new Promise(r=>server.listen(18099,'127.0.0.1',r));sh('reverse','tcp:18099','tcp:18099');
const sockets=[];
async function page(match){
 let pid;for(let n=0;n<50;n++){try{pid=sh('shell','pidof','tr.emre.bmwiptv');if(pid)break;}catch{}await sleep(200);}if(!pid)throw Error('BMW process missing');sh('forward','tcp:9227','localabstract:webview_devtools_remote_'+pid);
 for(let n=0;n<60;n++){
 let pages;try{pages=await(await fetch('http://127.0.0.1:9227/json/list')).json();}catch{await sleep(250);continue;}const p=pages.find(p=>match(p.url));
 if(p){const ws=new WebSocket(p.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.onopen=r;ws.onerror=j;});sockets.push(ws);let id=0;const pending=new Map();
 ws.onmessage=e=>{const m=JSON.parse(e.data);if(m.id){const p=pending.get(m.id);pending.delete(m.id);m.error?p?.reject(Error(JSON.stringify(m.error))):p?.resolve(m.result);}};
 const send=(method,params={})=>new Promise((resolve,reject)=>{const key=++id;pending.set(key,{resolve,reject});setTimeout(()=>{if(pending.delete(key))reject(Error('CDP timeout'))},12000).unref();ws.send(JSON.stringify({id:key,method,params}));});
 return {send,eval:async expression=>{const r=await send('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(r.exceptionDetails)throw Error(JSON.stringify(r.exceptionDetails));return r.result.value;}};
 }await sleep(250);
 }throw Error('WebView missing');
}
async function wait(p,exp,ms=25000){const start=Date.now();while(Date.now()-start<ms){try{if(await p.eval(exp))return;}catch{}await sleep(250);}throw Error('Timeout: '+exp);}
const result={limits:'Android API 35 debug projection harness; no real Android Auto host/vehicle or Premium account tested.'};
try{
 sh('shell','am','force-stop','tr.emre.bmwiptv');sh('shell','am','start','-n','tr.emre.bmwiptv/.ProjectionHarnessActivity');
 const car=await page(u=>u.includes('car=1'));await wait(car,'document.readyState==="complete" && !!document.querySelector(".home")');
 sh('shell','am','start','-n','tr.emre.bmwiptv/.MainActivity');
 const phone=await page(u=>u==='http://127.0.0.1:5176/');await wait(phone,'document.readyState==="complete" && !!document.querySelector(".home")');
 result.carDetected=await phone.eval('KareDevice.isAndroidAutoActive()');console.log('phone/car ready');
 await phone.eval(`(async()=>{const r=await fetch('/api/connect',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({address:'http://127.0.0.1:18099',username:'fixture',password:'fixture',name:'Synthetic test'})});if(!r.ok)throw Error(await r.text());const d=await r.json();const db=await new Promise((resolve,reject)=>{const r=indexedDB.open('kare-app',1);r.onsuccess=()=>resolve(r.result);r.onerror=reject;});await new Promise((resolve,reject)=>{const tx=db.transaction('workspace','readwrite');tx.objectStore('workspace').put({items:d.items,source:{token:d.token,name:d.name},form:{name:'',address:'',username:'',password:''},savedAt:Date.now()},'active');tx.oncomplete=resolve;tx.onerror=reject;});db.close();location.reload();})()`);
 await wait(phone,'document.readyState==="complete" && !!document.querySelector(".home")');
 await phone.eval(`Array.from(document.querySelectorAll('.home button')).find(b=>b.textContent==='Canlı Yayın').click()`);
 await wait(phone,'document.querySelectorAll(".row").length===2');
 sh('shell','am','start','-f','0x20000','-n','tr.emre.bmwiptv/.ProjectionHarnessActivity');
 await phone.eval(`document.querySelector('.row').click()`);
 await wait(car,'JSON.parse(KareDevice.getMediaState()).ready===4',40000);
 const first=await car.eval('JSON.parse(KareDevice.getMediaState())');console.log('car media',first);
 await wait(car,`JSON.parse(KareDevice.getMediaState()).position>${first.position+1}`);
 result.videoHandoff=true;result.videoSize=first.width+'x'+first.height;
 result.freshWorkspace=await car.eval(`document.querySelector('h2')?.textContent==='Test kanal 1'`);
 await wait(phone,'JSON.parse(KareDevice.getMediaState()).ready===4');
 result.phoneRemoteIndicator=await phone.eval(`!!document.querySelector('.player.remote')`);
 await phone.eval('KareDevice.pauseMedia()');await wait(car,'!JSON.parse(KareDevice.getMediaState()).playing');result.remotePause=true;
 await phone.eval('KareDevice.playMedia()');await wait(car,'JSON.parse(KareDevice.getMediaState()).playing');result.remotePlay=true;
 await phone.eval(`document.querySelector('button[aria-label="Sonraki"]').click()`);
 await wait(car,`document.querySelector('h2')?.textContent==='Test kanal 2' && JSON.parse(KareDevice.getMediaState()).ready===4`);result.channelSwitch=true;
 await phone.eval(`document.querySelector('.player button[aria-label="Geri"]').click()`);await wait(phone,'!document.querySelector(".player")');
 await wait(car,'JSON.parse(KareDevice.getMediaState()).playing');result.phoneBackKeepsCarPlaying=true;
 await phone.eval(`window.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}))`);await wait(phone,'!!document.querySelector(".home")');
 await phone.eval(`Array.from(document.querySelectorAll('.home button')).find(b=>b.textContent==='Filmler').click()`);await wait(phone,'!!document.querySelector(".row")');await phone.eval(`document.querySelector('.row').click()`);
 await wait(car,`document.querySelector('h2')?.textContent==='Test film' && JSON.parse(KareDevice.getMediaState()).ready===4`);result.movieHandoff=true;
 result.foregroundService=sh('shell','dumpsys','activity','services','tr.emre.bmwiptv').includes('isForeground=true');
 await phone.eval(`document.querySelector('.player button[aria-label="Geri"]').click();`);await wait(phone,'!document.querySelector(".player")');
 await phone.eval(`window.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}))`);await wait(phone,'!!document.querySelector(".home")');
 await phone.eval(`Array.from(document.querySelectorAll('.home button')).find(b=>b.textContent==='Diziler').click()`);await wait(phone,'!!document.querySelector(".row")');await phone.eval(`document.querySelector('.row').click()`);await wait(phone,`document.querySelector('h1')?.textContent==='Test dizi'`);await phone.eval(`document.querySelector('.row').click()`);
 await wait(car,`document.querySelector('h2')?.textContent?.includes('Test bölüm') && JSON.parse(KareDevice.getMediaState()).ready===4`);result.episodeHandoff=true;
 console.log('channel/movie/episode/control handoff passed');
 await phone.eval(`document.querySelector('.player button[aria-label="Geri"]').click()`);await wait(phone,'!document.querySelector(".player")');
 sh('shell','am','start','-f','0x20000','-n','tr.emre.bmwiptv/.MainActivity');
 await phone.eval(`KareDevice.openYouTube('/results?search_query=Big%20Buck%20Bunny')`);
 const ytPhone=await page(u=>u.startsWith('https://m.youtube.com/'));
 await wait(ytPhone,`document.readyState==='complete' && document.title.toLowerCase().includes('youtube') && !!document.querySelector('a[href*="watch"]')`,40000);
 result.youtubePhoneIsolated=await ytPhone.eval('typeof KareDevice==="undefined"');
 // Navigation is the exact action intercepted for a selected YouTube result.
 await ytPhone.eval(`location.href='https://m.youtube.com/watch?v=aqz-KE-bpKQ'`);
 sh('shell','am','start','-f','0x20000','-n','tr.emre.bmwiptv/.ProjectionHarnessActivity');
 await wait(car,`!document.querySelector('.player')`);
 await sleep(3000);
 const pages=await(await fetch('http://127.0.0.1:9227/json/list')).json();result.youtubeRouted=pages.some(p=>p.url.includes('/watch?v=aqz-KE-bpKQ'));
 const ytCar=await page(u=>u.includes('/watch?v=aqz-KE-bpKQ'));
 await wait(ytCar,`document.readyState==='complete' && document.title.toLowerCase().includes('youtube')`,40000);result.youtubeCarIsolated=await ytCar.eval('typeof KareDevice==="undefined"');
 try {await wait(ytCar,`(()=>{const v=document.querySelector('video');return v&&!v.paused&&v.currentTime>1})()`,15000);result.youtubePlayback=true;}catch{result.youtubePlayback=false;}
 result.youtubeState=await ytCar.eval(`({title:document.title,video:(()=>{const v=document.querySelector('video');return v?{time:v.currentTime,ready:v.readyState,paused:v.paused,error:v.error?.code}:null})()})`);
 console.log(JSON.stringify(result,null,2));
}finally{await fs.writeFile('validation/handoff.json',JSON.stringify(result,null,2));sockets.forEach(w=>w.close());server.closeAllConnections();server.close();sh('reverse','--remove','tcp:18099');}
