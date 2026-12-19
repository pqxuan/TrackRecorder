// The overview uses only the Track passed to the renderer. A privacy export supplies
// a different, already trimmed Track, with its own distance and geographic extent.
import {skin,label,plate,circle,line,scale,design,reading} from './compass.js';
import {radians} from './heading.js';

const cache=new WeakMap();
export function routePlan(track){
  const points=track.line,saved=cache.get(track);
  if(saved?.length===points.length)return saved;
  const [l,t,r,b]=track.box,cx=(l+r)/2,cy=(t+b)/2;
  const outer=Math.max(Math.hypot(r-l,b-t)/2,1e-12);
  const ratio=1/outer;
  const project=p=>[(p.x-cx)*ratio,(p.y-cy)*ratio];
  // Subpixel simplification is local to each run. Keep points on both sides of every cut.
  const path=[];
  let radius=0,px=0,py=0;
  for(let i=0;i<points.length;i++){
    const p=points[i],[x,y]=project(p);
    radius=Math.max(radius,Math.hypot(x,y));
    if(i&&!p.cut&&i+1<points.length&&!points[i+1].cut&&(x-px)**2+(y-py)**2<.000016)continue;
    path.push({x,y,i,move:i===0||!!p.cut});px=x;py=y;
  }
  const result={length:points.length,project,path,radius:radius||1,
    extent:Math.max(r-l,b-t)*.5*ratio||1};
  cache.set(track,result);return result;
}
export const percent=(meters,total)=>total>0?Math.max(0,Math.min(meters>=total?100:99,Math.round(100*meters/total))):0;
function dot(c,x,y,r,fill,stroke){
  c.beginPath();c.arc(x,y,r,0,2*Math.PI);c.fillStyle=fill;c.fill();
  c.strokeStyle=stroke;c.lineWidth=2;c.stroke();
}
function trace(c,plan,f,s,square,combined){
  const radius=combined?53:square?77:78;
  const zoom=radius/(square&&!combined?plan.extent:plan.radius);
  const [x,y]=plan.project(f),first=plan.path[0],last=plan.path[plan.path.length-1];
  c.save();if(combined&&Number.isFinite(f.direction))c.rotate(-f.direction);
  function stroke(until,active){
    c.beginPath();
    for(const p of plan.path){
      if(p.i>until)break;
      if(p.move)c.moveTo(p.x*zoom,p.y*zoom);else c.lineTo(p.x*zoom,p.y*zoom);
    }
    if(active&&!f.gap)c.lineTo(x*zoom,y*zoom);
    c.strokeStyle=active?s.color:s.ink+'59';c.lineWidth=active?4.5:3.8;c.stroke();
  }
  stroke(Infinity,false);stroke(f.i,true);
  dot(c,first.x*zoom,first.y*zoom,4,s.ink,s.light?'white':'#071c26');
  dot(c,last.x*zoom,last.y*zoom,5,s.light?'white':'#071c26',s.ink);
  if(!f.gap){
    dot(c,x*zoom,y*zoom,9,s.ink+'38',s.ink+'44');
    dot(c,x*zoom,y*zoom,6,s.color,s.light?'#172532':'white');
  }
  c.restore();
}
// The enclosing compass rotates the entire itinerary by the same angle as the rose.
// A separate inset is always north-up. Only the progress marker moves along the trace.
export function overview(c,track,f,o,x,y,radius,combined,empty){
  if(!track.line.length)return;
  const s=skin(o),kind=design(o),square=o.mapShape==='square';
  const valid=Number.isFinite(f.direction),progress=percent(f.meters,track.meters)+'%';
  c.save();c.translate(x,y);c.scale(radius/100,radius/100);c.lineCap='round';c.lineJoin='round';
  plate(c,s,-99,-99,198,198,square?(s.paper?6:19):99);
  if(combined){
    if(kind==='grid'){
      for(let k=-2;k<=2;k++){
        line(c,-41,k*20,41,k*20,s.ink+'24',1);line(c,k*20,-41,k*20,41,s.ink+'24',1);
      }
    }
    if(kind==='rose'||kind==='sport')circle(c,96,s.color,2);
    scale(c,s,f.direction,kind,92,73);circle(c,61,s.edge,1);
    if(valid){
      // The forward index is outside the route, so it never covers a bend or endpoint.
      c.beginPath();c.moveTo(0,-104);c.lineTo(-9,-88);c.lineTo(9,-88);c.closePath();
      c.strokeStyle=s.ink;c.lineWidth=2;c.stroke();c.fillStyle=s.color;c.fill();
    }
  }
  trace(c,routePlan(track),f,s,square,combined);
  const text=combined?reading(valid?f.direction/radians:null,empty)+'   '+progress:'里程 '+progress;
  plate(c,s,-85,94,170,36,s.paper?5:17,false);
  label(c,text,0,119,combined?19:21,s.ink);
  c.restore();
}

// A bounded, relative shape for the native live viewfinder. Original coordinates,
// timestamps and telemetry stay out of this payload. Never connect over skipped cuts.
export function liveShape(track){
  const plan=routePlan(track);
  if(plan.live)return plan.live;
  const parts=plan.path,shape=[],stride=Math.max(1,Math.ceil((parts.length-1)/1199));
  let split=true;
  for(let j=0;j<parts.length;j++){
    const p=parts[j];split=split||p.move;
    if(j%stride&&j!==parts.length-1)continue;
    shape.push(Math.round(p.x*1000/plan.radius),Math.round(p.y*1000/plan.radius),split?1:0);
    split=false;
  }
  plan.live=shape;return shape;
}
