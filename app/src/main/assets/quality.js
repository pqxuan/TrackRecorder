import {clamp,clock,cuts} from './track.js';
import {btn,esc,stamp,time} from './ui.js';

function timing(values){
  if(!values.length)return {median:null,p95:null,max:null};
  values.sort((a,b)=>a-b);
  const half=values.length/2;
  return {median:values.length%2?values[Math.floor(half)]:(values[half-1]+values[half])/2,
    p95:values[Math.ceil(values.length*.95)-1],max:values[values.length-1]};
}

// Use raw samples. Pauses, explicit interruptions and foreign GPX boundaries are not GPS latency.
export function assess(raw,sessions=[],trip=null){
  let prev,off=0,screenKnown=0,saving=0,saverKnown=0,batteryFirst=null,batteryLast=null,
    tempMax=null,powerSamples=0,plugged=0,weak=0,pauses=0,interruptions=0,lost=0;
  const intervals=[],dark=[],hours=[],breaks=[];
  for(const p of raw){
    const local=new Date(p.t);
    const hour=p.t-local.getMinutes()*60000-local.getSeconds()*1000-local.getMilliseconds();
    if(hours[hours.length-1]?.hour!==hour)hours.push({hour,first:p.t,last:p.t,count:0,off:0,known:0,max:null});
    const row=hours[hours.length-1];
    row.count++;row.last=p.t;
    if(p.screenOff!=null){screenKnown++;off+=p.screenOff;row.known++;row.off+=p.screenOff}
    if(p.saver!=null){saverKnown++;saving+=p.saver}
    if(p.battery!=null){if(batteryFirst==null)batteryFirst=p.battery;batteryLast=p.battery}
    if(p.temp!=null)tempMax=Math.max(tempMax??-Infinity,p.temp/10);
    if(p.plugged!=null){powerSamples++;plugged+=p.plugged}
    if(p.a>65)weak++;
    if(prev){
      const dt=p.t-prev.t;
      if(p.cut){
        if(p.cut==='pause')pauses++;
        if(p.cut==='crash')interruptions++;
        if(p.cut==='lost')lost++;
        breaks.push({from:prev.t,to:p.t,cut:p.cut});
      }
      if(dt>0&&(!p.cut||p.cut==='lost')){
        intervals.push(dt);row.max=Math.max(row.max||0,dt);
        if(p.screenOff===1&&prev.screenOff===1)dark.push(dt);
      }
    }
    prev=p;
  }
  // On older device recordings the wall-clock differences may include pauses.
  // Never infer them from a GPX import or include estimates in the exported metrics.
  const legacy=!sessions.length&&screenKnown&&trip ? {
    head:raw[0].t-trip.started,tail:trip.updated-raw[raw.length-1].t
  }:null;
  return {sessions,legacy,total:raw.length,screenKnown,off,saving,saverKnown,batteryFirst,batteryLast,tempMax,plugged,powerSamples,
    weak,pauses,interruptions,lost,all:timing(intervals),dark:timing(dark),hours,breaks};
}

function sessionSummary(rows){
  if(!rows.length)return null;
  const max=values=>values.length?values.reduce((a,b)=>Math.max(a,b)):null;
  const empty=rows.filter(r=>r.firstMs==null && r.durationMs!=null);
  const tails=rows.map(r=>r.tailMs).filter(ms=>ms!=null);
  const resumed=rows.filter(r=>!r.initial&&r.firstMs!=null);
  return {
    segments:rows.length,
    firstFixMs:rows.find(r=>r.initial)?.firstMs??null,
    maxResumeWaitMs:max(resumed.map(r=>r.firstMs)),
    noFixSegments:empty.length,
    maxNoFixSegmentMs:max(empty.map(r=>r.durationMs)),
    lastTailMs:rows[rows.length-1].tailMs??null,
    maxTailMs:max(tails),
    tailsOver15s:tails.filter(ms=>ms>15000).length,
    unknownEnds:rows.filter(r=>r.durationMs==null).length
  };
}

// Explicit allow-list. Timestamps, route, identifiers and per-hour observations never go into this report.
export function report(q){
  const stats=({median,p95,max})=>({medianMs:median,p95Ms:p95,maxMs:max});
  return {format:'roadlog-quality-v2',acquisition:sessionSummary(q.sessions),samples:q.total,screenKnown:q.screenKnown,nonInteractive:q.screenKnown?q.off:null,
    saverKnown:q.saverKnown,powerSaveSamples:q.saverKnown?q.saving:null,weakAccuracySamples:q.weak,
    pauses:q.pauses,interruptions:q.interruptions,signalGaps:q.lost,
    intervals:stats(q.all),nonInteractiveIntervals:stats(q.dark),
    batteryFirstPct:q.batteryFirst,batteryLastPct:q.batteryLast,peakBatteryC:q.tempMax,
    powerReadings:q.powerSamples,pluggedReadings:q.powerSamples?q.plugged:null};
}

const seconds=ms=>ms==null?'—':+(ms/1000).toFixed(3)+' 秒';
const item=(k,v)=>'<div class="row wrap"><span class="caption">'+k+'</span><b>'+v+'</b></div>';
const fraction=(n,d)=>d?n+' / '+d:'无法检测';
const stats=(label,r)=>'<div class="card"><h3>'+label+'</h3>'+item('中位间隔',seconds(r.median))+
  item('95% 的间隔不超过',seconds(r.p95))+item('最长相邻间隔',seconds(r.max))+'</div>';
function acquisitionCard(q){
  const intro='<div class="card"><h3>首点等待与收尾</h3>';
  const data=sessionSummary(q.sessions);
  if(!data){
    if(!q.legacy)return intro+'<p class="caption">缺少分段计时，无法判断录制前后有多久没有定位。</p></div>';
    const estimate=v=>v>=0?'约 '+seconds(Math.round(v/1000)*1000):'无法检测';
    return intro+item('开始至首次定位',estimate(q.legacy.head))+item('末点至记录结束',estimate(q.legacy.tail))+
      '<p class="caption">旧版按时刻差估算，可能包含暂停或时钟偏差，不计入导出统计。</p></div>';
  }
  const body=q.sessions.map((row,i)=>{
    const start=row.initial?'开始记录':'继续记录';
    const end={pause:'暂停',save:'保存',interrupted:'中断'}[row.outcome]||'未结束';
    const note=row.firstMs==null
      ? '未收到定位'+(row.durationMs==null?'':' · 等待 '+seconds(row.durationMs))
      : '首点等待 '+seconds(row.firstMs)+' · 末点至'+end+' '+seconds(row.tailMs);
    return '<p class="caption">第 '+(i+1)+' 段 · '+start+' → '+end+'<br>'+note+'</p>';
  }).join('');
  const warning=data.noFixSegments||data.tailsOver15s
    ?'<p class="warning">有整段未定位或末点后超过 15 秒未收到新点。缺测期间没有补画路线。</p>':'';
  return intro+item('首次记录等到首点',seconds(data.firstFixMs))+
    item('继续后最长等待',seconds(data.maxResumeWaitMs))+
    item('各段末点后最长无新点',seconds(data.maxTailMs))+
    item('整段未定位',data.noFixSegments+' 段')+item('途中失联后恢复',q.lost+' 次')+warning+
    '<details><summary>分段计时 · '+data.segments+' 段</summary>'+body+'</details>'+
    '<p class="caption">按应用写入计时，暂停期间不计入。横线表示未测得，意外中断的结束时间未知。</p></div>';
}
export function qualityPanel(q,canJump){
  const unknown='无法检测';
  const hours=q.hours.map(row=>{
    const label=stamp(row.hour).slice(5,-3);
    const value='<span class="grow"><b>'+esc(label)+'</b><small>息屏点 '+fraction(row.off,row.known)+
      ' · 最长间隔 '+seconds(row.max)+'</small></span><span>'+row.count+' 点</span>';
    return canJump?btn('sample:'+row.first,value,'setting'):'<div class="setting">'+value+'</div>';
  }).join('');
  const reasons=q.breaks.map(g=>{
    const value='<span class="grow">'+esc(cuts[g.cut]||'分段')+'<small>'+stamp(g.from)+' – '+
      (new Date(g.from).toDateString()===new Date(g.to).toDateString()?time(g.to):stamp(g.to))+'</small></span>'+
      '<b>'+clock(g.to-g.from)+'</b>';
    return canJump?btn('sample:'+Math.floor((g.from+g.to)/2),value,'setting'):'<div class="setting">'+value+'</div>';
  }).join('');
  return '<div class="card"><h2>'+q.total+' 个原始定位点</h2>'+
    item('息屏点 / 状态已知点',fraction(q.off,q.screenKnown))+item('省电模式点 / 状态已知点',fraction(q.saving,q.saverKnown))+
    item('定位精度差于 65 米',q.weak+' 点')+
    '<p class="caption">息屏按收到定位时的系统非交互状态统计。无读数的时段无法判断屏幕状态。</p></div>'+
    acquisitionCard(q)+stats('全部采样',q.all)+stats('相邻两点均息屏',q.dark)+
    '<p class="caption">按原始定位时间计算，包含失联后恢复的间隔，不计暂停、中断或未知分段。无相邻数据时显示横线。</p>'+
    '<div class="card"><h3>电池观测</h3>'+
    item('最早与最晚电量',q.batteryFirst==null?unknown:q.batteryFirst+'% → '+q.batteryLast+'%')+
    item('外接供电 / 采样次数',fraction(q.plugged,q.powerSamples))+
    item('最高电池温度',q.tempMax==null?unknown:q.tempMax.toFixed(1)+' °C')+
    '<p class="caption">约每 5 分钟随定位读取。电量变化包含充电及其他应用耗电。</p></div>'+
    '<h2>逐小时核对</h2><p class="caption">仅列有采样的小时，间隔归入后一个点所在小时。'+
    (canJump?'点按可回到对应画面。':'')+'</p><div>'+hours+'</div>'+
    (reasons?'<h2>断段明细</h2><div>'+reasons+'</div>':'');
}
export function progressFor(track,t){
  return track.duration ? .065+.81*clamp((t-track.start)/track.duration) : 0;
}
