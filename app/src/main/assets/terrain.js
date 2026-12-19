// Terrarium elevations are metres above sea level, independent of the trip's GPS altitude.
import {clamp,mix} from './track.js';
import {surface} from './studio.js';

export function elevations(rgba){
  const samples=new Float32Array(256*256);
  if(rgba.length!==samples.length*4)throw Error('MAP_LOAD');
  for(let i=0,j=0;i<samples.length;i++,j+=4){
    samples[i]=rgba[j]*256+rgba[j+1]+rgba[j+2]/256-32768;
  }
  return samples;
}
export async function decodeTerrain(bytes){
  const png=new Uint8Array(bytes);
  // Reject malformed images and unexpected dimensions before allocating their bitmap.
  const header=new DataView(png.buffer);
  if(png.length<33||header.getUint32(0)!==0x89504e47||header.getUint32(16)!==256||header.getUint32(20)!==256)
    throw Error('MAP_LOAD');
  const bitmap=await createImageBitmap(new Blob([png],{type:'image/png'}),{colorSpaceConversion:'none'});
  try{
    const canvas=document.createElement('canvas');
    canvas.width=canvas.height=256;
    const c=canvas.getContext('2d',{willReadFrequently:true});
    c.drawImage(bitmap,0,0);
    return elevations(c.getImageData(0,0,256,256).data);
  }finally{bitmap.close()}
}

// X is unwrapped at the date line. Interpolate across shared edges using pixel centres.
export function heightField(tiles){
  const data=new Map();
  let n;
  for(const {key,items,shift} of tiles){
    if(!key?.startsWith('dem/'))continue;
    if(!items)return null;
    const [,z,x,y]=key.split('/').map(Number);
    n=2**z;data.set((x+shift*n)*n+y,items);
  }
  if(!n)return null;
  function value(x,y,fallback){
    const i=Math.floor(x/256),j=Math.floor(y/256);
    const tile=j>=0&&j<n&&data.get(i*n+j);
    return tile?tile[(y&255)*256+(x&255)]:fallback;
  }
  return (x,y,fallback=0)=>{
    const u=x*n*256-.5,v=y*n*256-.5,i=Math.floor(u),j=Math.floor(v);
    const a=value(i,j,value(i+1,j+1,fallback));
    const b=value(i+1,j,a),d=value(i,j+1,a),e=value(i+1,j+1,d);
    return mix(mix(a,b,u-i),mix(d,e,u-i),v-j);
  };
}

const rgb=color=>[1,3,5].map(i=>parseInt(color.slice(i,i+2),16));
const ramps=new WeakMap();
function colorRamp(palette){
  if(!ramps.has(palette)){
    const stops=palette.relief.map(([z,tone])=>[z,rgb(tone)]);
    const colors=[];
    for(let m=0;m<=3000;m+=5){
      const i=Math.max(1,stops.findIndex(([z])=>m<=z));
      const [lo,a]=stops[i-1],[hi,b]=stops[i];
      colors.push(a.map((v,k)=>mix(v,b[k],clamp((m-lo)/(hi-lo)))));
    }
    ramps.set(palette,colors);
  }
  return ramps.get(palette);
}

// Project all map geometry and the live track through one elevation field. The low resolution
// hillshade buffer is independent of the full-resolution text, vector layers and moving marker.
let buffer,shade;
export function terrainView(c,v,f,tiles,palette,relief){
  const sample=heightField(tiles);
  if(!sample)return v;
  const centre=sample(f.cx,f.cy);
  const pixelsPerMetre=v.scale*Math.cosh((f.cy-.5)*2*Math.PI)/40075016;
  const gain=pixelsPerMetre*relief/100,limit=v.width*.15;
  const lift=m=>clamp((m-centre)*gain,-limit,limit);
  const project=(x,y,z=0)=>v.project(x,y,z+lift(sample(x,y,centre)));
  const w=Math.ceil(v.width/5),h=Math.ceil(v.height/5);
  if(!buffer||buffer.width!==w||buffer.height!==h){
    buffer=surface(c.canvas,w,h);shade=buffer.getContext('2d').createImageData(w,h);
  }
  const ramp=colorRamp(palette),dark=rgb(palette.shadow),light=rgb(palette.highlight);
  const above=new Float32Array(w),data=shade.data;
  for(let j=0,k=0;j<h;j++){
    let left=0;
    for(let i=0;i<w;i++,k+=4){
      const sx=(i+.5)*v.width/w,sy=(j+.5)*v.height/h;
      const [u,t]=v.ground(sx,sy);
      const [x,y]=v.ground(sx,sy,lift(sample(u,t,centre)));
      const z=sample(x,y,centre),color=ramp[clamp(Math.round(z/5),0,ramp.length-1)];
      const slope=((i?z-left:0)+(j?z-above[i]:0))*gain/5;
      const power=clamp(Math.abs(slope)*.64,0,.8),side=slope<0?dark:light;
      for(let b=0;b<3;b++)data[k+b]=mix(color[b],side[b],power);
      data[k+3]=255;above[i]=left=z;
    }
  }
  buffer.getContext('2d').putImageData(shade,0,0);c.drawImage(buffer,0,0,v.width,v.height);
  return {...v,project,elevated:true};
}
