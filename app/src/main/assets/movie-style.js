// Each trip keeps its own active look and edits to other themes. Timing is shared.
import {studio} from './studio-palettes.js';
export const collections=[
  ['经典',['city','night','paper']],
  ['夜景',['cyan','neon','hologram','blueprint','xhs']],
  ['日间',['day','mini']],
  ['手绘',['toon','vintage','ink']],
  ['地形',['terrain','terrainNight']]
];
export const themes={city:'微缩模型',night:'午夜霓虹',paper:'纸上行程'};
export const groupOf=key=>Math.max(0,collections.findIndex(([,ids])=>ids.includes(key)));
const presets={
  city:{color:'#ed4268',marker:'car',stroke:6,buildings:true,labels:true,stats:true},
  night:{color:'#54f6dc',marker:'arrow',stroke:8,buildings:true,labels:true,stats:true},
  paper:{color:'#a54b22',marker:'dot',stroke:5,buildings:false,labels:false,stats:true}
};
for(const [,ids] of collections.slice(1))for(const id of ids){
  const p=studio[id];
  themes[id]=p.label;
  presets[id]={color:p.accent,marker:p.headIcon||'dot',stroke:p.flat?5:7,buildings:true,labels:true,stats:true};
}
export const dialNames={auto:'跟随主题',dial:'精刻圆盘',simple:'极简刻度',grid:'测绘方框',rose:'航海罗盘',sport:'竞速仪表',tape:'水平航向带'};
export const ranges={
  dialSize:[80,120],mapSize:[80,120],
  stroke:[3,16],markerSize:[50,200],roadWidth:[25,250],buildingScale:[0,200],opacity:[0,100],
  turnOffset:[0,25],dynamics:[0,100],pitch:[0,60],glow:[0,100],grain:[0,100],tilt:[0,100],vignette:[0,100],relief:[0,300]
};
export const textLengths={title:14,subtitle:14,badge:12,info:16,via:16,stage0:8,stage1:8,stage2:8,stage3:8,stage4:8};
const classic={
  city:['#e0ead9','#83c9e7','#ffd078','#ffdc8c'],
  night:['#101e32','#08223c','#6a86ac','#37597f'],
  paper:['#eee6d5','#a3c9c6','#fffef6','#e3d5b7']
};
export function movieStyle(input={}){
  const theme=typeof input?.theme==='string'&&Object.prototype.hasOwnProperty.call(themes,input.theme)?input.theme:'city';
  const p=studio[theme],palette=p?[p.bg,p.water,p.roadMajor,p.building[1]]:classic[theme];
  const [background,water,roads,roof]=palette;
  const style={...presets[theme],theme,title:'',showTitle:true,gpsBar:true,
    overview:false,mapShape:'circle',combined:false,mapSize:100,
    compass:true,dial:'auto',dialSize:100,forward:false,turnOffset:12,markerSize:100,roadWidth:100,dynamics:50,pitch:56,background,water,roads,roof,
    buildingScale:Math.round(100*(p?.buildingScale??(p?1:.72))),opacity:Math.round((p?.buildingOpacity??1)*100)};
  if(p){
    Object.assign(style,{grid:!!p.grid,gradient:true,flow:true,cards:true,stepper:true,summary:true,
      glow:p.flat?0:82,grain:p.paper?54:0,tilt:p.tiltShift?65:0,vignette:Math.round((p.vignette??.55)*100)});
    for(const key of Object.keys(textLengths))style[key]='';
    if(p.terrain)style.relief=Math.round(p.terrain.exaggeration*100);
  }
  if(!input)return style;
  for(const key of Object.keys(style)){
    const v=input[key];
    if(v==null)continue;
    if(key==='mapShape'){
      if(v==='circle'||v==='square')style[key]=v;
    }else if(key==='dial'){
      if(typeof v==='string'&&Object.prototype.hasOwnProperty.call(dialNames,v))style[key]=v;
    }else if(key==='marker'){
      if(['car','arrow','dot'].includes(v))style[key]=v;
    }else if(typeof style[key]==='boolean'){
      if(typeof v==='boolean')style[key]=v;
    }else if(ranges[key]){
      if(Number.isInteger(v)&&v>=ranges[key][0]&&v<=ranges[key][1])style[key]=v;
    }else if(textLengths[key]){
      if(typeof v==='string')style[key]=v.replace(/[\u0000-\u001f]/g,'').slice(0,textLengths[key]).replace(/[\ud800-\udbff]$/,'');
    }else if(key!=='theme'&&typeof v==='string'&&/^#[0-9a-f]{6}$/i.test(v))style[key]=v;
  }
  return style;
}

function settings(input){
  return {...movieStyle(input),auto:input.auto!==false,
    range:Number.isFinite(input.range)&&input.range>=0&&input.range<=1?input.range:.38};
}
export function reusable(input){
  const look=settings(input);
  for(const key of Object.keys(textLengths))delete look[key];
  return look;
}
// Only store differences from the preset for inactive themes. Never nest the book inside itself.
export function switchStyle(opts,theme,override=null){
  const old=settings(opts),book={...opts.styleBook};
  const target=movieStyle({theme}).theme;
  if(old.theme!==target){
    const base=settings({theme:old.theme}),edits={};
    for(const [k,value] of Object.entries(old))if(value!==base[k])edits[k]=value;
    book[old.theme]=edits;
  }
  const saved=old.theme===target?old:book[target];
  const next=settings({...saved,...override,theme:target});
  delete book[target];
  // An old theme may have parameters (such as relief) the new theme does not support.
  for(const k of Object.keys(old))delete opts[k];
  delete opts.relief;
  Object.assign(opts,next,{styleBook:book});
}
