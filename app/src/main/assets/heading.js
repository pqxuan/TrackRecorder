// Clockwise from geographic north, in radians. Always take the short way past 0°.
export const radians=Math.PI/180;
export const arc=(from,to)=>Math.atan2(Math.sin(to-from),Math.cos(to-from));
const usable=p=>p&&(p.a==null||p.a>=0&&p.a<=25)&&(p.v==null||p.v>=1.5);

// Keep a separate camera anchor when the direction of travel cannot be established.
// An initial point can inherit its own segment's first tangent, never the preceding segment.
export function addHeading(p,prev){
  const dt=prev?(p.t-prev.t)/1000:0;
  const connected=prev&&!p.cut&&dt>0&&dt<=5;
  const d=connected?p.meters-prev.meters:0;
  const edge=connected&&Math.max(prev.a||0,p.a||0)<=25&&d>=Math.max(4,prev.a||0,p.a||0,dt*1.5)
    &&(p.x!==prev.x||p.y!==prev.y)?Math.atan2(p.x-prev.x,prev.y-p.y):null;
  p.incoming=edge;
  const measured=usable(p)&&Number.isFinite(p.bearing)&&p.bearing>=0&&p.bearing<360;
  p.measured=measured;
  p.direction=measured?p.bearing*radians:usable(p)?edge:null;
  if(connected&&prev.measured&&measured&&typeof p.turnProfile==='string'){
    const bends=p.turnProfile.split(',').map(Number);
    if(bends.length===3&&bends.every(v=>Number.isInteger(v)&&Math.abs(v)<=450))p.curve=[0,...bends,0];
  }
  if(edge!=null&&usable(prev)&&!prev.measured){
    // A centred tangent rounds the corner without changing positions or timestamps.
    const turn=prev.incoming==null?0:arc(prev.incoming,edge);
    prev.direction=prev.incoming==null?edge:prev.incoming+turn*.5;
    prev.aim=prev.direction;
  }
  p.aim=p.direction??(connected?prev.aim:0);
}

export function travel(p,q,next,f,gap){
  const linked=q!==p&&!q.cut&&q.t>p.t&&q.t-p.t<=5000;
  const current=p.direction;
  if(gap||!linked||current==null||q.direction==null){
    const valid=!gap&&(!f||linked)&&current!=null;
    return {heading:p.aim,direction:valid?current:null,bend:0};
  }
  const turn=arc(current,q.direction);
  const upcoming=next&&!next.cut&&next.t>q.t&&next.t-q.t<=5000&&next.direction!=null?
    arc(q.direction,next.direction):0;
  let heading=current+turn*f;
  if(q.curve){
    const i=Math.min(3,Math.floor(f*4)),w=f*4-i;
    heading+=(q.curve[i]*(1-w)+q.curve[i+1]*w)*.1*radians;
  }
  return {heading,direction:heading,bend:turn*(1-f)+upcoming*f};
}
