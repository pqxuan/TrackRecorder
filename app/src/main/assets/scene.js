import {compass,design} from './compass.js';
import {overview} from './overview.js';
import {terrainView} from './terrain.js';
import {studioMap,tint,plotGrid,strokeTrail,finishMap,studioHud} from './studio.js';
import {themes,movieStyle} from './movie-style.js';
import {mix,clamp,formatKm,cuts,clock} from './track.js';

export function camera(frame,width=720,height=1280){
  const {pitch,bearing,span,cx,cy}=frame;
  const sin=Math.sin(pitch),cos=Math.cos(pitch),ca=Math.cos(bearing),sa=Math.sin(bearing);
  const scale=width/span, focus=height*1.48, ox=width*.5,oy=height*mix(.568,.50,frame.end);
  function project(x,y,z=0){
    const u=(x-cx)*scale,v=(y-cy)*scale,right=u*ca+v*sa,down=v*ca-u*sa;
    const k=focus/Math.max(focus*.12,focus-down*sin-z*cos);
    return [ox+k*right,oy+k*(down*cos-z*sin)];
  }
  function ground(x,y,z=0){
    const v=((y-oy)*(1-z*cos/focus)+z*sin)/(cos+(y-oy)*sin/focus);
    const u=(x-ox)*(1-(v*sin+z*cos)/focus);
    return [cx+(u*ca-v*sa)/scale,cy+(v*ca+u*sa)/scale];
  }
  const corners=[ground(0,0),ground(width,0),ground(0,height),ground(width,height)];
  const xs=corners.map(p=>p[0]),ys=corners.map(p=>p[1]);
  return {project,ground,width,height,scale,span,terrain:frame.terrain,bounds:[Math.min(...xs),Math.min(...ys),Math.max(...xs),Math.max(...ys)]};
}
function path(c,pts,fill,stroke,weight=1){
  c.beginPath();for(const p of pts)c.lineTo(...p);
  if(fill){c.closePath();c.fillStyle=fill;c.fill()}
  if(stroke){c.lineWidth=weight;c.strokeStyle=stroke;c.stroke()}
}
function round(c,x,y,w,h,r,fill){
  c.beginPath();c.moveTo(x+r,y);c.arcTo(x+w,y,x+w,y+h,r);c.arcTo(x+w,y+h,x,y+h,r);
  c.arcTo(x,y+h,x,y,r);c.arcTo(x,y,x+w,y,r);c.fillStyle=fill;c.fill();
}
function lettering(c,txt,x,y,size,color,bold=600,align='left'){
  c.textAlign=align;c.font=bold+' '+size+'px Roboto, "Noto Sans CJK JP", "Droid Sans Fallback", sans-serif';c.fillStyle=color;c.fillText(txt,x,y);
}
function prism(c,base,roof,top,side,dark){
  for(let i=0;i<base.length;i++){
    const j=(i+1)%base.length, a=base[i],b=base[j],d=roof[i];
    if((b[0]-a[0])*(d[1]-a[1])-(b[1]-a[1])*(d[0]-a[0])>0)
      path(c,[a,b,roof[j],d],b[1]>a[1]?dark:side);
  }
  path(c,roof,top);
}
const maps={
  city:{base:'#e0ead9',ink:'#233d36',border:'#d6d1be',panel:'#fffef1ef',muted:'#52655e',edge:'#fffdf5cf',fade:'#faf8ea'},
  night:{base:'#101e32',ink:'#edf6ff',border:'#0b1726',panel:'#142942f2',muted:'#9ebbd2',edge:'#08101e',fade:'#0a162a',
    tiles:['#192943','#15364a','#143e42','#08223c','#195170','#395778'],artery:'#6a86ac',
    roofs:['#37597f','#203e60','#193456']},
  paper:{base:'#eee6d5',ink:'#433726',border:'#c8bda6',panel:'#fffaf0ed',muted:'#73644f',edge:'#fffdf7',fade:'#fbf2df',
    tiles:['#e9dcc5','#d7dbc2','#c6d0b3','#a3c9c6','#80adae','#faf5e7'],artery:'#fffef6',
    roofs:['#e3d5b7','#d5c49e','#b29975']}
};
function mapScheme(opts){
  const base=maps[opts.theme]||studioMap(opts),preset=movieStyle({theme:opts.theme});
  const tiles=[...(base.tiles||[])];
  tiles[3]=opts.water;
  if(opts.water!==preset.water)tiles[4]=opts.water;
  let p=base.p;
  const scheme={...base,tiles,base:opts.background,artery:opts.roads};
  if(opts.background!==preset.background){
    scheme.fade=opts.background;
    if(p)p={...p,bg:opts.background};
    for(let i=0;i<3;i++)tiles[i]=tint(opts.background,tiles[i]||['#eee8d9','#bddd9e','#a7d790'][i],.48);
  }
  if(opts.roads!==preset.roads){
    tiles[5]=tint(opts.roads,opts.background,.33);
    if(p)p={...p,highway:opts.roads};
  }
  if(opts.roof!==preset.roof){
    if(p)p={...p,building:[tint(opts.roof,p.bg,.37),opts.roof,tint(opts.roof,p.light,.37)]};
    else scheme.roofs=[opts.roof,tint(opts.roof,opts.background,.30),tint(opts.roof,'#030817',.36)];
  }
  return {...scheme,p};
}
function landscape(c,view,tiles,frame,opts,scheme){
  const {bounds:[w,n,e,s],project,scale,width,height}=view;
  const {p}=scheme;
  const groups=Array.from({length:11},()=>[]),roofs=[],labels=[];
  for(const {items,shift,key} of tiles){
    if(key?.startsWith('dem/'))continue;
    for(const o of items||[]){
      if(o.x2+shift<w||o.x1+shift>e||o.y2<n||o.y1>s)continue;
      if(o.order===6&&(o.x2-o.x1)*scale<3)continue;
      const a=o.coords,pts=[];
      for(let i=0;i<a.length;i+=2)pts.push(project(a[i]+shift,a[i+1]));
      if(o.label){if(opts.labels)labels.push({...o,pt:pts[0]});continue}
      if(o.order===6){
        if(!opts.buildings)continue;
        const z=Math.min(width*.18,o.h*scale*Math.cosh((frame.cy-.5)*2*Math.PI)/40075016)*opts.buildingScale/100;
        const roof=[];for(let i=0;i<a.length;i+=2)roof.push(project(a[i]+shift,a[i+1],z));
        roofs.push({pts,roof,h:o.h,y:pts[0][1]});
      }else groups[o.order].push({pts,o});
    }
  }
  for(let k=0;k<6;k++){
    if(k===3&&p&&(opts.grid??!!p.grid))plotGrid(c,view,p.grid||tint(p.bg,p.accent,.24),.9);
    c.globalAlpha=view.elevated&&k<3?.34:1;
    for(const {pts,o} of groups[k]){
      const color=p&&o.highway?p.highway:(k===5&&o.major?scheme.artery:scheme.tiles?.[k])||o.color;
      if(k<4)path(c,pts,color,k===3&&p?p.waterEdge:null,1.8);
      else{
        const b=clamp(scale/3200000,.65,2.8);
        const weight=b*(k===4?2:o.major?5:2.6)*(opts.roadWidth??100)/100;
        if(k===5&&(!p||o.major||p.roadCase))path(c,pts,null,scheme.border,weight+(p?(p.flat?2:4):1));
        path(c,pts,null,color,weight);
      }
    }
  }
  roofs.sort((a,b)=>a.y-b.y);
  c.save();c.translate(3,3);
  c.globalAlpha=opts.opacity/100;
  if(!p||p.flat)for(const r of roofs)path(c,r.pts,'#4e624327');
  c.restore();
  const shades=new Map();
  c.save();
  c.globalAlpha=opts.opacity/100;
  for(const r of roofs){
    const palette=r.h>=38?['#9ad9d1','#67b6ae','#529f99']:r.h>=15?['#ffdc8c','#d9aa63','#bb8a55']:
      ['#ffcdc0','#e6a294','#c18074'];
    if(p){
      const level=Math.round(r.h/4)*4;
      if(!shades.has(level)){
        const [lo,mid,hi]=p.building,base=level<60?tint(lo,mid,level/60):tint(mid,hi,clamp((level-60)/120));
        const light=p.lightIntensity??.32;
        shades.set(level,[tint(base,p.light,light*(p.flat?.35:.10)),tint(base,p.bg,.30),tint(base,'#040d18',p.flat?.19:.35)]);
      }
      prism(c,r.pts,r.roof,...shades.get(level));
    }else prism(c,r.pts,r.roof,...(scheme.roofs||palette));
  }
  c.restore();
  if(p?.buildingOutline){
    c.save();c.lineWidth=p.id==='ink'?1.4:1;c.strokeStyle=p.buildingOutline;
    c.globalAlpha=(p.flat?.7:.56)*opts.opacity/100;c.beginPath();
    for(const {pts,roof} of roofs){
      c.moveTo(...roof[0]);for(const point of roof)c.lineTo(...point);c.closePath();
      if(!p.flat)for(let i=0;i<roof.length;i+=2){c.moveTo(...pts[i]);c.lineTo(...roof[i])}
    }
    c.stroke();c.restore();
  }
  const placed=[],names=new Set();
  labels.sort((a,b)=>b.order-a.order);
  for(const {pt:[x,y],label,order} of labels){
    const size=order>=9?23:18;
    if((Math.abs(x-width*.5)<label.length*size*.5+54&&Math.abs(y-height*.54)<75)||
       names.has(label)||y<height*.17||y>height*.85||x<label.length*size*.5+15||x>width-label.length*size*.5-15||
       placed.some(p=>Math.abs(x-p[0])<p[2]+label.length*size*.5+22&&Math.abs(y-p[1])<64))continue;
    names.add(label);placed.push([x,y,label.length*size*.5]);
    c.textAlign='center';c.font='600 '+size+'px Roboto, "Noto Sans CJK JP", "Droid Sans Fallback", sans-serif';c.strokeStyle=p?p.bg:opts.theme==='night'?'#081826':'#fffcefcd';c.lineWidth=4;
    c.strokeText(label,x,y);c.fillStyle=scheme.muted;c.fillText(label,x,y);
    if(placed.length>=12)break;
  }
}
// Miniature car built from stacked bevelled solids in the camera's world coordinates.
function vehicle(c,v,f,size){
  const sz=v.width*.124*(1-.48*f.end)*size,s=Math.sin(f.heading),b=Math.cos(f.heading);
  const at=(u,d,z)=>v.project(f.x+(u*b-d*s)*sz/v.scale,f.y+(d*b+u*s)*sz/v.scale,z*sz);
  const block=(x,y,w,h,z,t,r,...colors)=>{
    const pts=[[-w+r,-h],[w-r,-h],[w,-h+r],[w,h-r],[w-r,h],[-w+r,h],[-w,h-r],[-w,-h+r]];
    prism(c,...[z,t].map(k=>pts.map(([u,d])=>at(x+u,y+d,k))),...colors);
  };
  c.save();c.shadowColor='#253a3d60';c.shadowBlur=10;
  block(.03,.06,.32,.49,0,.01,.12,'#42545372','#42545372','#42545372');c.restore();
  for(const x of [-.27,.27])for(const y of [-.29,.29])block(x,y,.064,.113,0,.18,.05,'#46515d','#293746','#1c3440');
  block(0,0,.30,.5,.09,.28,.09,'#83ccf7','#408fca','#267bb7');
  block(0,.04,.26,.30,.28,.45,.07,'#ceeeff','#30546c','#243d56');
  block(0,.055,.235,.21,.45,.475,.065,'#f5fbff','#acd9f1','#95c8e5');
  for(const x of [-.167,.167]){
    block(x,.488,.073,.021,.16,.22,.016,'#ff8780','#dc3c46','#b63137');
    block(x,-.47,.07,.024,.23,.286,.012,'#fffde0','#fff9d1','#ffe991');
  }
}
function route(c,v,f,track,opts,scheme){
  const {color,stroke}=opts;
  c.beginPath();let last=null;
  const [w,n,e,s]=v.bounds,pad=v.span*.05;
  for(const block of track.blocks){
    const from=block.first;
    if(from>f.i)break;
    if(block.e<w-pad||block.w>e+pad||block.s<n-pad||block.n>s+pad){last=null;continue}
    if(!last&&from>0&&!track.line[from].cut){
      const prev=track.line[from-1];
      last=v.project(prev.x,prev.y);c.moveTo(...last);
    }
    const to=Math.min(from+127,f.i);
    for(let i=from;i<=to;i++){
      const q=track.line[i],pt=v.project(q.x,q.y);
      if(!last||q.cut)c.moveTo(...pt);
      else if(i===to||Math.abs(pt[0]-last[0])+Math.abs(pt[1]-last[1])>1.2)c.lineTo(...pt);
      else continue;
      last=pt;
    }
  }
  if(last)c.lineTo(...v.project(f.x,f.y));
  if(scheme.p)strokeTrail(c,v,f,opts,scheme.p);
  else{
  if(opts.theme==='night'){
    c.save();c.shadowColor=color;c.shadowBlur=21;c.strokeStyle=color;c.lineWidth=stroke+1;c.stroke();c.restore();
  }
  for(const [w,col] of [[stroke+5,scheme.edge],[stroke,color]]){
    c.strokeStyle=col;c.lineWidth=w;c.stroke();
  }
  }
  const start=track.line[0];
  c.beginPath();c.arc(...v.project(start.x,start.y),10,0,2*Math.PI);c.fillStyle='#fff';c.fill();
  c.strokeStyle=color;c.lineWidth=5;c.stroke();
  if(f.gap)return;
  const size=(opts.markerSize??100)/100;
  if(opts.marker==='car')vehicle(c,v,f,size);
  else{
    const [x,y]=v.project(f.x,f.y);
    c.save();c.translate(x,y);c.scale(size,size);
    const neon=scheme.p&&!scheme.p.flat;
    const head=scheme.p&&color===scheme.p.accent?scheme.p.head:color;
    if(scheme.p&&opts.flow!==false){
      const phase=(f.progress*(opts.seconds||30))%1;
      c.globalAlpha=(1-phase)*.7;
      c.beginPath();c.arc(0,0,16+phase*38,0,2*Math.PI);c.lineWidth=2.4;c.strokeStyle=head;c.stroke();c.globalAlpha=1;
    }
    c.shadowColor=neon?head:'#0e172864';c.shadowBlur=neon?21:11;
    if(opts.marker==='dot'){
      c.beginPath();c.arc(0,0,scheme.p?11:17,0,2*Math.PI);c.fillStyle=head;c.fill();
      c.strokeStyle='white';c.lineWidth=6;c.stroke();
    }else{
      const [u,z]=v.project(f.x+Math.sin(f.heading)*v.span*.01,f.y-Math.cos(f.heading)*v.span*.01);
      c.rotate(Math.atan2(u-x,y-z));
      path(c,[[0,-32],[23,24],[0,13],[-23,24]],color,'#ffffff',5);
    }
    c.restore();
  }
}
function hud(c,f,opts,w,h,scheme){
  const {ink,fade}=scheme;
  const date=new Date(f.t),time=date.toTimeString().slice(0,8);
  const day=[date.getFullYear(),date.getMonth()+1,date.getDate()].map(v=>String(v).padStart(2,'0')).join('.');
  const fg=c.createLinearGradient(0,0,0,h);
  fg.addColorStop(0,fade);fg.addColorStop(.11,fade+'f0');fg.addColorStop(.27,fade+'00');fg.addColorStop(.72,fade+'00');fg.addColorStop(1,fade+(opts.stats?'d6':'00'));
  c.fillStyle=fg;c.fillRect(0,0,w,h);
  if(opts.gpsBar)lettering(c,opts.demo?'●  模拟数据':'●  GPS 记录',44,68,21,opts.color,700);
  if(opts.gpsBar)lettering(c,opts.private?'分享副本    /    路线示意':day+'    /    '+themes[opts.theme],w-44,68,19,ink,500,'right');
  if(opts.showTitle&&!opts.private&&opts.title){
    lettering(c,opts.title,42,140,Math.min(49,Math.floor((w-84)/opts.title.length)),ink,800);
  }else if(opts.showTitle){
    lettering(c,'城市行程',42,140,49,ink,800);
  lettering(c,opts.private?(f.end>.65?'路段回顾':f.intro<.98?'选段起点':'保留路线'):f.end>.65?'全程回顾':f.intro<.98?'旅程起点':opts.demo?'模拟轨迹':'真实轨迹',257,140,49,opts.color,800);
  }
  if(!opts.stats)return;
  round(c,38,h-179,w-76,124,26,scheme.panel);
  const values=[opts.private?['选段用时',clock(f.t)]:['当地时间',time],[opts.demo?'模拟车速 · km/h':'实测车速 · km/h',f.v==null?'—':Math.round(f.v*3.6)],['已行驶 · km',formatKm(f.meters)]];
  values.forEach(([label,value],i)=>{
    const x=66+i*211;lettering(c,label,x,h-141,19,scheme.muted,500);lettering(c,value,x,h-95,34,ink,800);
  });
  round(c,65,h-76,w-130,5,2,'#dfe7db');if(f.progress>.01)round(c,65,h-76,(w-130)*f.progress,5,2,opts.color);
}
// Perspective graph paper is anchored to the first visible fix, with no geographic labels.
function paper(c,v,origin){
  const [w,n,e,s]=v.bounds,step=2**Math.ceil(Math.log2(v.span/13));
  c.fillStyle='#e0eee9';c.fillRect(0,0,v.width,v.height);
  for(let i=Math.floor((w-origin.x)/step);i<=(e-origin.x)/step;i++){
    const x=origin.x+i*step;
    path(c,[v.project(x,n),v.project(x,s)],null,i%4?'#d0e4dc':'#c0dacf',1.6);
  }
  for(let i=Math.floor((n-origin.y)/step);i<=(s-origin.y)/step;i++){
    const y=origin.y+i*step;
    path(c,[v.project(w,y),v.project(e,y)],null,i%4?'#d0e4dc':'#c0dacf',1.6);
  }
}
export function draw(canvas,track,frame,view,tiles,options,film=true){
  const c=canvas.getContext('2d'),{width:w,height:h}=view;
  c.save();c.scale(canvas.width/w,canvas.height/h);c.lineCap='round';c.lineJoin='round';
  const opts={...options,...movieStyle(options)},scheme=mapScheme(opts);
  c.fillStyle=scheme.base;c.fillRect(0,0,w,h);
  if(view.terrain&&scheme.p?.terrain&&!opts.private&&opts.relief)
    view=terrainView(c,view,frame,tiles,scheme.p.terrain,opts.relief);
  if(options.private){if(scheme.p)plotGrid(c,view,tint(scheme.base,scheme.ink,.14),.8);else paper(c,view,track.line[0])}else landscape(c,view,tiles,frame,opts,scheme);
  if(scheme.p&&film&&!opts.private)finishMap(c,view,opts,scheme.p);
  route(c,view,frame,track,opts,scheme);
  if(film){
    if(scheme.p)studioHud(c,frame,opts,track,view,scheme,round,lettering);
    else hud(c,frame,opts,w,h,scheme);
  }
  if((opts.compass||film&&opts.overview)&&!opts.liveMap){
    const combined=film&&opts.overview&&opts.compass&&opts.combined;
    const size=film?63*opts.dialSize/100:Math.min(70,h*.17,w*.13);
    const tape=design(opts)==='tape',left=tape?1.45:1;
    const top=film?(scheme.p&&opts.stepper?223:165):20;
    const cy=top+size*(tape?.65:1);
    const empty=frame.gap?'无定位':frame.v!=null&&frame.v<1.5?'低速':'待定';
    if(opts.compass&&!combined)compass(c,w-size*left-(film?42:26),cy,size,frame.direction,empty,opts.color,opts);
    if(film&&opts.overview){
      const r=(combined?104:91)*opts.mapSize/100;
      const offset=opts.compass&&!combined?size*(tape?1.52:2.48)+18:6;
      overview(c,track,frame,opts,w-42-r,top+offset+r,r,combined,empty);
    }
  }
  if(frame.gap){
    round(c,w/2-117,h*.48,234,64,32,'#29463fed');
    lettering(c,cuts[frame.gap]||'轨迹缺口',w/2,h*.48+42,26,'white',600,'center');
  }else if(frame.recentCut){
    const text={lost:'定位已恢复',pause:'已继续记录',crash:'中断后继续',jump:'已略过跳点',segment:'新轨迹段'};
    round(c,w/2-115,h*.73,230,54,27,'#29463feb');
    lettering(c,text[frame.recentCut]||'轨迹分段',w/2,h*.73+36,24,'white',600,'center');
  }
  if(view.elevated)lettering(c,'Terrain Tiles © Mapzen',film?42:12,h-38,film?16:17,scheme.ink,500);
  if(!options.private)lettering(c,'OpenFreeMap © OpenMapTiles © OpenStreetMap contributors',film?42:12,h-15,film?16:17,scheme.ink,500);
  c.restore();
}
