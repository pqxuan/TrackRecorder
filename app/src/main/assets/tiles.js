import {VectorTile,PbfReader} from './mvt.js';
import {decodeTerrain} from './terrain.js';
import {clamp} from './track.js';

const host='https://tiles.openfreemap.org/planet';
async function request(url){
  const cancel=new AbortController(), timer=setTimeout(()=>cancel.abort(),12000);
  try{
    const r=await fetch(url,{signal:cancel.signal,credentials:'omit',referrerPolicy:'no-referrer'});
    if(!r.ok)throw Error('MAP_HTTP');
    return await r.arrayBuffer();
  }finally{clearTimeout(timer)}
}
let source;
export async function online(key){
  if(key.startsWith('dem/'))return request('https://s3.amazonaws.com/elevation-tiles-prod/terrarium/'+key.slice(4)+'.png');
  if(!source){
    source=request(host).then(data=>{
      const pattern=JSON.parse(new TextDecoder().decode(data)).tiles[0];
      if(!pattern.startsWith(host+'/'))throw Error('MAP_SOURCE');
      return pattern;
    }).catch(e=>{source=null;throw e});
  }
  const [z,x,y]=key.split('/');
  return request((await source).replace('{z}',z).replace('{x}',x).replace('{y}',y));
}
const layers=['landuse','landcover','park','water','waterway','transportation','building','transportation_name','poi','place','water_name'];
export function decode(key,data){
  if(key.startsWith('dem/'))return decodeTerrain(data);
  const {layers:all}=new VectorTile(new PbfReader(new Uint8Array(data)));
  const [z,x,y]=key.split('/').map(Number),n=2**z;
  const pieces=[];
  for(const [order,name] of layers.entries()){
    const layer=all[name];if(!layer)continue;
    for(let i=0;i<layer.length;i++){
      const f=layer.feature(i),p=f.properties,type=p.class,major=/motorway|trunk|primary|secondary/.test(type);
      const label=order>=7?(p['name:zh']||p.name):null;
      if(order>=7&&(!label||label.length>18)||order===0&&!/residential|industrial|commercial|retail/.test(type)
          ||order===5&&/path|track|rail|ferry|aerialway/.test(type))continue;
      const color=['#eee8d9','#bddd9e','#a7d790','#83c9e7','#83c9e7',major?'#ffd078':'#fffdf7'][order];
      for(const points of f.loadGeometry()){
        const mid=points[Math.floor(points.length/2)];
        if(!mid||((order>=6)&& (mid.x<0||mid.y<0||mid.x>=f.extent||mid.y>=f.extent)))continue;
        const pts=label?[mid]:points, coords=new Float64Array(pts.length*2);
        let x1=Infinity,y1=Infinity,x2=-Infinity,y2=-Infinity;
        for(let j=0;j<pts.length;j++){
          const u=coords[2*j]=(x+pts[j].x/f.extent)/n,v=coords[2*j+1]=(y+pts[j].y/f.extent)/n;
          x1=Math.min(x1,u);y1=Math.min(y1,v);x2=Math.max(x2,u);y2=Math.max(y2,v);
        }
        pieces.push({order,color,major,highway:order===5&&/motorway|trunk/.test(type),label,x1,x2,y1,y2,coords,h:clamp(+p.render_height||5,3,125)});
      }
    }
  }
  return pieces;
}
// Keep only a small working set. Failed requests are evicted so retry always fetches fresh data.
export class Tiles {
  constructor(get=online,onError=()=>{}){this.get=get;this.onError=onError;this.cache=new Map()}
  async load(view,strict=false){
    const work=[];
    for(const {key,shift} of tileRefs(view)){
        let value=this.cache.get(key);
        if(!value){
          value=Promise.resolve().then(()=>this.get(key)).then(data=>decode(key,data))
            .catch(error=>{this.cache.delete(key);this.onError(key,error);return null});
        }
        this.cache.delete(key);this.cache.set(key,value);
        work.push(value.then(items=>({items,shift,key})));
    }
    while(this.cache.size>Math.max(22,work.length))this.cache.delete(this.cache.keys().next().value);
    const tiles=await Promise.all(work);
    if(strict&&(!tiles.length||tiles.some(t=>!t.items)))throw Error('MAP_LOAD');
    return tiles;
  }
}

export function tileRefs({bounds:[w,n,e,s],span,terrain}){
  const z=clamp(Math.floor(Math.log2(1.04/span)),0,14),num=2**z;
  const refs=[];
  for(let i=Math.floor(w*num);i<=Math.floor(e*num);i++){
    for(let j=Math.max(0,Math.floor(n*num));j<=Math.min(num-1,Math.floor(s*num));j++){
      const key=[z,((i%num)+num)%num,j].join('/'),shift=Math.floor(i/num);
      refs.push({key,shift});
      if(terrain)refs.push({key:'dem/'+key,shift});
    }
  }
  return refs;
}
