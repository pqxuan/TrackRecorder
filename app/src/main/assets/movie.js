import {camera,draw} from './scene.js';
export const W=720,H=1280,FPS=24;
// Detach a cancelled render from a slow shared tile request. A future preview may reuse the tile.
async function waitForTiles(promise,signal){
  if(!signal)return promise;
  if(signal.aborted)throw Error('INTERRUPTED');
  let stop;
  const interruption=new Promise((_,reject)=>{
    stop=()=>reject(Error('INTERRUPTED'));
    signal.addEventListener('abort',stop,{once:true});
  });
  try{return await Promise.race([promise,interruption])}
  finally{signal.removeEventListener('abort',stop)}
}
export async function renderFrame(canvas,track,opts,progress,tiles,strict=true,signal){
  const frame=track.frame(progress,opts);
  if(!frame)throw Error('NO_DATA');
  const view=camera(frame,W,H);
  const map=opts.private?[]:await waitForTiles(tiles.load(view,strict),signal);
  if(signal?.aborted)throw Error('INTERRUPTED');
  draw(canvas,track,frame,view,map,opts);
  return {frame,incomplete:map.some(x=>!x.items)};
}
export async function encode(canvas,track,opts,tiles,sink,notify,stopped,signal){
  const count=Math.round(opts.seconds*FPS);
  let finished=false;
  try{
    await sink.begin(count);
    for(let i=0;i<count;i++){
      if(stopped()||signal?.aborted)throw Error('INTERRUPTED');
      const {frame}=await renderFrame(canvas,track,opts,i/(count-1),tiles,true,signal);
      if(stopped()||signal?.aborted)throw Error('INTERRUPTED');
      await sink.frame(canvas,i,frame);
      notify(i+1,count);
      if(i%3===0)await new Promise(resolve=>setTimeout(resolve,0));
    }
    if(stopped()||signal?.aborted)throw Error('INTERRUPTED');
    await sink.finish();finished=true;
  }finally{if(!finished)await sink.cancel()}
}
