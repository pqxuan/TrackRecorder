import {textLengths} from './movie-style.js';
import {Track,clock,formatKm} from './track.js';
import {btn,icon,stamp,scrub,warning} from './ui.js';

// Geometry and cursor shared by the crop preview and its boundary controls.
function newSegment(line){
  let w=Infinity,e=-Infinity,n=Infinity,s=-Infinity;
  for(const p of line){
    w=Math.min(w,p.x);e=Math.max(e,p.x);n=Math.min(n,p.y);s=Math.max(s,p.y);
  }
  const scale=Math.min(286/Math.max(e-w,1e-10),106/Math.max(s-n,1e-10));
  const plot=line.map(p=>[+(160+(p.x-(w+e)/2)*scale).toFixed(2),+(70+(p.y-(s+n)/2)*scale).toFixed(2)]);
  return {line,plot,cursor:0,start:null,end:null};
}
function path(seg,from,to){
  let d='';
  for(let i=from;i<=to;i++){
    const move=i===from||seg.line[i].cut;
    if(!move&&String(seg.plot[i])===String(seg.plot[i-1]))continue;
    d+=(move?'M':'L')+seg.plot[i];
  }
  return d;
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

export function editor(line,plan){
  const seg=newSegment(line);
  const valid=plan&&plan.count===line.length&&ranges(plan,line.length);
  Object.assign(seg,valid?plan.marks:{start:0,end:line.length-1,hide:null,until:null});
  seg.cursor=seg.start;
  return seg;
}
// End points of the hidden interval are both excluded, including equal timestamps.
export function selection(seg,options){
  const {start,end,hide,until}=seg;
  const visible={...options};delete visible.styleBook;
  for(const key of Object.keys(textLengths))delete visible[key];
  return {count:seg.line.length,marks:{start,end,hide,until},options:visible};
}
export function ranges(plan,count){
  if(!plan?.marks||plan.count!==count)return null;
  const {start,end,hide,until}=plan.marks;
  if(!Number.isInteger(start)||!Number.isInteger(end)||start<0||end>=count||start>=end)return null;
  if(hide===null&&until===null)return [[start,end]];
  if(!Number.isInteger(hide)||!Number.isInteger(until)||hide<=start||until<hide||until>=end)return null;
  return [[start,hide-1],[until+1,end]];
}
export function retained(raw,line,plan){
  const keep=ranges(plan,line.length);
  if(!keep)throw Error('请检查保留起终点和隐藏区间');
  const {hide,until}=plan.marks;
  const out=new Track();
  let last=null,elapsed=0;
  for(const [start,end] of keep){
    let first=true;
    for(let i=start;i<=end;i++){
      const original=raw[line[i].rawIndex];
      if(!original||original.t!==line[i].t)throw Error('请重新选择保留范围');
      const {lat,lon,t,v,a}=original;
      if(hide!=null&&t>=line[hide].t&&t<=line[until].t)continue;
      // Start every retained piece from its own raw fix, never from the smoothed
      // anchor, heading, zoom or cumulative distance of a previously hidden fix.
      if(last)elapsed+=first?1:t-last.t;
      out.add({lat,lon,v,a,t:elapsed,cut:last?(first?'segment':line[i].cut):null});
      first=false;last=original;
    }
  }
  if(!out.line.some((p,i)=>i&&!p.cut&&p.t>out.line[i-1].t))
    throw Error('至少保留两个时间不同且连续的有效定位点');
  return out;
}
export function privacyPanel(seg,stored){
  const {line,start,end,hide,until}=seg;
  const keep=ranges(selection(seg,{}),line.length);
  const mark=(key,label,at)=>btn('cropMark:'+key,'<span>'+label+'<small>'+(at==null?'未选择':stamp(line[at].t))+'</small></span>','tonal');
  const step=(n,id,label)=>'<button class="icon" id="'+id+'" data-action="cropStep:'+n+'" aria-label="'+label+'">'+icon(n<0?'back':'next')+'</button>';
  return '<p class="caption">灰线为原始路线，彩线为计划保留的部分。拖动滑杆或逐点调整，先设保留范围，再按需裁掉中间一段。</p>'+
    '<section class="card stack"><div class="row"><h2>选择保留路段</h2>'+btn('cropReset','重置')+'</div>'+
    '<svg class="segmentMap" viewBox="0 0 320 140" role="img" aria-label="保留路段示意">'+
    '<g fill="none" stroke-linecap="round" stroke-linejoin="round"><path d="'+path(seg,0,line.length-1)+'" stroke="var(--muted)" stroke-width="3"/>'+
    (keep||[]).map(([a,b])=>'<path d="'+path(seg,a,b)+'" stroke="var(--primary)" stroke-width="5"/>').join('')+
    '<circle id="mileDot" r="11" stroke-width="2.5" stroke="var(--red)"/></g></svg>'+
    '<div class="row">'+step(-1,'milePrev','上一个定位点')+'<b id="mileNow"></b>'+step(1,'mileNext','下一个定位点')+'</div>'+
    '<input id="mileSeek" type="range" min="0" step="1" max="'+(line.length-1)+'" aria-label="选择保留或隐藏边界">'+
    '<div class="actions">'+mark('start','保留起点',start)+mark('end','保留终点',end)+'</div>'+
    '<div class="actions">'+mark('hide','隐藏开始',hide)+mark('until','隐藏结束',until)+'</div>'+
    (hide!==null||until!==null?btn('cropClear','清除中段'):'')+
    (keep?'':warning('区间未完成。隐藏开始和结束均须位于保留范围内。'))+'</section>'+
    '<p class="caption">隐藏区间包含两个边界。请多裁掉一段安全距离，尤其是往返经过同一个地点时。原始 GPX 始终包含完整位置和时间。</p>'+
    (stored?btn('copyResume',stored.retry?'用原设置重试分享副本':'查看已生成的分享副本','outline full'):'');
}
export function copyPanel(copy,pct){
  const {track,plan}=copy;
  const all=plan.marks.start===0&&plan.marks.end===plan.count-1&&plan.marks.hide===null;
  return '<canvas width="720" height="1280" class="preview" id="film"></canvas>'+scrub(track,pct,true)+
    '<div class="card stack"><h2>分享副本 · '+formatKm(track.meters)+' 公里</h2>'+
    '<p>保留时长 '+clock(track.duration)+' · 无地名、底图和原始时间。仅显示保留路段，已断开的轨迹不会连线。</p>'+
    (all?warning('尚未裁掉任何路段。如需隐藏住址，请返回调整范围。'):'')+
    '<p class="caption">路线形状仍可能暴露位置。请检查开头、中间和片尾总览，再决定是否分享。可返回导出页调整时长、颜色与镜头。</p>'+
    btn('back','调整范围','tonal full')+'</div>';
}
