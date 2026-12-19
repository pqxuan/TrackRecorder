import {btn,esc,icon,names,stamp,time,warning} from './ui.js';
import {distance,today,validDay} from './orders.js';
import {Track,clock} from './track.js';

// Local calendar days, including trips that pass midnight. Never use the time of a later edit.
export function matchesDay(t,day){
  if(!validDay(day)||!['saved','recording','paused','interrupted'].includes(t.state)||t.count<2||!Number.isFinite(t.last))return false;
  return today(new Date(t.started))<=day&&today(new Date(t.last))>=day;
}
export function segmentTrips(list,day){
  const trips=list.filter(t=>matchesDay(t,day));
  const intro='<p class="caption">'+esc(day)+' · 可选已保存或未结束的行程。跨日行程会显示完整时间。</p>';
  return intro+(trips.length?trips.map(t=>btn('mileTrip:'+esc(t.id),
    '<span class="grow"><b>'+stamp(t.started)+'</b><small>至 '+stamp(t.last)+'</small>'+
    '<small>'+names[t.state]+' · '+t.count+' 个原始点</small></span>'+icon('next'),'trip','road')).join(''):
    '<div class="empty">'+icon('road')+'<h2>当天暂无可选行程</h2><p>需要至少两个定位点。也可以返回手填订单里程。</p></div>');
}

// Read in batches, without opening the detail page or writing its derived distance back.
export function readLine(trip,read){
  const track=new Track();
  for(let n=0;n<trip.count;){
    const batch=read(n);
    if(!batch.length)throw Error('STORAGE_ERROR');
    for(const fix of batch){
      track.add(fix);
      if(++n===trip.count)break;
    }
  }
  return track.line;
}

// Use the same filtered cumulative distance as playback. Never join fixes across a cut.
export function measure(line,start,end){
  if(!line[start]||!line[end])return {error:'拖动滑块，分别标记这笔订单的起点和终点。'};
  if(start>=end||line[start].t>=line[end].t)return {error:'终点时间需要晚于起点，请重新标记。'};
  let gaps=0;
  for(let i=start+1;i<=end;i++)if(line[i].cut)gaps++;
  if(gaps===end-start)return {error:'所选范围只有断段，无法估算。请改选起止点或手填里程。'};
  const meters=Math.round(line[end].meters-line[start].meters);
  if(!Number.isSafeInteger(meters)||meters<0||meters>99999999)return {error:'所选里程超出可填写的范围。'};
  return {meters,gaps,elapsed:line[end].t-line[start].t};
}

// Copy the array of accepted samples. New GPS points only extend live.line.
// Keep the original indexes fixed until an explicit request to include newer fixes.
export function snapshot(live,source,prior=null){
  const seg=newSegment(live.slice());
  seg.source=source;
  seg.cursor=seg.line.length-1;
  if(prior){
    if(source!==prior.source||seg.line[prior.line.length-1]!==prior.line[prior.line.length-1])return null;
    seg.start=prior.start;seg.end=prior.end;
  }
  return seg;
}
export function newSegment(line){
  let w=Infinity,e=-Infinity,n=Infinity,s=-Infinity;
  for(const p of line){
    w=Math.min(w,p.x);e=Math.max(e,p.x);n=Math.min(n,p.y);s=Math.max(s,p.y);
  }
  const scale=Math.min(286/Math.max(e-w,1e-10),106/Math.max(s-n,1e-10));
  const plot=line.map(p=>[+(160+(p.x-(w+e)/2)*scale).toFixed(2),+(70+(p.y-(s+n)/2)*scale).toFixed(2)]);
  return {line,plot,cursor:0,start:null,end:null};
}
export function path(seg,from,to){
  let d='';
  for(let i=from;i<=to;i++){
    const move=i===from||seg.line[i].cut;
    if(!move&&String(seg.plot[i])===String(seg.plot[i-1]))continue;
    d+=(move?'M':'L')+seg.plot[i];
  }
  return d;
}
function diagram(seg,valid){
  const {line,start,end,plot}=seg;
  const pin=(i,label)=>i==null?'':'<g transform="translate('+plot[i].join(' ')+')">'+
    '<circle r="10" fill="var(--primary)"/><text y="3.5" text-anchor="middle" fill="var(--on-primary)" font-size="10">'+label+'</text></g>';
  return '<svg class="segmentMap" role="img" aria-label="路线示意，断段不连线" viewBox="0 0 320 140">'+
    '<g stroke-linecap="round" stroke-linejoin="round" fill="none"><path d="'+path(seg,0,line.length-1)+'" stroke="var(--muted)" stroke-width="2.7"/>'+
    (valid?'<path d="'+path(seg,start,end)+'" stroke="var(--primary)" stroke-width="5"/>':'')+
    '</g>'+pin(start,'起')+pin(end,'终')+
    '<circle id="mileDot" r="12" stroke-width="2.5" fill="none" stroke="var(--red)"/></svg>';
}
export function localSecond(t){
  return today(new Date(t))+'T'+time(t);
}

// The input is precise to one second. Do not synthesize a position inside a gap.
export function locateSecond(line,value){
  value=value.replace(/(\d\d:\d\d:\d\d)\.0{1,3}$/,'$1');
  if(!/^\d{4}-\d\d-\d\dT\d\d:\d\d(:\d\d)?$/.test(value))return {error:'请填写本地日期和时间。'};
  const target=Date.parse(value);
  if(!Number.isFinite(target)||localSecond(target)!==(value.length===16?value+':00':value))
    return {error:'这个本地时间无效，请核对。'};
  const second=i=>Math.floor(line[i].t/1000)*1000;
  if(!line.length||target<second(0)||target>second(line.length-1))return {error:'该时间超出可选范围，请核对日期和时刻。'};
  let lo=0,hi=line.length-1;
  while(lo<hi){
    const mid=(lo+hi)>>1;
    if(second(mid)<target)lo=mid+1;
    else hi=mid;
  }
  if(second(lo)===target)return {index:lo};
  if(line[lo].cut)return {error:'该时间位于 '+stamp(line[lo-1].t)+' 到 '+stamp(line[lo].t)+' 的断段内。请选有定位的时刻。'};
  return {index:target-line[lo-1].t<=line[lo].t-target?lo-1:lo};
}
export function timeField(value){
  return '<label class="orderFields">本地日期和时间<input id="mileWhen" type="datetime-local" step="1" value="'+esc(value)+'"></label>';
}
export function moveCursor(seg,idx,find){
  seg.cursor=Math.max(0,Math.min(idx,seg.line.length-1));
  const [x,y]=seg.plot[seg.cursor],label=stamp(seg.line[seg.cursor].t);
  const slider=find('mileSeek'),dot=find('mileDot');
  dot.setAttribute('cx',x);dot.setAttribute('cy',y);
  slider.value=seg.cursor;slider.setAttribute('aria-valuetext',label);
  find('mileNow').textContent=label;
  find('milePrev').disabled=seg.cursor===0;
  find('mileNext').disabled=seg.cursor===seg.line.length-1;
}
export function segmentPanel(seg,active){
  const {line,start,end}=seg,first=line[0],last=line[line.length-1];
  const result=measure(line,start,end);
  const bounds='<div class="row wrap"><small>'+time(first.t)+'</small><small>'+time(last.t)+'</small></div>';
  const control=(dir,key,label)=>'<button class="icon" id="'+key+'" data-action="mileStep:'+dir+'" aria-label="'+label+'">'+icon(dir<0?'back':'next')+'</button>';
  const mark=(index,side,title)=>btn('mileMark:'+side,'<span>设为'+title+'<small>'+(index==null?'未选择':stamp(line[index].t))+'</small></span>','tonal');
  const current=seg.source&&active?.id===seg.source;
  const heading=seg.source?'<div class="row wrap segmentSource"><span class="grow">取至 '+stamp(last.t)+
    '<small>选段范围固定，已标记的起止点不会随新定位移动。</small></span>'+
    (current&&active.state==='recording'?btn('mileLatest','查看最新点','tonal'):'')+'</div>':'';
  const body=heading+'<section class="card"><div class="row wrap"><h2>轨迹示意</h2>'+
    btn('mileTime','按时间找','tonal','time')+btn('mileReset','重选')+'</div>'+
    diagram(seg,!result.error)+'<div class="row">'+control(-1,'milePrev','上一个定位点')+
    '<b id="mileNow"></b>'+control(1,'mileNext','下一个定位点')+'</div>'+
    '<input type="range" aria-label="选择定位点" id="mileSeek" min="0" max="'+(line.length-1)+'" step="1">'+bounds+
    '<div class="actions">'+mark(start,'start','起点')+mark(end,'end','终点')+'</div></section>'+
    (result.error?'<p role="status">'+result.error+'</p>':
    '<section class="card income"><span>所选 GPS 里程</span><strong>'+distance(result.meters)+'</strong>'+
    '<small>起止时间跨度 '+clock(result.elapsed)+'</small></section>'+
    (result.gaps?warning('含 '+result.gaps+' 处断段，未计入断段之间的距离，估算可能偏短。'):''))+
    '<p class="caption">请排除等单、空驶等路段。只将里程填入订单，保存前仍可手动修改。</p>';
  const action=result.error?(start==null?'请标记起点':end==null?'请标记终点':'请调整选段'):
    '填入 '+distance(result.meters)+(result.gaps?' · 含 '+result.gaps+' 处断段':'');
  const foot='<div class="foot"><button data-action="mileApply" class="primary full"'+(result.error?' disabled':'')+'>'+action+'</button></div>';
  return {body,foot};
}
