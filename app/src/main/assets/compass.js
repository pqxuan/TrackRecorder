import {radians} from './heading.js';
import {studio} from './studio-palettes.js';

// A fixed forward pointer and a moving compass rose. Direction is in radians clockwise
// from north. Neither the camera lead nor the phone's display orientation enters here.
const designs={
  city:'dial',night:'sport',paper:'rose',cyan:'dial',neon:'sport',hologram:'grid',blueprint:'grid',
  xhs:'tape',day:'simple',mini:'dial',toon:'sport',vintage:'rose',ink:'simple',terrain:'rose',terrainNight:'tape'
};
export const design=o=>o.dial&&o.dial!=='auto'?o.dial:designs[o.theme]||'dial';
export function reading(degrees,empty='待定'){
  if(!Number.isFinite(degrees))return empty;
  const angle=((Math.round(degrees)%360)+360)%360;
  const name=['北','东北','东','东南','南','西南','西','西北'][Math.floor((angle+22.5)/45)%8];
  return name+' '+String(angle).padStart(3,'0')+'°';
}
export function skin(o,accent=o.color){
  const p=studio[o.theme],light=p?!!p.text:['city','paper'].includes(o.theme);
  const ink=p?.text||(light?'#17323a':'#f1fcff');
  const glass=p?.glass||(o.theme==='paper'?['250,242,219','235,223,192']:
    light?['255,255,255','242,248,247']:['12,33,45','4,17,27']);
  const color=accent||'#38edce',paper=o.theme==='ink',toon=o.theme==='toon';
  return {glass,ink,color,light,paper,toon,edge:paper||toon?ink:ink+'61',
    north:light?'#bf3024':'#ff8479',faint:ink+'85',line:paper?2:toon?3:1.25};
}
export function label(c,txt,x,y,px,color,face='Roboto'){
  c.fillStyle=color;c.textAlign='center';c.textBaseline='alphabetic';
  c.font='700 '+px+'px '+face+', "Noto Sans CJK SC", sans-serif';c.fillText(txt,x,y);
}
export function line(c,x,y,a,b,color,width){
  c.beginPath();c.moveTo(x,y);c.lineTo(a,b);c.strokeStyle=color;c.lineWidth=width;c.stroke();
}
function polygon(c,pts,color,border,width=1){
  c.beginPath();for(const [x,y] of pts)c.lineTo(x,y);c.closePath();
  if(border){c.strokeStyle=border;c.lineWidth=width;c.stroke()}
  c.fillStyle=color;c.fill();
}
export function circle(c,r,color,width){
  c.beginPath();c.arc(0,0,r,0,Math.PI*2);c.strokeStyle=color;c.lineWidth=width;c.stroke();
}
export function plate(c,s,x,y,w,h,r,shadow=true){
  c.beginPath();c.moveTo(x+r,y);c.arcTo(x+w,y,x+w,y+h,r);c.arcTo(x+w,y+h,x,y+h,r);
  c.arcTo(x,y+h,x,y,r);c.arcTo(x,y,x+w,y,r);c.closePath();
  c.save();
  if(shadow){
    c.shadowColor=s.paper||s.toon?s.ink:'#00000042';c.shadowBlur=s.paper||s.toon?0:11;
    c.shadowOffsetY=s.paper?4:3;c.shadowOffsetX=s.paper?4:0;
  }
  const fill=c.createLinearGradient(0,y,0,y+h);
  s.glass.forEach((rgb,i)=>fill.addColorStop(i,'rgba('+rgb+',.95)'));
  c.fillStyle=fill;c.fill();c.restore();
  c.strokeStyle=s.edge;c.lineWidth=s.line;c.stroke();
}
export function needle(c,s,valid,kind){
  if(!valid){label(c,'—',0,7,23,s.faint);return}
  if(kind!=='simple')polygon(c,[[0,27],[-8,1],[8,1]],s.faint);
  polygon(c,[[0,-28],[-12,8],[0,2],[12,8]],s.color,s.ink,s.toon?4:2);
  if(kind==='sport'){
    line(c,-12,17,0,11,s.color,3);line(c,0,11,12,17,s.color,3);
  }
}
// Each tick moves around the rim. Letters are placed in screen space so E never reads sideways.
export function scale(c,s,angle,kind,r=60,labelRadius=42){
  const valid=Number.isFinite(angle),turn=valid?angle:0;
  const count=kind==='simple'?8:kind==='sport'?48:kind==='rose'?32:24;
  for(let i=0;i<count;i++){
    const a=i*2*Math.PI/count-turn,x=Math.sin(a),y=-Math.cos(a);
    const major=i%(count/8)===0,axis=i%(count/4)===0;
    const start=r-(major?9:4);
    const tone=valid&&i===0?s.north:major?s.ink:s.faint;
    if(kind==='rose'&&major){
      polygon(c,[[x*r,y*r],[x*start-y*3,y*start+x*3],[x*start+y*3,y*start-x*3]],tone);
    }else line(c,x*start,y*start,x*r,y*r,tone,major?3:1.6);
    if(valid&&axis)label(c,'NESW'[i*4/count],x*labelRadius,5+y*labelRadius,kind==='simple'?17:15,tone,
      kind==='rose'?'serif':kind==='grid'?'monospace':'Roboto');
  }
}
function ribbon(c,s,angle,value){
  plate(c,s,-94,-42,188,96,13);
  const valid=Number.isFinite(angle),degrees=valid?angle/radians:0,k=Math.floor(degrees/15);
  for(let i=k-5;i<=k+6;i++){
    const x=(i*15-degrees)*1.21;
    if(Math.abs(x)>83)continue;
    const step=(i%24+24)%24,axis=step%6===0;
    const tone=valid&&step===0?s.north:axis?s.ink:s.faint;
    line(c,x,-12,x,axis?2:-4,tone,axis?3:1.6);
    if(valid&&step%3===0)label(c,['N','NE','E','SE','S','SW','W','NW'][step/3],x,-19,14,tone);
  }
  if(valid)polygon(c,[[0,-5],[-8,9],[8,9]],s.color,s.ink,1.6);
  label(c,value,0,39,21,s.ink);
}
export function compass(c,x,y,size,angle,empty,accent,o={}){
  const s=skin(o,accent),kind=design(o),valid=Number.isFinite(angle);
  const value=reading(valid?angle/radians:null,empty);
  c.save();c.translate(x,y);c.scale(size/66,size/66);c.lineCap='round';c.lineJoin='round';
  if(kind==='tape'){
    ribbon(c,s,angle,value);c.restore();return;
  }
  const grid=kind==='grid',rose=kind==='rose',sport=kind==='sport';
  plate(c,s,-65,-65,130,130,grid?6:65);
  if(grid){
    for(let j=-2;j<=2;j++){
      line(c,-62,20*j,62,20*j,s.ink+'22',1);line(c,20*j,-62,20*j,62,s.ink+'22',1);
    }
    circle(c,32,s.faint,.9);circle(c,60,s.color,1.2);
    for(let i=0;i<4;i++){
      line(c,-59,-48,-59,-59,s.color,2);line(c,-59,-59,-48,-59,s.color,2);c.rotate(Math.PI/2);
    }
  }else if(rose){
    circle(c,62,s.ink,1.2);circle(c,50,s.edge,1);circle(c,30,s.edge,1);
  }else if(sport){
    c.strokeStyle=s.color;c.lineWidth=4;
    for(const start of [.12,1.12]){
      c.beginPath();c.arc(0,0,63,start*Math.PI,(start+.76)*Math.PI);c.stroke();
    }
    circle(c,31,s.edge,1);
  }
  scale(c,s,angle,kind);needle(c,s,valid,kind);
  plate(c,s,-64,62,128,34,s.paper||grid?5:17,false);
  label(c,value,0,86,20,s.ink);
  c.restore();
}
