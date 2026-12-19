// Canvas implementation for recorded GPS data. The reference presets live in studio-palettes.js.
import {studio} from './studio-palettes.js';
import {clamp,clock,formatKm,mix} from './track.js';

export function tint(a,b,t){
  const x=parseInt(a.slice(1),16),y=parseInt(b.slice(1),16);
  return '#'+[16,8,0].map(i=>Math.round(mix(x>>i&255,y>>i&255,t)).toString(16).padStart(2,'0')).join('');
}
export function studioMap(o){
  const p=studio[o.theme];
  const ink=p.text||'#ffffff',muted='rgb('+p.ink+')';
  return {p,base:p.bg,ink,muted,fade:p.sky.fog,border:p.roadCase||p.roadGlow,
    edge:p.traceCase||p.halo,artery:p.roadMajor,tiles:[p.residential,p.green,p.green,p.water,p.waterway,p.roadMinor]};
}

export function plotGrid(c,v,color,strength){
  const [w,n,e,s]=v.bounds,step=2**Math.ceil(Math.log2(v.span/16));
  c.save();c.strokeStyle=color;c.lineWidth=1.4;c.globalAlpha=strength;c.beginPath();
  for(let i=Math.floor(w/step);i<=Math.floor(e/step);i++){
    c.moveTo(...v.project(i*step,n));c.lineTo(...v.project(i*step,s));
  }
  for(let j=Math.floor(n/step);j<=Math.floor(s/step);j++){
    c.moveTo(...v.project(w,j*step));c.lineTo(...v.project(e,j*step));
  }
  c.stroke();c.restore();
}
export function strokeTrail(c,v,f,o,p){
  const {color,stroke}=o;
  const glow=o.glow??(p.flat?0:82);
  c.save();
  if(glow){
    c.shadowColor=color===p.accent?p.halo:color;c.shadowBlur=glow*.34;
    c.strokeStyle=c.shadowColor;c.lineWidth=stroke+glow*.082;
    c.globalAlpha=glow/185;c.stroke();c.shadowBlur=0;c.globalAlpha=1;
  }
  if(p.traceCase){c.lineWidth=stroke+3;c.strokeStyle=p.traceCase;c.stroke()}
  let line=color;
  if(o.gradient!==false){
    const [x,y]=v.project(f.x,f.y);
    line=c.createRadialGradient(x,y,0,x,y,v.width*.86);
    const tones=color===p.accent?p.trace:[tint(color,p.bg,.43),tint(color,p.bg,.17),color,tint(color,'#ffffff',.58)];
    [1,.54,.065,0].forEach((d,i)=>line.addColorStop(d,tones[i]));
  }
  c.lineWidth=stroke;c.strokeStyle=line;c.stroke();
  if(o.flow!==false&&!f.gap&&f.end<.98){
    c.setLineDash([stroke*2.5,150]);c.lineDashOffset=-f.progress*(o.seconds||30)*86;
    c.globalAlpha=.8;c.lineWidth=stroke*.6;c.strokeStyle='#ffffff';c.stroke();
  }
  c.restore();
}
export function surface(canvas,w,h){
  if(canvas.ownerDocument){
    const s=canvas.ownerDocument.createElement('canvas');s.width=w;s.height=h;return s;
  }
  return new canvas.constructor(w,h);
}
let grain,miniature;
// Fixed, seeded paper texture. Reuse small buffers to avoid per-frame readback or flicker.
export function finishMap(c,v,o,p){
  const w=v.width,h=v.height;
  const blur=o.tilt??(p.tiltShift?65:0),paper=o.grain??(p.paper?54:0);
  if(blur){
    const mw=Math.round(w/(3+blur*.15)),mh=Math.round(h/(3+blur*.15));
    if(!miniature||miniature.width!==mw||miniature.height!==mh)miniature=surface(c.canvas,mw,mh);
    const m=miniature.getContext('2d');
    m.globalCompositeOperation='copy';m.drawImage(c.canvas,0,0,mw,mh);
    m.globalCompositeOperation='destination-out';
    const mask=m.createLinearGradient(0,0,0,mh);
    for(const [y,a] of [[0,0],[.35,1],[.65,1],[1,0]])mask.addColorStop(y,'rgba(0,0,0,'+a+')');
    m.fillStyle=mask;m.fillRect(0,0,mw,mh);
    c.save();c.globalAlpha=.92;c.drawImage(miniature,0,0,w,h);c.restore();
  }
  if(paper){
    if(!grain){
      grain=surface(c.canvas,192,192);
      const g=grain.getContext('2d'),img=g.createImageData(192,192);
      let seed=49;
      for(let i=0;i<img.data.length;i+=4){
        seed=(Math.imul(1664525,seed)+1013904223)>>>0;
        img.data[i]=img.data[i+1]=img.data[i+2]=seed>>>24;img.data[i+3]=255;
      }
      g.putImageData(img,0,0);
    }
    c.save();c.globalAlpha=paper/610;c.fillStyle=c.createPattern(grain,'repeat');c.fillRect(0,0,w,h);c.restore();
  }
  const vignette=o.vignette==null?(p.vignette??.55):o.vignette/100;
  if(vignette){
    const corners=c.createRadialGradient(w/2,h/2,h*.19,w/2,h/2,Math.hypot(w,h)/2);
    corners.addColorStop(0,'#00000000');corners.addColorStop(1,'rgba(0,0,0,'+vignette+')');
    c.fillStyle=corners;c.fillRect(0,0,w,h);
  }
}

// Milestones are derived from measured path length, never from invented places or speeds.
export function studioHud(c,f,o,track,v,scheme,round,text){
  const {width:w,height:h}=v,{ink,muted,p}=scheme;
  const accent=o.color,elapsed=clock(f.t-track.start),progress=track.meters?clamp(f.meters/track.meters):0;
  const lit=p.flat?accent:tint(accent,'#ffffff',.10);
  const top=c.createLinearGradient(0,0,0,h);
  for(const [y,a] of [[0,'ff'],[.12,'ed'],[.33,'00'],[.69,'00'],[1,'ed']])top.addColorStop(y,p.bg+a);
  c.fillStyle=top;c.fillRect(0,0,w,h);
  function card(x,y,width,height){
    const fill=c.createLinearGradient(x,y,x,y+height);
    p.glass.forEach((rgb,i)=>fill.addColorStop(i,'rgba('+rgb+',.91)'));
    c.save();c.shadowColor=p.id==='ink'?'#131313':'#00000039';c.shadowBlur=p.id==='ink'?0:21;
    c.shadowOffsetY=5;c.shadowOffsetX=p.id==='ink'?5:0;
    round(c,x,y,width,height,p.id==='ink'?6:15,fill);c.restore();
    c.lineWidth=p.id==='ink'?2:1;c.strokeStyle=p.id==='ink'?ink:tint(p.bg,ink,.28);c.stroke();
  }
  const custom=!o.private;
  if(o.gpsBar!==false){
    text(c,o.demo?'●  模拟数据':o.private?'●  分享副本':('●  '+(o.badge||'GPS 记录')),40,69,20,lit,700);
    text(c,custom&&o.info||'T+ '+elapsed,w-40,69,18,muted,600,'right');
  }
  if(o.showTitle!==false){
    const first=custom&&o.title?o.title:o.private?'路线示意':'行程记录';
    const second=custom&&o.subtitle?o.subtitle:custom&&o.title?'':f.end>.64?'全程回顾':f.intro<.98?'从这里出发':p.label;
    const sz=Math.min(47,Math.floor((w-92)/Math.max(first.length+second.length,1)));
    text(c,first,40,134,sz,ink,800);
    const offset=c.measureText(first).width;
    if(second)text(c,second,52+offset,134,sz,lit,800);
  }
  if(o.stepper!==false){
    round(c,44,162,w-88,3,1,tint(p.bg,ink,.24));
    if(progress>.005)round(c,44,162,(w-88)*progress,3,1,lit);
    for(let i=0;i<=4;i++){
      const x=44+(w-88)*i/4,reached=progress>=i/4;
      c.beginPath();c.arc(x,163,5,0,Math.PI*2);c.fillStyle=reached?lit:muted;c.fill();
      text(c,['起点','25%','半程','75%','终点'][i],x,197,18,reached?ink:muted,600,i===0?'left':i===4?'right':'center');
    }
  }
  const summary=f.end>.67&&o.summary!==false;
  if(summary||o.cards!==false&&!f.gap&&f.end<=.67){
    const y=o.stepper===false?158:224;
    const segment=Math.min(4,Math.floor(progress*4));
    const label=summary?(custom&&o.via||'行程回顾'):custom&&o['stage'+segment]||['起点出发','行程四分之一','已过半程','最后四分之一','到达终点'][segment];
    card(40,y,365,108);round(c,40,y+13,5,82,2,lit);
    text(c,label,61,y+42,Math.min(28,Math.floor(320/label.length)),ink,700);
    text(c,formatKm(f.meters)+' km    ·    '+elapsed,61,y+81,20,lit,600);
  }
  if(!o.stats)return;
  card(36,h-205,w-72,129);
  const values=[[o.private?'用时':'时间',o.private?elapsed:new Date(f.t).toTimeString().slice(0,8)],
    [o.demo?'模拟 km/h':'车速 km/h',f.v==null?'—':Math.round(f.v*3.6)],['里程 km',formatKm(f.meters)],['进度',Math.round(100*progress)+'%']];
  values.forEach(([label,value],i)=>{
    const x=[58,244,400,554][i];text(c,label,x,h-165,19,muted,500);
    text(c,String(value),x,h-120,String(value).length>7?29:33,i===1?lit:ink,800);
  });
  round(c,58,h-99,w-116,5,2,tint(p.bg,ink,.2));
  if(progress>.005)round(c,58,h-99,(w-116)*progress,5,2,lit);
}
