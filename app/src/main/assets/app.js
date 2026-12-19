import {compass,reading} from './compass.js';
import {liveShape} from './overview.js';
import {movieStyle,switchStyle,reusable,themes} from './movie-style.js';
import {editor,selection,retained,privacyPanel,copyPanel} from './privacy.js';
let crop,copy,media=[];
import {locateSecond,localSecond,timeField,segmentTrips,readLine,measure,newSegment,snapshot,segmentPanel,moveCursor,matchesDay} from './order-segment.js';
let segment=null;
import {automation,driveHint} from './automation.js';
import {coverage,download,areaPanel,cachePanel} from './offline.js';
let lastPlan,cacheJob,detailAspect=1;
import {backupPanel,previewPanel} from './backup.js';
let transfer='',backupMessage='',pendingBackup=null,includeSimilar=false;
import {today,bounds,adjacent,orderRows,incomePanel,ledger,orderForm,decimal,money,distance,validDay,parseUnits} from './orders.js';
let orderPage=0,incomeAnchor,incomeUnit='day';
const drafts=new Map();
let lastToday=today(),orderDay=lastToday,draft=null,orderList=[],initialOrder='',draftKey;
function followToday(){
  const now=today();
  if(now===lastToday)return false;
  const follow=orderDay===lastToday;
  lastToday=now;
  if(follow)orderDay=now;
  return follow;
}
function editOrder(key,original){
  draftKey=key;
  initialOrder=JSON.stringify(original);
  const previous=drafts.get(key);
  draft=previous?.data||original;
  if(previous&&original.id){
    const base=JSON.parse(previous.initial);
    for(const field of ['day','amount','km','estimate','expectedKm']){
      if(draft[field]===base[field])draft[field]=original[field];
    }
    draft.meta=original.meta;
  }
  go('orderForm');
  if(drafts.has(key))toast('已恢复未保存的草稿');
}
import {assess,report,qualityPanel,progressFor} from './quality.js';
import {Track,xy,defaults,readGPX,writeGPX,formatKm,cuts,clock,clamp} from './track.js';
import {camera,draw} from './scene.js';
import {Tiles,online} from './tiles.js';
import {encode} from './movie.js';
import {btn,ib,icon,shell,home,trips,detail,stamp,time,esc,offline} from './ui.js';
import {movieList,moviePanel,movieFoot,messages,settings,logs,logResults,selectLogs} from './panels.js';

const $=id=>document.getElementById(id);
const root=$('app'),dialog=$('confirm');
function call(action,data={}){
  const res=JSON.parse(window.Road.call(action,JSON.stringify(data)));
  if(res.error)throw Error(res.error);
  return res.value;
}
const log=(group,code,id)=>call('event',{group,code,id});
let page='home',history=[],active=null,s={},list=[],current,raw=[],track,opts,pct=0,expanded=false;
let quality,sessions=[];
let live=new Track(),liveId='',seen=0,filter='all',ref='',code='',pan=[0,0],drag;
let renderAbort;
let error='',busy=false,cancelled=false,playing=false,playId=0,hidden=false,generation=0;
let dismiss=false,toastTimer,resolveDialog,renderTime=0,queued=false,painting=false;
let localKeys;
function storedKeys(){
  if(!localKeys)localKeys=new Set(call('cacheKeys'));
  return localKeys;
}
function resetMaps(){
  localKeys=lastPlan=null;tiles.cache.clear();
}
const tiles=new Tiles(async key=>{
  try{
    if(storedKeys().has(key)){
      const data=call('cacheGet',{key});
      if(data)return Uint8Array.from(atob(data),c=>c.charCodeAt(0));
      localKeys.delete(key);lastPlan=null;
    }
  }catch{localKeys=new Set();lastPlan=null}
  if(!s.online)throw Error('OFFLINE');
  return online(key);
},key=>{
  if(!localKeys?.has(key))return;
  localKeys.delete(key);lastPlan=null;
  try{call('cacheEvict',{key})}catch{}
});
function toast(text){
  clearTimeout(toastTimer);$('toast').textContent=text;
  toastTimer=setTimeout(()=>$('toast').textContent='',3800);
}
function showProblem(key){
  if(page==='logs'||busy||dialog.open){toast((messages[key]||key)+' · '+key);return}
  toast((messages[key]||key)+' · '+key+' ');
  const link=document.createElement('button');
  link.textContent='查看诊断';
  link.onclick=()=>{toast('');if(!busy&&!transfer&&!dialog.open)diagnostics('',key)};
  $('toast').appendChild(link);
}
function ask(title,text,ok,red=false,extra=''){
  if(dialog.open)return Promise.resolve(false);
  dialog.innerHTML='<h2>'+esc(title)+'</h2><p>'+esc(text)+'</p>'+extra+'<div class="row wrap">'+btn('no','取消')+btn('yes',ok,red?'danger primary':'primary')+'</div>';
  dialog.showModal();viewfinder();
  return new Promise(resolve=>{resolveDialog=resolve});
}
function answer(yes){dialog.close();viewfinder();resolveDialog?.(yes);resolveDialog=null}
dialog.addEventListener('cancel',e=>{e.preventDefault();answer(false)});
dialog.addEventListener('click',e=>{const a=e.target.closest('button')?.dataset.action;if(a)answer(a==='yes')});
function trouble(e){
  const key=messages[e.message]?e.message:'STORAGE_ERROR';
  showProblem(key);
}
const ridePages=new Set(['orders','income','periodOrders','orderForm','mileTrips','mileSegment']);
function sync(){
  const network=s.online;
  s=call('status',{home:page==='home'&&!hidden});
  if(s.rides===false){
    history=history.filter(item=>!ridePages.has(item));
    if(ridePages.has(page)){page='home';history=[]}
  }
  if(network!==s.online)resetMaps();
  renderTime=performance.now();
  list=s.fault?[]:call('list');
  active=list.find(t=>t.state!=='saved');
  const recording=active||list.find(t=>t.id===s.autoSaved);
  if(recording){
    if(recording.id!==liveId){seen=0;liveId=recording.id;live=new Track()}
    const initial=seen;
    while(seen<recording.count){
      const chunk=call('points',{id:recording.id,from:seen});if(!chunk.length)break;
      for(const p of chunk)live.add(p);
      seen+=chunk.length;
    }
    if(seen!==initial){
      recording.meters=live.meters;call('distance',{id:liveId,meters:live.meters});
    }
  }
  if(current)current=list.find(t=>t.id===current.id)||current;
}
// Keep the two timelines independent within this WebView session.
const positions=new Map();
function rememberPosition(){
  if(!current||!['detail','export'].includes(page))return;
  positions.set(page+current.id,pct);
}
function openTrip(id){
  current=list.find(t=>t.id===id);
  if(!current)return;
  raw=[];
  while(raw.length<current.count){
    const part=call('points',{id,from:raw.length});if(!part.length)throw Error('STORAGE_ERROR');
    raw.push(...part);
  }
  track=new Track(raw);
  sessions=call('sessions',{id});
  if(current.meters!==track.meters)call('distance',{id,meters:track.meters});
  current.meters=track.meters;
  opts={...defaults,...JSON.parse(current.options||'{}')};pct=positions.get('detail'+id)??0;expanded=false;error='';
  log('map','REPLAY',id);
  go('detail');
}
function stopPlay(){
  playing=false;playId++;
  if($('playText'))$('playText').parentElement.innerHTML=icon('play')+'<span id="playText">'+(page==='detail'?'播放':'预览 5 秒')+'</span>';
}
function previewCopy(plan,saved){
  try{
    const subset=retained(raw,track.line,plan);
    copy={track:subset,plan,options:{...plan.options,private:true},error:'',
      retry:!!saved?.retry,ready:!!saved&&!saved.retry};
    pct=0;go('copy');
  }catch(e){toast(e.message)}
}
function footer(){
  if(page==='copy')return movieFoot({job:copy.retry?'retry':''},copy.options,copy.error,busy,
    copy.ready,active?.state==='recording');
  return movieFoot(current,opts,error,busy,call('movieExists',{id:current.id}),active?.state==='recording');
}
// The camera output stays in Android. Only send the on-screen rectangle and a short filtered trace.
let showingCamera=false;
function viewfinder(){
  const pane=$('viewfinder');
  if(!pane||hidden||dialog.open||page!=='home'){
    if(showingCamera)call('viewfinder',{reset:!pane||page!=='home'});
    showingCamera=false;return;
  }
  const box=pane.getBoundingClientRect(),area=root.querySelector('.homeScroll').getBoundingClientRect();
  const main=root.querySelector('main').getBoundingClientRect();
  const top=Math.max(main.top,area.height?area.top:0);
  const bottom=Math.min(main.bottom,area.height?area.bottom:innerHeight);
  const rect=[box.left/innerWidth,box.top/innerHeight,box.width/innerWidth,box.height/innerHeight,top/innerHeight,bottom/innerHeight];
  const points=s.fix&&!live.pending&&active?.state==='recording'&&active.id===liveId?
    live.line.slice(-150).map(p=>[p.t,p.x,p.y,p.v,p.h,p.meters,!!p.cut,p.a,p.verticalAccuracy,p.bearing,p.turnProfile]):[];
  call('viewfinder',{rect,points,shape:points.length&&s.cameraOverview?liveShape(live):undefined});
  showingCamera=true;
}
let previewFrame=0;
function moveViewfinder(){
  if(!showingCamera||previewFrame)return;
  previewFrame=requestAnimationFrame(()=>{previewFrame=0;viewfinder()});
}
root.addEventListener('scroll',moveViewfinder,true);
function render(keep=false){
  stopPlay();generation++;
  const toolsOpen=keep&&$('advanced')?[...root.querySelectorAll('[data-tools][open]')].map(el=>el.dataset.tools):null;
  const scroll=keep?root.querySelector('main')?.scrollTop:0;
  const homeScroll=keep?root.querySelector('.homeScroll')?.scrollTop:0;
  const infoScroll=keep?root.querySelector('.homeInfo')?.scrollTop:0;
  let title,body,tools='',foot='';
  switch(page){
    case 'home':title='记录';tools=btn('cameraOpen',s.filming?'录像中':s.cameraRunning?'相机启动':s.linked?'录像联动':'行车录像','tonal','video');body=home(s,active,dismiss,driveHint(s,!active&&list.some(t=>t.id===s.autoSaved)));break;
    case 'trips':title='行程';tools=ib('choose','导入 GPX','import');body=offline(s)+trips(list);break;
    case 'orders':
      followToday();title='订单';tools=btn('income','收入汇总','tonal');
      orderList=call('orders',{from:orderDay,to:orderDay});
      body=btn('capture','截图识单','outline full')+ledger(orderDay,orderList);
      foot='<div class="foot">'+btn('orderNew',drafts.has('new:'+orderDay)?'继续新增订单':'新增订单','primary full','plus')+'</div>';break;
    case 'income':{
      title='收入汇总';tools=btn('incomeNow','回到本期');
      const rows=call('orderDays',bounds(incomeAnchor,incomeUnit));
      body=incomePanel(incomeAnchor,incomeUnit,rows);
      if(rows.length)foot='<div class="foot">'+btn('periodOrders','查看本期订单','primary full','receipt')+'</div>';
      break;
    }
    case 'periodOrders':{
      title='本期订单';
      const range=bounds(incomeAnchor,incomeUnit);
      const count=call('orderDays',range).reduce((sum,r)=>sum+r.count,0);
      const last=Math.max(0,Math.ceil(count/50)-1);
      orderPage=Math.min(last,Math.max(0,orderPage));
      orderList=call('orders',{...range,page:orderPage});
      body='<p class="caption">'+range.from+' 至 '+range.to+' · '+count+' 单</p>'+
        (count?orderRows(orderList):'<div class="empty"><h2>暂无记录</h2></div>');
      if(last)foot='<div class="foot row">'+(orderPage?btn('orderStep:-1','上一页'):'<span></span>')+
        '<span>'+(orderPage+1)+' / '+(last+1)+'</span>'+(orderPage<last?btn('orderStep:1','下一页'):'<span></span>')+'</div>';
      break;
    }
    case 'mileTrips':title='选择行程';body=segmentTrips(list,draft.day);break;
    case 'mileSegment':title='选择订单路段';({body,foot}=segmentPanel(segment,active));break;
    case 'orderForm':
      title=draft.id?'编辑订单':'新增订单';body=orderForm(draft)+btn('discardOrder','放弃草稿','full danger');
      body+='<p class="caption">返回时在本次运行中保留输入。重新打开同一天的新增页或同一笔订单即可继续。</p>';
      if(draft.id)tools=ib('orderDelete','删除订单','trash','danger');
      foot='<div class="foot">'+btn('orderSave','保存订单','primary full','check')+'</div>';break;
    case 'videos':
      title='本机视频';media=call('movieList');body=movieList(media);break;
    case 'trash':title='最近删除';body='<p class="caption">删除后保留 7 天，已生成的视频保留在「设置 → 本机视频」。</p>'+trips(call('list',{trash:true}),true);break;
    case 'areas':title='离线地图';body=areaPanel(call('cacheAreas'),list);break;
    case 'backupPreview':
      title='恢复预览';
      if(transfer){body='<div class="card"><h2>'+esc(transfer)+'</h2><progress class="full"></progress></div>';break}
      body=previewPanel(pendingBackup,includeSimilar);
      foot='<div class="foot">'+(pendingBackup.addTrips+pendingBackup.addOrders+(includeSimilar?pendingBackup.similar:0)>0?
        btn('backupRestore','确认恢复新增记录','primary full','import'):btn('back','无新增记录，返回','tonal full'))+'</div>';break;
    case 'backup':
      title='备份与迁移';
      body=transfer?'<div class="card"><h2>'+esc(transfer)+'</h2><progress class="full"></progress><p>请等待操作结束。</p></div>':
        backupPanel(call('backupInfo'),active?.state==='recording',backupMessage);
      break;
    case 'automation':title='自动启停 · 试用';body=automation(s,active);break;
    case 'settings':title='设置';body=settings(s);break;
    case 'logs':
      eventRows=call('logs');title='帮助与诊断';body=logs(filter,ref,code,logQuery,logDay);
      foot='<div class="foot actions">'+btn('shareLogs','导出脱敏日志','tonal')+btn('clear','清空日志','danger')+'</div>';break;
    case 'quality':
      title='记录质量';body=qualityPanel(quality,track.line.length>0);
      foot='<div class="foot">'+btn('qualitySave','导出脱敏统计','tonal full','export')+'</div>';break;
    case 'detail':
      title='行程详情';tools=ib('delete','删除行程','trash');body=detail(current,track,pct,s,sessions);break;
    case 'crop':{
      title='隐藏敏感路段';
      const saved=call('copyStatus',{id:current.id});
      body=privacyPanel(crop,saved);
      foot='<div class="foot">'+btn('copyPreview','预览分享副本','primary full','play')+'</div>';
      break;
    }
    case 'copy':
      title='分享副本';body=copyPanel(copy,pct);foot=footer();break;
    case 'export':
      title='导出视频';body=moviePanel(current,track,pct,opts,s,expanded);
      if(!busy)body+='<div id="cacheCoverage" aria-live="polite">'+coveragePanel()+'</div>';
      foot=cacheJob?'':footer();break;
  }
  root.innerHTML=shell(page,title,active,body,tools,foot,s.rides!==false);
  if(page==='logs')refreshLogs();
  if(page==='crop')moveCursor(crop,crop.cursor,$);
  if(page==='mileSegment')moveCursor(segment,segment.cursor,$);
  if(toolsOpen)root.querySelectorAll('[data-tools]').forEach(el=>el.open=toolsOpen.includes(el.dataset.tools));
  if(scroll)root.querySelector('main').scrollTop=scroll;
  if(homeScroll&&page==='home')root.querySelector('.homeScroll').scrollTop=homeScroll;
  if(infoScroll&&page==='home')root.querySelector('.homeInfo').scrollTop=infoScroll;
  if($('advanced'))$('advanced').ontoggle=e=>{expanded=e.target.open};
  if(busy)root.querySelectorAll('main button,main input').forEach(el=>el.disabled=true);
  if(cacheJob)root.querySelectorAll('button,input').forEach(el=>{el.disabled=el.dataset.action!=='cacheStop'});
  viewfinder();
  if(!busy&&!cacheJob){paint();liveCourse()}
}
function go(dest){
  rememberPosition();
  if(dest==='export')pct=positions.get('export'+current.id)??pct;
  if(['home','trips','orders'].includes(dest))history=[];
  else if(page!==dest)history.push(page);
  page=dest;pan=[0,0];sync();render();
}
async function leave(action){
  if(cacheJob){cacheJob.stop=true;toast('正在停止下载，已缓存部分将保留');return}
  if(transfer){toast('请等待操作结束');return}
  if(page==='backupPreview'){call('backupDiscard');pendingBackup=null;backupMessage=''}
  if(page==='mileSegment')segment=null;
  if(draft&&(page==='orderForm'||(action!=='back'&&['mileTrips','mileSegment'].includes(page)))){
    if(JSON.stringify(draft)!==initialOrder)drafts.set(draftKey,{data:draft,initial:initialOrder});
    else drafts.delete(draftKey);
    draft=null;
  }
  if(busy){
    if(!await ask('中止导出？','离开后将中止本次生成，已保存的行程和设置会保留。','中止导出',true))return;
    cancelled=true;renderAbort?.abort();
    while(busy)await new Promise(r=>setTimeout(r,35));
  }
  if(action==='back'){
    rememberPosition();
    const from=page;
    page=history.pop()||'home';
    if(from==='copy'){copy=null;pct=positions.get('export'+current.id)??0}
    if(from==='crop')crop=null;
    if(from==='export'&&page==='detail')pct=positions.get('detail'+current.id)??0;
    pan=[0,0];sync();render();
  }else go(action);
}
window.backPage=()=>{
  if(dialog.open){answer(false);return true}
  if(page==='home')return false;
  leave('back').catch(trouble);return true;
};

function scene(){
  const canvas=$('film')||$('map');
  const tr=page==='home'?live:page==='copy'?copy.track:track;
  if(!canvas||!tr?.line.length)return null;
  const film=canvas.id==='film',mode=page==='home';
  const opt=mode?{...defaults,color:'#006c60',liveMap:true}:page==='copy'?copy.options:opts;
  if(!film){
    const ratio=canvas.clientHeight/(canvas.clientWidth||1)||1;
    const h=Math.round(720*clamp(ratio,.4,2));
    if(canvas.height!==h)canvas.height=h;
  }
  const frame=tr.frame(mode ? .875 : pct,{...opt,aspect:canvas.height/720});
  if(!film){
    if(mode){frame.recentCut=null;frame.pitch=.12;frame.bearing=0;frame.span=Math.max(frame.span,.000014)}
    frame.cx+=pan[0];frame.cy+=pan[1];
  }
  return {canvas,tr,frame,view:camera(frame,720,canvas.height),opt,film};
}
function paint(){
  if(hidden||busy||!root.isConnected||!window.document)return;
  const state=scene();
  if(!state){
    if($('map')&&page==='home')hint('定位精度不足 · 已保留原始点');
    return;
  }
  const {canvas,tr,frame,view,opt,film}=state;
  if($('seek')){
    $('seek').value=Math.round(pct*10000);
    $('position').textContent=(opt.private?clock(frame.t):time(frame.t))+' · '+(frame.gap?cuts[frame.gap]:formatKm(frame.meters)+' 公里');
  }
  if(opt.private){draw(canvas,tr,frame,view,[],opt,true);return}
  if(painting){queued=true;return}
  if(!canvas.dataset.ready){
    draw(canvas,tr,frame,view,[],opt,film);
    hint(s.online?'正在加载底图…':'正在检查本机底图…');
  }
  if(!s.online){
    let cached=false;
    try{cached=storedKeys().size>0}catch{}
    if(!cached){
      if(canvas.dataset.ready)draw(canvas,tr,frame,view,[],opt,film);
      hint('离线 · 仅显示轨迹');return;
    }
  }

  painting=true;const old=generation;
  tiles.load(view).then(data=>{
    if(old!==generation||busy||hidden)return;
    draw(canvas,tr,frame,view,data,opt,film);
    canvas.dataset.ready='1';
    const missing=data.some(tile=>!tile.items);
    if(missing&&!canvas.dataset.warn){log('map',s.online?'MAP_LOAD':'CACHE_MISS',page==='home'?liveId:current?.id);canvas.dataset.warn='1'}
    const missingHeight=data.some(tile=>tile.key?.startsWith('dem/')&&!tile.items);
    hint(missingHeight?'高程缺失 · 当前预览为平面，导出前请补齐或将地形强度设为 0%':missing?(s.online?'部分底图不可用 · 轨迹已保留':'离线 · 部分底图缺失，轨迹已保留'):(s.online?'':'离线 · 使用本机底图'));
  }).catch(()=>{if(old===generation){hint('底图加载失败 · 轨迹仍可查看');if(!canvas.dataset.warn){log('map','MAP_LOAD',page==='home'?liveId:current?.id);canvas.dataset.warn='1'}}}).finally(()=>{
    painting=false;if(queued){queued=false;paint()}
  });
}
function hint(text){
  const el=$('mapHint');if(el){el.hidden=!text;el.textContent=text}
}
function togglePlay(){
  if(playing){stopPlay();return}
  if(pct>=.999)pct=0;
  const start=pct,at=performance.now(),id=++playId,duration=(page==='copy'?copy.options:opts).seconds*1000;
  const end=['export','copy'].includes(page)?Math.min(1,start+5000/duration):1;
  playing=true;pan=[0,0];
  $('playText').parentElement.innerHTML=icon('pause')+'<span id="playText">暂停</span>';
  let last=-100;
  function step(now){
    if(id!==playId||!playing||hidden)return;
    if(now-last>40){
      last=now;pct=Math.min(end,start+(now-at)/duration);paint();
      if(pct>=end){stopPlay();return}
    }
    requestAnimationFrame(step);
  }
  requestAnimationFrame(step);
}
root.addEventListener('pointerdown',e=>{
  if(e.target.id!=='map')return;
  const state=scene();if(!state)return;
  stopPlay();e.target.setPointerCapture(e.pointerId);
  const rect=e.target.getBoundingClientRect();
  const ground=(x,y)=>state.view.ground((x-rect.left)/rect.width*720,(y-rect.top)/rect.height*state.canvas.height);
  drag={ground,initial:ground(e.clientX,e.clientY),pan};
});
root.addEventListener('pointermove',e=>{
  if(!drag||e.target.id!=='map')return;
  const dest=drag.ground(e.clientX,e.clientY);
  pan=dest.map((x,i)=>drag.pan[i]+drag.initial[i]-x);paint();
});
for(const k of ['pointerup','pointercancel','lostpointercapture'])root.addEventListener(k,()=>{drag=null});
root.addEventListener('change',e=>{
  if(page==='export'&&e.target.closest('.paletteInput')&&e.target.dataset.style){
    if(!/^#[0-9a-f]{6}$/i.test(e.target.value)){
      e.target.value=movieStyle(opts)[e.target.dataset.style];toast('请输入类似 #ED4268 的色值')
    }
    return;
  }
  // Replan once on release. Keep the zoom input, focus and preview canvas intact.
  if(['range','relief','pitch','dynamics','turnOffset'].includes(e.target.id)&&page==='export'&&!busy&&!cacheJob){
    $('cacheCoverage').innerHTML=coveragePanel();
  }
  if(e.target.id==='ledgerDay'){
    if(validDay(e.target.value)){orderDay=e.target.value;render()}
    else e.target.value=orderDay;
  }
});
root.addEventListener('input',e=>{
  if(page==='logs'){
    logQuery=$('logQuery').value;logDay=$('logDay').value;refreshLogs();return;
  }
  if(page==='export'&&e.target.id==='relief'){
    opts.relief=+e.target.value;$('reliefValue').value=opts.relief+'%';
    stopPlay();call('options',{id:current.id,options:opts});paint();return;
  }
  if(page==='export'&&(e.target.dataset.style||e.target.dataset.picker)){
    const el=e.target,key=el.dataset.style||el.dataset.picker;
    if(el.type==='range'){
      opts[key]=+el.value;$(key+'Value').value=el.value+(['pitch','turnOffset'].includes(key)?'°':key==='stroke'?'':'%');
    }else if(el.type==='checkbox'){
      opts[key]=el.checked;
      if(['compass','overview','combined'].includes(key)){
        const look=movieStyle(opts);
        $('dialTools').hidden=$('joinTools').hidden=!look.compass;
        $('mapTools').hidden=!look.overview;
        $('dialSizing').hidden=look.compass&&look.overview&&look.combined;
      }
    }
    else if(el.closest('.paletteInput')){
      if(!/^#[0-9a-f]{6}$/i.test(el.value))return;
      opts[key]=el.value;
      el.closest('.paletteInput').querySelector(el.dataset.picker?'[data-style]':'[data-picker]').value=el.value;
      if(key==='color')root.querySelectorAll('.colors button').forEach(b=>{
        const on=b.dataset.action==='color:'+el.value.toLowerCase();
        b.classList.toggle('selected',on);b.querySelector('span').innerHTML=on?icon('check'):'';
      });
    }else opts[key]=movieStyle({...opts,[key]:el.value})[key];
    stopPlay();call('options',{id:current.id,options:opts});paint();return;
  }
  if(page==='crop'&&e.target.id==='mileSeek'){moveCursor(crop,+e.target.value,$);return}
  if(page==='mileSegment'&&e.target.id==='mileSeek'){moveCursor(segment,+e.target.value,$);return}
  if(page==='orderForm'&&['day','amount','km','estimate','expectedKm'].includes(e.target.id)){
    if(e.target.id==='km')delete draft.gps;
    draft[e.target.id]=e.target.value;$('orderError').textContent='';return;
  }
  stopPlay();
  if(e.target.id==='seek'){pct=e.target.value/10000;pan=[0,0]}
  else if(e.target.id==='range'){opts.range=e.target.value/100;call('options',{id:current.id,options:opts})}
  paint();
});

function coveragePanel(){
  try{return cachePanel(movieCoverage(),s.online,cacheJob)}
  catch{return '<p class="caption">无法检查离线缓存，已保存行程不受影响。</p>'}
}
function movieCoverage(){
  if(!lastPlan||lastPlan.track!==track||lastPlan.options!==JSON.stringify(opts)){
    const plan=coverage(track,opts,storedKeys(),detailAspect);
    log('map',plan.gaps.length?'CACHE_MISS':'CACHE_READY',current.id);
    lastPlan={track,options:JSON.stringify(opts),plan};
  }
  return lastPlan.plan;
}
async function saveMaps(){
  const plan=movieCoverage();
  if(!s.online||!plan.missing.size)return;
  if(plan.needed.size>5000){toast('本次范围太大，请缩短成片时长或调整镜头');return}
  if(!await ask('缓存沿线底图？','将向 OpenFreeMap'+([...plan.missing].some(key=>key.startsWith('dem/'))?' 和 Mapzen 高程服务':'')+' 请求 '+plan.missing.size+' 张缺失底图。可能消耗移动流量并暴露沿线区域，建议使用 Wi-Fi。','开始下载'))return;
  const id=current.id,progress={done:0,total:plan.missing.size,stop:false};
  cacheJob=progress;
  try{
    call('cachePlan',{id,started:current.started,ended:current.updated,meters:current.meters,keys:[...plan.needed]});
    render(true);
    const result=await download(plan.missing,(key,base64)=>call('cachePut',{key,base64}),(n,failed)=>{
      progress.done=n;
      if($('mapProgress'))$('mapProgress').value=n;
      if($('cacheLabel'))$('cacheLabel').textContent='已下载 '+n+' / '+progress.total+(failed?' · 失败 '+failed:'');
    },()=>progress.stop||hidden||!s.online);
    const done=result.ok===progress.total;
    log('map',done?'CACHE_DONE':progress.stop?'CACHE_CANCEL':'CACHE_FAIL',id);
    toast(done?'底图已保存到本机':'已保留下载成功的底图，可以继续补齐');
  }catch(e){
    log('map','CACHE_FAIL',id);toast(e.message==='SPACE'?'缓存已满或可用空间不足，请清理离线地图':'缓存失败，已保存的行程不受影响');
  }finally{
    resetMaps();cacheJob=null;
    if(page==='export')render(true);
  }
}

let attempt='';
async function makeVideo(){
  sync();if(active?.state==='recording'){render();return}
  const privateMode=page==='copy';
  if(privateMode){copy.ready=false;copy.error=''}
  else call('options',{id:current.id,options:opts});
  const id=current.id;
  attempt=call('movieAttempt');
  const record=code=>call('event',{group:'export',code,id,attempt:true});
  cancelled=false;if(!privateMode)error='';renderAbort=new AbortController();busy=true;render(true);
  const sink={
    begin:count=>call('movieBegin',{id,count,private:privateMode,plan:privateMode?copy.plan:undefined}),
    frame:canvas=>call('movieFrame',{jpeg:canvas.toDataURL('image/jpeg',.96).split(',')[1]}),
    finish:()=>call('movieFinish'),
    cancel:()=>call('movieCancel',{id,private:privateMode})
  };
  try{
    if(!privateMode&&!s.online){
      // Re-read persisted keys and discard transient network responses before the first frame.
      resetMaps();
      if(movieCoverage().gaps.length){
        record('OFFLINE_MISS');throw Error('MAP_LOAD');
      }
      record('OFFLINE_BEGIN');
    }
    await encode($('film'),privateMode?copy.track:track,privateMode?copy.options:opts,tiles,sink,(n,total)=>{
      if(!$('stage'))return;
      $('progress').value=n/total;
      $('stage').textContent=n===total?'保存视频…':'生成画面 · '+Math.floor(100*n/total)+'%';
    },()=>cancelled||hidden,renderAbort.signal);
    if(!privateMode&&!s.online)record('OFFLINE_DONE');
    if(privateMode){copy.ready=true;copy.retry=false}
    toast(privateMode?'分享副本已生成，请先播放检查':'视频已生成');
  }catch(e){
    const failure=cancelled?'EXPORT_CANCEL':messages[e.message]?e.message:'EXPORT_FAIL';
    if(!privateMode&&!s.online&&failure!=='EXPORT_CANCEL')record('OFFLINE_FAIL');
    if(privateMode){copy.error=failure;copy.retry=true}else error=failure;
    record(failure);
  }finally{
    renderAbort=null;busy=false;sync();render(true);
  }
}
let eventRows=[],logQuery='',logDay='',matched=[];
function refreshLogs(){
  matched=selectLogs(eventRows,filter,ref,code,logQuery,logDay);
  $('logResults').innerHTML=logResults(eventRows,matched);
  root.querySelector('[data-action="shareLogs"]').disabled=!matched.length;
}
function diagnostics(which='',why=''){
  logQuery=logDay='';
  ref=which;code=why;filter='all';go('logs');
}
async function action(k,arg){
  if(cacheJob&&k!=='cacheStop')return;
  if(transfer){toast('请等待操作结束');return}
  if(busy&&!['back','home','cancel'].includes(k))return;
  if(s.rides===false&&(ridePages.has(k)||/^(order|income|mile|capture|discardOrder|today)/.test(k)))return;
  switch(k){
    case 'rideMode':
      call('rideMode',{on:s.rides===false});sync();render(true);
      toast(s.rides===false?'纯记录模式 · 已保留原有订单':'网约车模式已开启');break;
    case 'income':incomeAnchor=orderDay;go('income');break;
    case 'periodOrders':orderPage=0;go(k);break;
    case 'orderStep':orderPage+=+arg;render();break;
    case 'incomeNow':incomeAnchor=today();render();break;
    case 'incomeUnit':incomeUnit=arg;render();break;
    case 'incomeStep':incomeAnchor=adjacent(incomeAnchor,incomeUnit,+arg);render();break;
    case 'today':orderDay=lastToday=today();render();break;
    case 'mileTrips':
      if(!validDay(draft.day)){$('orderError').textContent='请选择有效的订单日期';$('day').focus();break}
      go('mileTrips');break;
    case 'mileTrip':{
      sync();
      const trip=list.find(t=>t.id===arg&&matchesDay(t,draft.day));
      if(!trip){toast('行程状态已变化，请重新选择');break}
      const ongoing=trip.state!=='saved'&&trip.id===liveId;
      const line=ongoing?live.line:readLine(trip,from=>call('points',{id:arg,from}));
      if(line.length<2){toast('有效定位点不足，请改选行程或手填里程');break}
      segment=ongoing?snapshot(line,arg):newSegment(line);go('mileSegment');break;
    }
    case 'mileLatest':{
      sync();
      const next=segment.source===liveId?snapshot(live.line,liveId,segment):null;
      if(!next){toast('行程已变化，请返回重新选择');break}
      segment=next;render(true);break;
    }
    case 'mileTime':{
      const {line,cursor}=segment;
      let value=localSecond(line[cursor].t),problem='';
      const span='可选范围为 '+stamp(line[0].t)+' 至 '+stamp(line[line.length-1].t)+'。只移动到附近的定位点，不改起止标记。';
      while(await ask('按时间查找定位点',problem||span,'查找',false,timeField(value))){
        if(page!=='mileSegment')break;
        value=$('mileWhen').value;
        const result=locateSecond(line,value);
        if(result.error){problem=result.error;continue}
        moveCursor(segment,result.index,$);
        $('mileNow').scrollIntoView?.({block:'nearest'});
        toast('已定位至 '+stamp(line[result.index].t));
        break;
      }
      break;
    }
    case 'mileStep':moveCursor(segment,segment.cursor+(+arg),$);break;
    case 'mileMark':
      segment[arg]=segment.cursor;render(true);break;
    case 'mileReset':segment.start=segment.end=null;render(true);break;
    case 'mileApply':{
      const {line,start,end}=segment,result=measure(line,start,end);
      if(result.error)break;
      const text=stamp(line[start].t)+' 至 '+stamp(line[end].t)+'，估算 '+distance(result.meters)+'。'+
        (result.gaps?'已跳过 '+result.gaps+' 处断段。':'')+
        (draft.km?'将替换当前填写的里程。':'')+'请确认已排除等单和空驶。返回订单页后仍需点保存。';
      if(await ask('使用这段 GPS 里程？',text,'填入里程')){
        draft.gps=true;draft.km=decimal(result.meters,3);
        segment=null;history.pop();page=history.pop();sync();render();
      }
      break;
    }
    case 'liveFull':call('previewFull');break;
    case 'liveMode':case 'liveWide':
      call('previewMode',{on:k==='liveWide'||arg==='video',wide:k==='liveWide'?!s.landscape:!!s.landscape});
      sync();render();break;
    case 'cameraOpen':call('cameraOpen');break;
    case 'capture':call('capture',{day:orderDay});break;
    case 'orderNew':
      followToday();editOrder('new:'+orderDay,{day:orderDay,amount:'',km:'',estimate:'',expectedKm:''});break;
    case 'discardOrder':
      if(await ask('放弃未保存的更改？','已保存的订单不会被删除。','放弃',true)){
        drafts.delete(draftKey);draft=null;await leave('back');
      }
      break;
    case 'orderEdit':{
      const row=orderList.find(r=>r.id===arg);
      if(!row)return;
      editOrder(row.id,{id:row.id,day:row.day,amount:row.cents==null?'':decimal(row.cents,2),
        km:row.meters==null?'':decimal(row.meters,3),estimate:row.estimateCents==null?'':decimal(row.estimateCents,2),
        expectedKm:row.estimateMeters==null?'':decimal(row.estimateMeters,3),meta:row.meta||{}});break;
    }
    case 'orderDelete':{
      const row=orderList.find(r=>r.id===draft?.id);
      if(!row)return;
      if(await ask('永久删除这笔订单？',row.day+' · '+money(row.cents)+' · '+distance(row.meters)+
        '。删除后无法恢复，GPS 行程仍会保留。','删除订单',true)){
        call('orderDelete',{id:row.id});drafts.delete(draftKey);draft=null;await leave('back');toast('订单已删除');
      }
      break;
    }
    case 'orderSave':{
      if(!draft)return;
      const day=$('day').value,old=orderList.find(r=>r.id===draft.id);
      if(draft.id){
        const live=old&&call('orders',{from:old.day,to:old.day}).find(r=>r.id===draft.id);
        if(!live||JSON.stringify(live)!==JSON.stringify(old)){toast('订单已变化，请返回重新打开');break}
      }
      const data={day,id:draft.id,meta:{...old?.meta}},changes=[];
      let invalid=validDay(day)?null:['day','请选择有效的订单日期'],filled=false;
      if(old&&old.day!==day)changes.push(old.day+' → '+day);
      for(const [name,key,label,places] of [['amount','cents','实收',2],['km','meters','实际里程',3],
        ['estimate','estimateCents','预估费用',2],['expectedKm','estimateMeters','预计里程',3]]){
        const value=$(name).value.trim(),n=value?parseUnits(value,places):null;
        if(value&&n==null&&!invalid)invalid=[name,places===2?'金额需为 0 至 999999.99 元，最多两位小数':'里程需为 0 至 99999.999 公里，最多三位小数'];
        filled=filled||n!=null;data[key]=n;
        if((old?.[key]??null)===n)continue;
        const show=x=>x==null?'空':places===2?money(x):distance(x);
        if(old)changes.push(label+' '+show(old[key])+' → '+show(n));
        if(n==null)delete data.meta[key];
        else data.meta[key]={label:key==='meters'&&draft.gps?'GPS选段':'手填',at:Date.now()};
      }
      if(!filled&&!invalid)invalid=['amount','请至少填写一项'];
      if(invalid){$('orderError').textContent=invalid[1];$(invalid[0]).focus();toast(invalid[1]);return}
      if(changes.length&&!await ask('确认修改订单？',changes.join('；'),'保存'))break;
      if(draft.id)call('orderUpdate',{...data,expected:old});
      else call('orderAdd',data);
      drafts.delete(draftKey);draft=null;
      if(history[history.length-1]==='periodOrders')await leave('back');
      else {lastToday=today();orderDay=day;go('orders')}
      toast('订单已保存至 '+day);break;
    }
    case 'back':case 'home':case 'trips':case 'orders':await leave(k);break;
    case 'cancel':await leave('export');break;
    case 'backup':backupMessage='';go(k);break;
    case 'includeSimilar':includeSimilar=!includeSimilar;render(true);break;
    case 'backupRestore':{
      if(!pendingBackup)return;
      const n=pendingBackup.addOrders+(includeSimilar?pendingBackup.similar:0);
      const text='新增 '+pendingBackup.addTrips+' 趟行程、'+pendingBackup.addPoints+' 个原始点、'+n+' 笔订单。保留所有本机记录。'+
        (includeSimilar?'你选择了导入金额和里程相同的疑似重复订单，收入可能增加。':'疑似重复订单将跳过。');
      if(await ask('将新记录写入本机？',text,'确认恢复')){
        call('backupRestore',{similar:includeSimilar});transfer='正在恢复本机记录';render();
      }
      break;
    }
    case 'backupRead':
      call('backupRead');transfer='正在读取并核对备份';render();break;
    case 'backupWrite':
      if(await ask('导出未加密备份？','包含完整 GPS 和订单金额。请保存到可信目录，不要公开分享。','选择保存位置')){
        call('backupWrite');transfer='正在准备或写入备份';render();
      }
      break;
    case 'cacheStart':await saveMaps();break;
    case 'cacheStop':if(cacheJob){cacheJob.stop=true;toast('正在停止下载')}break;
    case 'cacheRemove':
      if(await ask('清理此行程的离线地图？','共用底图保留。原始行程、订单和视频不会删除。','清理',true)){
        call('cacheRemove',{id:arg});resetMaps();render(true);
      }break;
    case 'crop':{
      const saved=call('copyStatus',{id:current.id});
      crop=editor(track.line,saved?.plan);go(k);break;
    }
    case 'cropStep':moveCursor(crop,crop.cursor+Number(arg),$);break;
    case 'cropMark':
      crop[arg]=crop.cursor;
      if(arg==='hide')crop.until=null;
      render(true);break;
    case 'cropReset':crop=editor(track.line);render(true);break;
    case 'cropClear':crop.hide=crop.until=null;render(true);break;
    case 'copyPreview':previewCopy(selection(crop,opts));break;
    case 'copyResume':{
      const saved=call('copyStatus',{id:current.id});
      if(saved){crop=editor(track.line,saved.plan);previewCopy(saved.plan,saved)}
      break;
    }
    case 'export':{
      const map=$('map');
      detailAspect=clamp(map?.height/720||1,.4,2);lastPlan=null;go(k);break;
    }
    case 'settings':case 'videos':case 'trash':case 'areas':go(k);break;
    case 'system':call('settings');break;
    case 'automation':go(k);break;
    case 'gpsSettings':call('settings',{gps:true});break;
    case 'autoArm':
      if(await ask('开启本次自动待命？','保持记录页在前台，连续接电 10 秒后自动开始定位。断电后连续静止 10 分钟且 GPS 可靠时自动保存。可随时手动接管。','开启待命')){
        if(call('autoArm'))go('home');else toast('请确认定位、通知权限和当前行程状态');
      }
      break;
    case 'autoHold':{
      const hold=arg==='hold';
      const changed=active&&call('autoHold',{id:active.id,hold});
      sync();render(true);
      toast(!changed?'行程状态已更新':hold?'临停期间继续记录，需主动恢复自动结束':'已恢复自动结束，满足条件后重新计时');
      break;
    }
    case 'manual':call('manual');go('home');toast('已切换为手动模式');break;
    case 'dismiss':dismiss=true;render();break;
    case 'start':
      if(!s.fine&&!await ask('允许使用精确定位？','记录时使用 GPS 保存坐标与时间，锁屏后仍会继续。系统通知可返回记录页。暂停或结束后停止采集。','继续'))return;
      call('start');toast('正在准备记录');setTimeout(()=>refresh(true),450);break;
    case 'pause':call('pause');sync();render();break;
    case 'finish':
      if(await ask('结束并保存行程？','将保留已记录的轨迹和定位缺口。保存后可在行程中回放或导出。','结束并保存',true)){
        const id=call('save');sync();if(id)openTrip(id);
      }break;
    case 'detail':if(page==='areas')go('trips');openTrip(arg);break;
    case 'dash':
      if(page!=='detail'||!track?.line.length)break;
      stopPlay();
      for(let start=0;start<track.line.length;start+=1000){
        const points=track.line.slice(start,start+1000).map(p=>{
          const [x,y]=xy(raw[p.rawIndex]);
          return [p.t,p.x,p.y,p.v,p.h,p.meters,!!p.cut,x+Math.round(p.x-x),y,p.a,p.verticalAccuracy,p.bearing,p.turnProfile];
        });
        call('dashPoints',{first:start===0,points});
      }
      call('dashOpen',{id:current.id,color:opts.color,at:Math.round(track.frame(pct,opts).t)});break;
    case 'quality':quality=assess(raw,sessions,current);go('quality');break;
    case 'qualitySave':{
      const data=JSON.stringify(report(quality),null,2);
      if(await ask('保存记录质量统计？','只保存本次行程的汇总数据，不含坐标、具体时刻、行程编号或每小时明细。','选择保存位置',false,
        '<details><summary>查看导出内容</summary><pre>'+esc(data)+'</pre></details>'))call('qualitySave',{text:data});
      break;
    }
    case 'sample':
      pct=progressFor(track,Number(arg));await leave('back');break;
    case 'delete':
      if(await ask('删除原始行程？','行程和定位点将移至最近删除，7 天内可恢复。已生成的视频不会删除，可在「设置 → 本机视频」单独管理。','移至最近删除',true)){
        call('delete',{id:current.id,remove:true});current=null;track=null;raw=[];go('trips');toast('已移至最近删除');
      }break;
    case 'restore':call('delete',{id:arg,remove:false});go('trips');toast('行程已恢复');break;
    case 'play':togglePlay();break;
    case 'center':pan=[0,0];paint();break;
    case 'choose':if(active?.state==='recording')toast('请暂停或保存当前记录后再导入');else call('choose');break;
    case 'gpx':
      if(await ask('导出原始 GPX？','文件包含未过滤的完整位置和时间。保存或分享前请确认接收方可信。','选择保存位置'))
        call('gpx',{id:current.id,text:writeGPX(raw)});
      break;
    case 'zoomFilm':{
      const stand=root.querySelector('.filmStand'),button=stand.querySelector('button');
      const large=stand.classList.toggle('large');
      button.setAttribute('aria-expanded',String(large));button.setAttribute('aria-label',large?'缩小预览':'放大预览');
      const scroller=stand.closest('main');
      if(large){
        stand.dataset.beforeZoom=String(scroller.scrollTop);
        stand.scrollIntoView?.({block:'start'});
      }else scroller.scrollTop=Number(stand.dataset.beforeZoom)||0;
      break;
    }
    case 'themeGroup':
      root.querySelectorAll('.themeTabs button').forEach((b,i)=>b.classList.toggle('selected',i===+arg));
      root.querySelectorAll('.themeList').forEach((list,i)=>list.hidden=i!==+arg);
      break;
    case 'saveStyle':{
      const look=reusable(opts),value=JSON.stringify(look);
      try{
        localStorage.setItem('roadStyle.'+look.theme,value);
        localStorage.setItem('roadStyle',value);
        toast(themes[look.theme]+'已保存，可在其他行程套用');
      }catch{toast('无法保存风格，请检查本机存储')}
      break;
    }
    case 'resetStyle':case 'usePreset':case 'useStyle':case 'theme':case 'marker':case 'color':case 'mode':case 'facing':case 'seconds':
      if(k==='resetStyle'){
        if(!await ask('恢复本款默认设置？','仅重置本行程当前风格的参数和文字，其他风格与已保存的模板不变。','恢复默认'))break;
        const {theme}=movieStyle(opts);
        switchStyle(opts,theme,{...movieStyle({theme}),auto:true,range:.38});
      }else if(k==='theme')switchStyle(opts,arg);
      else if(k==='useStyle'||k==='usePreset'){
        const id=movieStyle(opts).theme;
        let look;
        try{look=JSON.parse(localStorage.getItem(k==='useStyle'?'roadStyle':'roadStyle.'+id))}catch{}
        if(!look){toast('请先保存这套风格');break}
        switchStyle(opts,look.theme,reusable(look));
        toast('已套用'+themes[opts.theme]);
      }
      if(k==='marker')opts.marker=arg;
      if(k==='color')opts.color=arg;
      if(k==='facing')opts.forward=arg==='forward';
      if(k==='mode')opts.auto=arg==='auto';
      if(k==='seconds')opts.seconds=+arg;
      expanded=$('advanced').open;call('options',{id:current.id,options:opts});render(true);break;
    case 'encode':await makeVideo();break;
    case 'movieSave':case 'movieShare':case 'moviePlay':case 'movieDelete':{
      const library=page==='videos';
      if(!library&&page!=='export'&&page!=='copy')break;
      const item=library?media[Number(arg)]:{id:current.id,private:page==='copy'};
      if(!item||(!library&&item.private&&!copy.ready))break;
      const masked=item.private;
      const payload={id:item.id,private:masked,library};
      if(k==='movieDelete'){
        if(await ask(masked?'删除应用内的分享副本？':'删除应用内的完整视频？',
          '仅删除这份视频，无法撤销。原始轨迹、其他视频和已另存的文件不受影响。','删除',true)){
          call(k,payload);if(!library&&masked)copy.ready=false;
          sync();render(true);
        }
        break;
      }
      if(k!=='moviePlay'&&!await ask(masked?'确认已检查分享副本？':'将使用完整行程视频',
        masked?'路线形状仍可能暴露位置，请先检查起终点和片尾总览。':'视频包含完整路线、地名与时间。需要裁剪时请取消，从对应行程的导出页选择「隐藏敏感路段」。',
        k==='movieShare'?'选择分享方式':'另存视频'))break;
      call(k,payload);break;
    }
    case 'logs':diagnostics();break;
    case 'related':diagnostics(arg);break;
    case 'errors':diagnostics(['export','copy'].includes(page)?attempt:'',arg);break;
    case 'filter':filter=arg;render();break;
    case 'clear':if(await ask('清空诊断日志？','仅清除本机诊断事件，行程与视频不受影响。','清空',true)){call(k);render()}break;
    case 'shareLogs':{
      const indices=matched.slice(),rows=indices.map(i=>eventRows[i]);
      if(!rows.length){toast('暂无可导出的事件');return}
      if(await ask('分享脱敏日志？',stamp(rows[0].time)+' 至 '+stamp(rows[rows.length-1].time)+'，筛选后共 '+rows.length+
        ' 条事件，包含设备品牌、系统版本、匿名编号和事件结果。','选择分享方式',false,
        '<details><summary>查看全部内容</summary><pre>'+esc(JSON.stringify(rows,null,2))+'</pre></details>'))call(k,{indices});
      break;
    }
  }
}
root.addEventListener('click',e=>{
  const command=e.target.closest('button')?.dataset.action;
  if(command)action(...command.split(':')).catch(trouble);
});
function refresh(force=false){
  if(hidden||busy||transfer||dialog.open)return;
  try{
    const previousState=active?.state,online=s.online;
    const before=JSON.stringify([s,active?.state,active?.count,active?.id]);
    sync();
    const change=JSON.stringify([s,active?.state,active?.count,active?.id]);
    if(page==='orders'&&(followToday()||force))render();
    else if((force||change!==before)&&['home','trips','settings','automation','mileTrips'].includes(page)&&!drag)render(true);
    else if(previousState!==active?.state||online!==s.online)render(true);
  }catch(e){trouble(e)}
}
window.roadEvent=async key=>{
  try{
    if(/^DIAG:[0-9a-f]{8}$/.test(key)){diagnostics(key.slice(5));return}
    if(key.startsWith('BACKUP_')){
      transfer='';backupMessage=messages[key]||'操作失败，请重试';
      if(key==='BACKUP_READY'){
        includeSimilar=false;pendingBackup=call('backupPreview');
        if(pendingBackup){go('backupPreview');return}
      }
      if(page==='backupPreview'){
        if(key==='BACKUP_RESTORED'){
          backupMessage+=' · 已新增 '+pendingBackup.addTrips+' 趟行程、'+
            (pendingBackup.addOrders+(includeSimilar?pendingBackup.similar:0))+' 笔订单';
        }
        call('backupDiscard');pendingBackup=null;page=history.pop()||'backup';
      }
      sync();render();if(key.endsWith('FAIL'))showProblem(key);else toast(backupMessage);return;
    }
    if(key==='PREVIEW_SIZE'){viewfinder();return}
    if(key==='PREVIEW_UNAVAILABLE'){refresh(true);return}
    if(key==='HIDDEN'){if(cacheJob)cacheJob.stop=true;hidden=true;stopPlay();if(busy){cancelled=true;renderAbort?.abort()}return}
    if(key==='VISIBLE'){hidden=false;refresh(true);paint();return}
    if(key==='HOME'){await leave('home');return}
    if(key==='IMPORT_READY'){
      const points=readGPX(call('read'));const tr=new Track(points);
      const id=call('import',{points,meters:tr.meters,elapsed:tr.active,gaps:tr.gaps.length});
      sync();openTrip(id);return;
    }
    if(['PERMISSION_DENIED','GPS_OFF'].includes(key)){
      if(await ask('暂时无法开始记录',messages[key]+'。已有数据仍保存在本机。','查看系统设置'))call('settings',{gps:key==='GPS_OFF'});
      else showProblem(key);
    }else if(key.endsWith('FAIL')||key.endsWith('ERROR'))showProblem(key);
    else toast(messages[key]||key);
    refresh(true);
  }catch(e){
    log('system',messages[e.message]?e.message:'IMPORT_FAIL');trouble(e);
  }
};
window.addEventListener('resize',()=>{if(!hidden&&!busy){viewfinder();paint()}});
// Keep the instrument responsive even if fetching the next map tiles takes several seconds.
function liveCourse(){
  if(hidden||page!=='home'||busy||transfer)return;
  const canvas=$('liveCompass');if(!canvas)return;
  const driving=active?.state==='recording';
  let data;
  if(driving&&s.fix&&!live.pending){
    try{data=call('course')}catch{}
  }
  const degrees=data?.degrees;
  const empty=!driving?'已暂停':!data?'无定位':data.stopped?'低速':'待定';
  const label=reading(degrees,empty),key=label+(data?.gyro?'gyro':'');
  if(canvas.dataset.reading===key)return;
  canvas.dataset.reading=key;canvas.setAttribute('aria-label','行驶方向 '+label+(data?.gyro?'，陀螺仪辅助':''));
  const c=canvas.getContext('2d');c.clearRect(0,0,160,188);
  compass(c,80,76,73,Number.isFinite(degrees)?degrees*Math.PI/180:null,empty,'#52efd2');
}
setInterval(liveCourse,125);
setInterval(()=>refresh(),2000);
setInterval(()=>{
  if(!hidden&&active?.state==='recording'&&$('elapsed')&&page==='home')
    $('elapsed').textContent=clock(active.elapsed+performance.now()-renderTime);
},1000);
try{sync();render()}catch(e){root.innerHTML='<main><h1>记录</h1><p>无法读取行程，请检查本机存储后重试。STORAGE_ERROR</p></main>';trouble(e)}
