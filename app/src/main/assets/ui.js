import {clock,formatKm,cuts} from './track.js';

const paths={
 expand:'M9 4H4v5M15 4h5v5M4 15v5h5M15 20h5v-5',
 receipt:"M5 3h14v18l-3-2-4 2-4-2-3 2ZM9 8h6M9 12h6",plus:"M12 5v14M5 12h14",
 pin:'M20 10c0 6-8 12-8 12S4 16 4 10a8 8 0 1 1 16 0ZM15 10a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
 road:'M6 4a3 3 0 1 1 0 6 3 3 0 0 1 0-6ZM18 14a3 3 0 1 1 0 6 3 3 0 0 1 0-6ZM9 7h7a2.5 2.5 0 0 1 0 5H8a2.5 2.5 0 0 0 0 5h7',
 target:'M12 1v4m0 14v4M1 12h4m14 0h4M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0ZM14 12a2 2 0 1 1-4 0 2 2 0 0 1 4 0Z',
 settings:'M10 2h4l.7 2.5 2 .9 2.4-1.1 2 3.4-1.9 1.9.3 2.4-.3 2.4 1.9 1.9-2 3.4-2.4-1.1-2 .9L14 22h-4l-.7-2.5-2-.9-2.4 1.1-2-3.4 1.9-1.9-.3-2.4.3-2.4-1.9-1.9 2-3.4 2.4 1.1 2-.9Z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
 back:'M20 12H4m7-7-7 7 7 7',next:'m9 5 7 7-7 7',play:'M7 4v16l13-8Z',pause:'M8 5v14m8-14v14',
 stop:'M5 5h14v14H5z',record:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
 alert:'M12 3 2 21h20L12 3Zm0 6v5m0 3v.5',offline:'M2 2l20 20M8 5a15 15 0 0 1 14 3M2 8l2-1m2 5a9 9 0 0 1 4-2m-1 6a5 5 0 0 1 6 0m-3 4v.1',
 export:'M12 15V3m-5 5 5-5 5 5M4 14v6h16v-6',import:'M12 3v12m-5-5 5 5 5-5M4 15v5h16v-5',
 trash:'M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15m-8 4v7m4-7v7',
 video:'M3 6h13v12H3zM16 10l5-3v10l-5-3',help:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M9 9a3 3 0 1 1 5 2l-2 2v1m0 3v.1',
 check:'m4 12 5 5L20 6',time:'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M12 6v6l4 2'
};
export const icon=k=>k?'<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="'+paths[k]+'"/></svg>':'';
export const esc=s=>String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
export const btn=(cmd,text,cls='',symbol='')=>'<button data-action="'+cmd+'" class="'+cls+'">'+icon(symbol)+text+'</button>';
export const ib=(cmd,text,symbol,cls='')=>'<button data-action="'+cmd+'" class="icon '+cls+'" aria-label="'+text+'">'+icon(symbol)+'</button>';
export const date=t=>new Date(t).toLocaleDateString('zh-CN',{year:'numeric',month:'2-digit',day:'2-digit'});
export const time=t=>new Date(t).toTimeString().slice(0,8);
export const stamp=t=>date(t)+' '+time(t);
export const period=t=>stamp(t.started)+' – '+(date(t.started)===date(t.updated)?time(t.updated):stamp(t.updated));
export const names={recording:'正在记录',paused:'已暂停',interrupted:'录制已中断',saved:'已保存'};
export const gps=s=>!s.fine?'未授权':!s.gps?'定位已关闭':s.fix?'定位正常':s.starting?'正在获取定位':'暂时无定位';
export const warning=(msg,cmd,label)=>'<div class="warning"><div class="line">'+icon('alert')+'<span>'+msg+'</span></div>'+(cmd?btn(cmd,label):'')+'</div>';
export const offline=s=>s.online?'':'<p class="line caption">'+icon('offline')+'离线，轨迹仍保存到本机</p>';
export const tag=(label,symbol='')=>'<span class="tag">'+icon(symbol)+label+'</span>';
export const tabs=(key,items,selected)=>'<div class="switcher">'+Object.entries(items).map(([k,v])=>btn(key+':'+k,v,String(selected)===k?'selected':'')).join('')+'</div>';
export const metrics=t=>'<div class="stats"><div><span>累计里程</span><b>'+formatKm(t?.meters||0)+'<em>公里</em></b></div><div><span>有效记录时长</span><b id="elapsed">'+clock(t?.elapsed||0)+'</b></div></div>';
export function shell(page,title,active,body,tools='',foot='',rides=true){
  const root=['home','trips','orders'].includes(page);
  let banner='';
  if(active)banner=btn('home','<span class="line">'+icon({recording:'record',paused:'pause',interrupted:'alert'}[active.state])+
    names[active.state]+'</span>'+(page==='home'?'<span>'+time(active.started)+' 开始</span>':'返回记录页 '+icon('next')),'banner '+active.state);
  return '<header class="'+(root?'':'sub')+'">'+(root?'':ib('back','返回','back'))+'<h1>'+title+'</h1>'+tools+
    (root?ib('settings','设置','settings'):'')+'</header>'+banner+'<main class="'+page+'">'+body+'</main>'+foot+
    (root?'<nav>'+(rides?['home','trips','orders']:['home','trips']).map((k,i)=>btn(k,'<span>'+icon(['record','road','receipt'][i])+'</span>'+['记录','行程','订单'][i],page===k?'selected':'')).join('')+'</nav>':'');
}
export function atlas(has,empty,live=false){
  return '<div class="atlas">'+(has?'<canvas id="map" width="720" height="720"></canvas><span id="mapHint" class="tag" hidden></span>'+
    (live?'<canvas id="liveCompass" width="160" height="188" role="img" aria-label="行驶方向待定"></canvas>':'')+
    ib('center','回到跟拍位置','target','white'):'<div class="radar">'+icon('pin')+'<span>'+empty+'</span></div>')+'</div>';
}
export const interrupted={
  EXIT_CRASH:'系统记录到应用崩溃',EXIT_ANR:'系统记录到应用无响应',EXIT_MEMORY:'系统因内存不足结束应用',
  EXIT_PERMISSION:'权限变更使应用退出',EXIT_REQUESTED:'系统记录到停止应用的请求',
  SERVICE_STOPPED:'记录服务被中断',PERMISSION_DENIED:'精确定位权限不可用',
  START_FAIL:'记录服务启动失败',STORAGE_ERROR:'保存轨迹时发生存储错误'
};
export function home(s,t,skip,automation=''){
  let extra='',actions='';
  if(s.fault)extra=warning('存储异常，暂时无法确认写入。请检查手机空间后重新打开。','logs','帮助与诊断');
  else if(t?.state==='interrupted'){
    extra='<div class="warning"><h2>找回上次行程</h2><p>已保存 '+formatKm(t.meters)+' 公里 · '+(t.last?'最后定位 '+stamp(t.last):'尚无定位点')+
      '</p><p>最后保存 '+stamp(t.updated)+'</p><p>'+(interrupted[t.reason]||'录制已中断，原因无法确定')+
      '。中断期间没有轨迹，继续后会另起一段。</p>'+btn('related:'+t.id,'查看诊断')+'</div>';
    actions=btn('start','继续这趟','primary','play')+btn('finish','保存已录路段','outline');
  }else if(t){
    const paused=t.state==='paused';
    if(paused)extra='<p class="caption">暂停于 '+stamp(t.updated)+(t.last?' · 最后定位 '+time(t.last):' · 尚无定位点')+'</p>';
    actions=btn(paused?'start':'pause',paused?'继续记录':'暂停','primary',paused?'play':'pause')+btn('finish','结束并保存','outline danger','stop');
  }else{
    if((s.restricted||s.low)&&!skip)extra='<div class="warning">检测到'+(s.low?'省电模式':'后台限制')+'，息屏后可能影响记录。<div class="row wrap">'+btn('system','查看系统设置')+btn('dismiss','暂不调整')+'</div></div>';
    actions=btn('start',s.starting?'正在启动…':s.drive==='ready'?'立即手动开始':'开始记录','primary','record');
  }
  if(s.failure&&!s.fault&&t?.state!=='interrupted')extra+=warning('记录服务未能持续运行，已有数据保留在本机。'+esc(s.failure),'errors:'+s.failure,'查看诊断');
  if(!s.notice&&t?.state==='recording')extra+=warning('通知未开启，仍在记录。可到系统设置开启通知。','system','查看系统设置');
  const recording=t?.state==='recording',waiting=recording&&s.waitSec!=null&&s.gps&&s.fine;
  const stale=recording&&s.staleSec!=null;
  const loc=waiting?'正在获取定位 · '+s.waitSec+' 秒':(!recording&&s.fine&&s.gps?'定位已开启':gps(s));
  let hint='';
  if(waiting){
    const satellites=s.satellites==null?'':' · 可见卫星 '+s.satellites+' 颗';
    hint='<p class="caption">'+(t.count?'正在等待本段首点':'尚未写入定位点')+satellites+'</p>';
    if(s.waitSec>=15)hint+=warning('仍在等待 GPS 定位。室内或遮挡可能影响接收，建议在开阔处测试。');
  }else if(stale){
    hint=warning('已 '+s.staleSec+' 秒没有新定位'+(t.last?'，最后定位 '+time(t.last):'')+'。记录仍在运行，恢复后另起一段。');
  }
  const preview=s.filming&&s.preview&&s.previewReady;
  const ratio=Number.isFinite(s.previewAspect)&&s.previewAspect>1?s.previewAspect:16/9;
  const viewer=preview?'<div class="atlas" id="viewfinder" style="--frame-ratio:'+ratio+'" role="img" aria-label="横版实时录像与行程仪表"><span>正在连接相机…</span></div>':'';
  const cameraTools=s.filming?(s.previewReady?
    '<div class="cameraTools">'+tabs('liveMode',{map:'地图',video:'实景'},preview?'video':'map')+
    (preview?btn('liveWide',s.landscape?'自动方向':'锁定横屏','tonal')+ib('liveFull','横屏全屏预览','expand','tonal'):'')+'</div>':
    (s.preview?'<p class="caption">当前录像无法预览，已显示地图。录像仍在继续。</p>':'')):'';
  return '<div class="homeScroll">'+viewer+'<div class="homeInfo">'+cameraTools+automation+'<div class="row status wrap"><span class="line">'+icon(s.fine&&s.gps&&!stale?'target':'alert')+loc+'</span>'+
    (!t?tag(['ready','starting'].includes(s.drive)?'自动待命':'手动模式'):tag((s.drive==='driving'?'自动':'手动')+' · 已存 '+t.count+' 点'))+'</div>'+offline(s)+hint+extra+'</div>'+
    (preview?'':atlas(t?.count>0,t?.state==='recording'?'等待 GPS 定位':t?'暂无定位点':'开始记录后显示当前位置',true))+
    '</div><div class="driveBar">'+metrics(t)+'<div class="actions">'+actions+'</div></div>';
}
export function trips(list,trash){
  let group='',html='';
  for(const t of list){
    const active=t.state!=='saved',d=active?'未结束 · '+date(t.started):date(t.started);
    if(d!==group){html+='<h3 class="group">'+d+'</h3>';group=d}
    html+=btn((trash?'restore:':active?'home:':'detail:')+t.id,
      '<span class="grow"><b>'+time(t.started).slice(0,5)+' · '+formatKm(t.meters)+' 公里</b>'+
      '<small>'+clock(t.elapsed)+(t.gaps?' · '+t.gaps+' 处断段':'')+(t.job==='retry'?' · 导出待重试':'')+'</small>'+
      (date(t.started)!==date(t.updated)?'<small>'+(active?'更新至 ':'至 ')+stamp(t.updated)+'</small>':'')+'</span>'+
      tag(trash?'恢复':names[t.state]),'trip',active?'record':'road');
  }
  return html||'<div class="empty">'+icon('road')+'<h2>'+(trash?'没有最近删除的行程':'还没有行程')+'</h2>'+
    (trash?'':'<p class="caption">保存第一趟行程后，就能在这里回放和导出。</p>'+btn('home','去记录','tonal')+btn('choose','导入 GPX','','import'))+'</div>';
}
export function scrub(track,pct,movie=false){
  const gaps=track.gaps.map(g=>'<i style="left:'+(.065+.81*(g.from-track.start)/(track.duration||1))*100+
    '%;width:'+81*(g.to-g.from)/(track.duration||1)+'%"></i>').join('');
  return '<div class="controls"><div class="scrub"><input id="seek" aria-label="回放进度" type="range" min="0" max="10000" value="'+Math.round(pct*10000)+'"><div class="gaps">'+gaps+'</div></div>'+
    '<div class="row wrap">'+btn('play','<span id="playText">'+(movie?'预览 5 秒':'播放')+'</span>','tonal','play')+
    '<span id="position"></span></div></div>';
}
function sessionNotice(t,sessions){
  if(!t.count)return warning('本次记录没有收到定位，已保存记录时长。','quality','查看记录质量');
  const last=sessions[sessions.length-1];
  const tail=last?.tailMs;
  if(tail>15000){
    const end=last.outcome==='pause'?'暂停':'结束';
    return warning('最后定位 '+time(t.last)+'，到'+end+'前有 '+clock(tail)+' 没有新点。回放和视频止于最后定位。','quality','查看记录质量');
  }
  if(sessions.some(r=>r.durationMs!=null&&r.firstMs==null))
    return warning('有记录段未收到任何定位，无法还原该段路线。','quality','查看记录质量');
  if(sessions.some(r=>r.tailMs>15000))
    return warning('有记录段在暂停前超过 15 秒没有新定位。','quality','查看记录质量');
  return '';
}
export function detail(t,track,pct,s,sessions=[]){
  const okay=track.line.length>0,notice=sessionNotice(t,sessions);
  return '<p class="caption">'+period(t)+'</p>'+metrics(t)+offline(s)+notice+atlas(okay,'没有可回放的有效定位')+
    (okay?scrub(track,pct):'')+(track.gaps.length?'<details><summary>'+track.gaps.length+' 处断段 · 查看详情</summary>'+
    track.gaps.map(g=>'<p class="caption">'+stamp(g.from)+' – '+stamp(g.to)+' · '+cuts[g.cut]+'</p>').join('')+'</details>':'')+
    (okay?btn('export',t.job==='retry'?'导出视频 · 用原设置重试':'导出视频','primary full','video'):'')+
    (okay?btn('dash','录像合成','tonal full','video'):'')+
    (t.count?btn('gpx','导出原始 GPX','outline full','export'):'')+(notice?'':btn('quality','记录质量','full','time'));
}
