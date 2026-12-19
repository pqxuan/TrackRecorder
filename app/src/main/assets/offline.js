import {tileRefs,decode,online} from './tiles.js';
import {camera} from './scene.js';
import {W,H,FPS} from './movie.js';
import {btn,stamp,warning} from './ui.js';
import {formatKm} from './track.js';

// Plan exactly the same views as movie.encode, including opening and closing shots.
export function coverage(track,opts,keys,aspect){
  const needed=new Set(),missing=new Set(),gaps=[];
  const count=Math.round(opts.seconds*FPS);
  const check=view=>{
    if(opts.private)return false;
    let gap=false;
    for(const {key} of tileRefs(view)){
      needed.add(key);
      if(!keys.has(key)){missing.add(key);gap=true}
    }
    return gap;
  };
  for(let i=0;i<count;i++){
    const pct=i/(count-1);
    if(check(camera(track.frame(pct,opts),W,H))){
      const prior=gaps[gaps.length-1];
      if(prior&&prior.end===i)prior.end++;
      else gaps.push({start:i,end:i+1});
    }
    if(aspect){
      const h=Math.round(W*aspect);
      check(camera(track.frame(pct,{...opts,aspect:h/W}),W,h));
    }
  }
  return {needed,missing,gaps,count};
}
export function encodeBytes(data){
  const bytes=new Uint8Array(data);
  let text='';
  for(let i=0;i<bytes.length;i+=8192)text+=String.fromCharCode(...bytes.subarray(i,i+8192));
  return btoa(text);
}
export async function download(keys,write,progress,stopped,get=online){
  let ok=0,failed=0,consecutive=0;
  for(const key of keys){
    if(stopped())break;
    let data;
    try{
      data=await get(key);
      if(!data.byteLength)throw Error('MAP_LOAD');
      await decode(key,data);
    }catch{
      failed++;consecutive++;progress(ok,failed);
      if(consecutive>=3)break;
      continue;
    }
    if(stopped())break;
    write(key,encodeBytes(data));ok++;consecutive=0;progress(ok,failed);
  }
  return {ok,failed};
}
export function areaPanel({areas,size},trips){
  const mb=n=>(n/1048576).toFixed(2)+' MiB';
  const total='<div class="card"><h2>本机底图 · '+mb(size)+'</h2><p class="caption">上限 256 MiB。相邻行程可共用底图。删除缓存只清理不再共用的部分。</p></div>';
  const items=areas.map(r=>{
    const linked=trips.some(t=>t.id===r.id);
    return '<section class="card"><h3>'+stamp(r.started)+' · '+formatKm(r.meters)+' 公里</h3>'+
      '<p class="caption">沿线至 '+stamp(r.ended)+'<br>缓存于 '+stamp(r.updated)+'</p>'+
      '<p>'+(r.ready===r.expected?'已缓存':'待补齐')+' · '+r.ready+' / '+r.expected+' 张 · '+mb(r.size)+'</p>'+
      '<div class="row wrap">'+(linked?btn('detail:'+r.id,'查看行程','tonal'):'<small>原行程已移除</small>')+
      btn('cacheRemove:'+r.id,'删除缓存','danger','trash')+'</div></section>';
  }).join('');
  return total+(items||'<div class="empty"><h2>暂无离线地图</h2><p>从已保存的行程进入「导出视频」，选择缓存沿线底图。</p></div>')+
    '<small>只缓存主动选择的行程周边和视频镜头所需区域。缓存范围可能反映出行地点，不会加入迁移备份。</small>';
}
export function gapList({gaps}){
  if(!gaps.length)return '<p>当前成片全部帧已有底图</p>';
  const ranges=gaps.map(({start,end})=>'<li>第 '+(Math.floor(10*start/FPS)/10).toFixed(1)+' 至 '+
    (Math.ceil(10*end/FPS)/10).toFixed(1)+' 秒</li>').join('');
  return '<details><summary>成片有 '+gaps.length+' 段缺少离线底图</summary><ol class="caption">'+ranges+'</ol></details>';
}
export function cachePanel(plan,online,progress){
  const ready=plan.needed.size-plan.missing.size;
  const progressBar=progress?'<progress class="full" max="'+progress.total+'" value="'+progress.done+'" id="mapProgress"></progress>'+
    '<p id="cacheLabel">已下载 '+progress.done+' / '+progress.total+'</p>'+btn('cacheStop','停止下载','outline full'):'';
  return '<section class="card"><h3>沿线离线地图</h3><p>已缓存 '+ready+' / '+plan.needed.size+' 张</p>'+gapList(plan)+
    (progressBar||(plan.missing.size?(online?btn('cacheStart','缓存沿线底图 · 缺 '+plan.missing.size+' 张','tonal full','import'):
    warning('缺少底图，请联网后补齐。')):'<p>当前镜头的底图已缓存</p>'))+btn('areas','管理离线地图','full')+'</section>';
}
