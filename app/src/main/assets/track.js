import {addHeading,travel,radians} from './heading.js';
// 原始点的时间是 Unix 毫秒，速度 m/s，精度与海拔 m。cut 描述进入该点之前的断段。
export const clamp=(x,a=0,b=1)=>Math.max(a,Math.min(b,x));
export const mix=(a,b,f)=>a+(b-a)*f;
export const smooth=x=>clamp(x)**2*(3-2*clamp(x));
const rad=Math.PI/180;
export function distance(p,q){
  const dy=(p.lat-q.lat)*rad, dx=(p.lon-q.lon)*rad;
  return 12742000*Math.asin(Math.min(1,Math.sqrt(Math.sin(dy/2)**2+
    Math.cos(p.lat*rad)*Math.cos(q.lat*rad)*Math.sin(dx/2)**2)));
}
export const xy=p=>[(p.lon+180)/360,(1-Math.asinh(Math.tan(clamp(p.lat,-85.05,85.05)*rad))/Math.PI)/2];
export const cuts={pause:'已暂停',lost:'定位缺口',crash:'录制中断',segment:'轨迹分段',jump:'异常跳点'};
export function readGPX(xml){
  if(/<!DOCTYPE|<!ENTITY/i.test(xml)) throw Error('GPX_XML');
  const doc=new DOMParser().parseFromString(xml,'application/xml');
  if(doc.documentElement.localName!=='gpx'||doc.getElementsByTagName('parsererror').length) throw Error('GPX_XML');
  const points=[];
  for(const seg of doc.getElementsByTagNameNS('*','trkseg')){
    let cut=points.length?'segment':null;
    for(const n of seg.getElementsByTagNameNS('*','trkpt')){
      const lat=Number(n.getAttribute('lat')||NaN),lon=Number(n.getAttribute('lon')||NaN);
      if((lat===100||lat===200)&&lon===0){cut='pause';continue}
      const get=k=>n.getElementsByTagNameNS('*',k)[0]?.textContent.trim();
      const number=k=>get(k)&&Number.isFinite(+get(k))?+get(k):null;
      const time=get('time'),t=Date.parse(time);
      if(!(Math.abs(lat)<=90&&Math.abs(lon)<=180)) throw Error('GPX_POINT');
      const prev=points[points.length-1];
      if(!Number.isFinite(t)||!/(Z|[+-]\d\d:\d\d)$/i.test(time)||t<prev?.t) throw Error('GPX_TIME');
      if(!cut&&prev&&t-prev.t>60000) cut='lost';
      // A segment stays readable in any GPX viewer. Our extension recovers its reason on reimport.
      const reason=n.getElementsByTagNameNS('urn:roadlog:1','cut')[0]?.textContent.trim();
      if(cut==='segment'&&['pause','crash','lost'].includes(reason))cut=reason;
      const v=number('speed'),bearing=number('course');
      const motion=bearing!=null&&bearing>=0&&bearing<360?{bearing}:{};
      const vertical=n.getElementsByTagNameNS('urn:roadlog:1','verticalAccuracy')[0]?.textContent.trim();
      const height=vertical&&Number.isFinite(+vertical)&&+vertical>=0?{verticalAccuracy:+vertical}:{};
      points.push({lat,lon,t,h:number('ele'),v:v>=0?v:null,a:number('accuracy'),cut,...height,...motion});
      cut=null;
    }
  }
  if(!points.length) throw Error('GPX_EMPTY');
  return points;
}
export function writeGPX(raw){
  const parts=['<?xml version="1.0" encoding="UTF-8"?>\n<gpx version="1.1" creator="轨迹记录仪" xmlns="http://www.topografix.com/GPX/1/1" xmlns:r="urn:roadlog:1"><trk>'];
  for(let i=0;i<raw.length;i++){
    const p=raw[i];
    if(!i||p.cut) parts.push((i?'</trkseg>':'')+'<trkseg>');
    parts.push('<trkpt lat="'+p.lat+'" lon="'+p.lon+'">'+(p.h==null?'':'<ele>'+p.h+'</ele>')+
      '<time>'+new Date(p.t).toISOString()+'</time>');
    const reason=i&&['pause','crash','lost'].includes(p.cut)?'<r:cut>'+p.cut+'</r:cut>':'';
    if(p.v!=null||p.a!=null||p.verticalAccuracy!=null||p.bearing!=null||reason)parts.push('<extensions>'+reason+
      (p.v==null?'':'<r:speed>'+p.v+'</r:speed>')+
      (p.bearing==null?'':'<r:course>'+p.bearing+'</r:course>')+
      (p.a==null?'':'<r:accuracy>'+p.a+'</r:accuracy>')+
      (p.verticalAccuracy==null?'':'<r:verticalAccuracy>'+p.verticalAccuracy+'</r:verticalAccuracy>')+'</extensions>');
    parts.push('</trkpt>\n');
  }
  return parts.join('')+(raw.length?'</trkseg>':'')+'</trk></gpx>';
}

// 可追加的派生序列，保留停车时间。跳点和低精度点仍在原始 GPX。
export class Track {
  constructor(raw=[]){
    this.rawCount=0;this.line=[];this.gaps=[];this.meters=0;this.active=0;
    this.recent=[];this.blocks=[];
    this.box=[Infinity,Infinity,-Infinity,-Infinity];
    for(const p of raw) this.add(p);
  }
  add(p){
    const rawIndex=this.rawCount++;
    const list=this.line, last=list[list.length-1];
    const dt=last?Math.max(0,(p.t-last.t)/1000):0;
    if(this.rawLast&&!['pause','crash','segment'].includes(p.cut)) this.active+=Math.max(0,p.t-this.rawLast.t);
    this.rawLast=p;
    let cut=last?(p.cut||this.pending):null;
    const d=last?distance(last,p):0;
    if(p.a>65||((!cut||cut==="jump")&&last&&d>Math.max(12,dt*68))){
      this.pending=cut||'jump';this.recent.length=0;return;
    }
    this.pending=null;
    // An isolated outlier should not pull the viewport across the world.
    let [x,y]=xy(p);
    if(last) x+=Math.round(last.x-x);
    // The first zero-speed fix can still finish the preceding moving interval.
    const arriving=last?.v>=.45 && dt>0 && d<=last.v*dt+1;
    // Test directional consistency on raw fixes, never on the stationary display anchor.
    // Six dense samples span about 10 s. Never infer a stop from sparse imports.
    const samples=this.recent;
    if(cut||dt>10)samples.length=0;
    samples.push(p);
    if(samples.length>6)samples.shift();
    const radius=Math.min(24,Math.max(3,(p.a||5)*1.15));
    let quiet=false;
    if(last&&!cut&&!arriving&&(p.v==null||p.v<.45)){
      const stopped=p.v!=null&&p.v<.15&&last.v!=null&&last.v<.15&&dt<=10;
      quiet=d<radius||stopped;
      if(samples.length===6){
        let walked=0;
        for(let i=1;i<samples.length;i++)walked+=distance(samples[i-1],samples[i]);
        const straight=distance(samples[0],p);
        if(straight<.76*walked&&d<Math.max(40,radius*4))quiet=true;
        if(stopped&&straight>.92*walked&&d>=radius&&straight>=2)quiet=false;
      }
    }
    if(quiet){x=last.x;y=last.y}
    if(!cut&&!quiet) this.meters+=d;
    if(cut) this.gaps.push({from:last.t,to:p.t,cut});
    const course=last&&!cut&&!quiet&&d>0.8?Math.atan2(x-last.x,last.y-y):last?.course||0;
    const heading=list.length>1&&!cut?last.heading+Math.atan2(Math.sin(course-last.heading),
      Math.cos(course-last.heading))*(1-Math.exp(-dt/1.6)):course;
    const rate=clamp(((p.v??0)*3.6-12)/58);
    const zoom=cut||!last?0.25:mix(last.zoom,p.v==null?last.zoom:rate,1-Math.exp(-Math.min(dt,5)/18));
    const q={...p,rawIndex,cut,x,y,heading,course,meters:this.meters,zoom};
    addHeading(q,last);
    if(quiet){q.lat=last.lat;q.lon=last.lon}
    if(last&&list.length===1&&!cut)last.heading=heading;
    // The first edge of a block starts at the preceding point, unless there is a cut.
    if(list.length%128===0){
      const first=last&&!cut?last:q;
      this.blocks.push({first:list.length,w:first.x,n:first.y,e:first.x,s:first.y});
    }
    const block=this.blocks[this.blocks.length-1];
    block.w=Math.min(block.w,x);block.n=Math.min(block.n,y);
    block.e=Math.max(block.e,x);block.s=Math.max(block.s,y);
    list.push(q);
    const b=this.box;
    b[0]=Math.min(b[0],x);b[1]=Math.min(b[1],y);b[2]=Math.max(b[2],x);b[3]=Math.max(b[3],y);
  }
  get start(){return this.line[0]?.t||0}
  get duration(){return (this.line[this.line.length-1]?.t||0)-this.start}
  frame(progress,options={}){
    const l=this.line;if(!l.length)return null;
    const u=clamp((progress-.065)/.81),t=this.start+u*this.duration;
    let a=0,b=l.length;
    while(a+1<b){const m=(a+b)>>1;if(l[m].t<=t)a=m;else b=m}
    const p=l[a],q=l[a+1]||p, gap=q.cut&&p.t<t&&t<q.t?q.cut:null;
    // A 20 s signal loss may occupy less than one frame of a compressed all-day trip.
    // Keep a short after-gap notice without freezing the clock or hiding fresh measurements.
    let recentCut=null;
    if(!gap&&this.duration>0&&this.gaps.length){
      let lo=0,hi=this.gaps.length;
      while(lo<hi){
        const mid=(lo+hi)>>1;
        if(this.gaps[mid].to<=t)lo=mid+1;else hi=mid;
      }
      const g=this.gaps[lo-1];
      if(g){
        const at=.065+.81*(g.to-this.start)/this.duration;
        if(progress>=at&&(progress-at)*(options.seconds||30)<.9)recentCut=g.cut;
      }
    }
    const f=gap||p.t===q.t?0:clamp((t-p.t)/(q.t-p.t));
    const blend=k=>mix(p[k],q[k],f);
    const x=blend('x'),y=blend('y'),box=this.box;
    const end=smooth((progress-.875)/.11),intro=smooth(progress/.065);
    const height=options.aspect||16/9;
    const motion=travel(p,q,l[a+2],f,gap),forward=options.forward===true;
    const dynamics=clamp(options.dynamics??50,0,100)/50;
    const heading=forward?motion.heading:blend('heading');
    // Only the camera anticipates a corner. Neither the marker nor the compass uses this offset.
    const lead=clamp(motion.bend*dynamics/(45*radians),-1,1)*clamp(options.turnOffset??12,0,25)*radians;
    const bearing=forward?heading+lead:mix(Math.sin(heading)*.28*dynamics**1.65,0,end);
    // Keep the vehicle heading even during the final pull-back. Fit the rotated world bounds.
    const cs=forward?Math.abs(Math.cos(heading)):1,sn=forward?Math.abs(Math.sin(heading)):0;
    const dx=box[2]-box[0],dy=box[3]-box[1];
    const span=Math.max((cs*dx+sn*dy)*1.36,(sn*dx+cs*dy)*1.6/height,0.000009);
    const near=options.auto===false?(options.range??.38):blend('zoom');
    const scale=40075016*Math.cos(p.lat*rad);
    const follow=(270*5.8**near)*(1+1.4*(1-intro))/Math.max(scale,3000000);
    const terrain=!options.private&&options.relief!==0&&['terrain','terrainNight'].includes(options.theme);
    return {terrain,x,y,t,i:a,progress,recentCut,heading,direction:motion.direction,gap,v:gap?null:p.v,meters:blend('meters'),
      cx:mix(x,(box[0]+box[2])/2,end),cy:mix(y,(box[1]+box[3])/2,end),
      span:Math.exp(mix(Math.log(follow),Math.log(Math.max(span,follow*1.25)),end)),
      pitch:mix(mix(.43,.97,intro),.12,end)*clamp(options.pitch??56,0,60)/56,
      bearing,
      end,intro};
  }
}
export const defaults={seconds:30,color:'#ed4268',auto:true,range:.38};
export const formatKm=m=>(m/1000).toFixed(2);
export function clock(ms){
  const n=Math.max(0,Math.floor(ms/1000));
  return [Math.floor(n/3600),Math.floor(n/60)%60,n%60].map(x=>String(x).padStart(2,'0')).join(':');
}
