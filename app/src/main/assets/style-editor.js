import {movieStyle,dialNames,ranges,textLengths,themes} from './movie-style.js';
import {studio} from './studio-palettes.js';
import {btn,esc,tabs} from './ui.js';

function slider(o,key,title,unit='%'){
  const [min,max]=ranges[key],id=key==='stroke'?'lineWidth':key;
  return '<div><label for="'+id+'">'+title+'<output id="'+key+'Value">'+o[key]+unit+'</output></label>'+
    '<input id="'+id+'" data-style="'+key+'" type="range" min="'+min+'" max="'+max+'" value="'+o[key]+'"></div>';
}
function checks(o,fields){
  return '<div class="styleChecks">'+Object.entries(fields).filter(([key])=>key in o).map(([key,label])=>
    '<label><input type="checkbox" id="'+key+'" data-style="'+key+'" '+(o[key]?'checked':'')+'> '+label+'</label>').join('')+'</div>';
}
function choice(o,key,label,values){
  return '<label class="componentChoice">'+label+'<select id="'+key+'" data-style="'+key+'">'+
    Object.entries(values).map(([value,text])=>'<option value="'+value+'" '+(o[key]===value?'selected':'')+'>'+text+'</option>').join('')+
    '</select></label>';
}
function field(o,key,label,placeholder){
  const id=key==='title'?'filmTitle':key;
  return '<div><label for="'+id+'">'+label+'</label><input id="'+id+'" data-style="'+key+'" maxlength="'+textLengths[key]+
    '" placeholder="'+placeholder+'" value="'+esc(o[key])+'"></div>';
}
function color(o,key,label){
  const id=key==='color'?'lineColor':key;
  return '<div class="paletteInput"><label for="'+id+'">'+label+'</label>'+
    '<input aria-label="选取'+label+'" type="color" data-picker="'+key+'" value="'+o[key]+'">'+
    '<input id="'+id+'" data-style="'+key+'" maxlength="7" spellcheck="false" value="'+o[key]+'"></div>';
}
function section(id,title,body,open=false){
  return '<details data-tools="'+id+'" '+(open?'open':'')+'><summary>'+title+'</summary><div class="stack">'+body+'</div></details>';
}
export function styleFields(opts,colors){
  const o=movieStyle(opts),p=studio[o.theme];
  const trail='<div class="colors">'+colors+'</div>'+color(o,'color','路线色')+
    slider(o,'stroke','路线宽度','')+
    '<label>行驶标记</label>'+tabs('marker',{car:'车辆',arrow:'箭头',dot:'圆点'},o.marker)+
    slider(o,'markerSize','标记大小')+(p?checks(o,{flow:'轨迹流光',gradient:'渐变路线'})+slider(o,'glow','发光强度'):'');
  const joined=o.compass&&o.overview&&o.combined;
  const components=checks(o,{compass:'行驶指南针',overview:'全程小地图'})+
    '<div class="componentBox stack" id="dialTools" '+(o.compass?'':'hidden')+'>'+
    choice(o,'dial','指南针风格',dialNames)+
    '<div id="dialSizing" '+(joined?'hidden':'')+'>'+slider(o,'dialSize','指南针大小')+'</div>'+
    '<small>指针朝前，刻度随行驶方向转动。主题色随路线颜色调整。</small></div>'+
    '<div class="componentBox stack" id="mapTools" '+(o.overview?'':'hidden')+'>'+
    choice(o,'mapShape','小地图形状',{circle:'圆形',square:'方形'})+slider(o,'mapSize','小地图大小')+
    '<div id="joinTools" '+(o.compass?'':'hidden')+'>'+checks(o,{combined:'合并指南针'})+
    '<small>合并时刻度环绕小地图，指针朝上，地图按航向转动。大小跟随小地图。</small></div>'+
    '<small>浅线为全程，彩线为已走里程，亮点标记当前位置。单独显示时北向朝上。</small></div>'+
    checks(o,{showTitle:'顶部标题',gpsBar:'GPS 顶栏',stepper:'里程进度条',cards:'阶段卡',
    labels:'地图地名',stats:'底部仪表',summary:'结尾总结卡',buildings:'建筑',grid:'地图网格'});
  const words=field(o,'title','视频标题','自动标题 · 最多 14 字')+(p?
    field(o,'subtitle','标题后半','主题色文字')+field(o,'badge','GPS 标签','GPS 记录')+field(o,'info','GPS 小字','行驶用时')+
    field(o,'via','结尾路线摘要','行程回顾')+
    '<p class="caption">按已行驶里程依次显示阶段卡。地点名称可自行填写，留空使用默认文字。</p>'+
    ['起点出发','行程四分之一','已过半程','最后四分之一','到达终点'].map((label,i)=>field(o,'stage'+i,['起点','25%','半程','75%','终点'][i]+'卡片',label)).join(''):'');
  const map=color(o,'background','背景色')+color(o,'roads','道路色')+color(o,'water','水域色')+color(o,'roof','建筑色')+
    slider(o,'roadWidth','道路宽度')+slider(o,'buildingScale','建筑高度')+slider(o,'opacity','建筑不透明度')+
    (p?slider(o,'grain','纸张颗粒')+slider(o,'tilt','移轴模糊')+slider(o,'vignette','边缘暗角'):'');
  const camera='<label>镜头方向</label>'+tabs('facing',{classic:'经典运镜',forward:'车头朝上'},o.forward?'forward':'classic')+
    (o.forward?slider(o,'turnOffset','转弯偏移上限','°')+
    '<p class="caption">0° 严格朝行驶方向。调高后，镜头会提前向弯内偏转，直行时自动回正。停车保持上次方向。</p>':'')+
    slider(o,'dynamics','镜头动感')+slider(o,'pitch','镜头倾斜角','°')+
    '<label>镜头模式</label>'+tabs('mode',{auto:'随车速',fixed:'固定远近'},opts.auto?'auto':'fixed')+
    (opts.auto?'<p class="caption">持续低速时拉近，高速时平缓拉远。缺少实测速度时保持原视角。</p>':
    '<label for="range">跟拍远近</label><div class="line"><small>近</small><input type="range" id="range" min="0" max="100" value="'+opts.range*100+'"><small>远</small></div>');
  return '<div class="stack styleFields"><p class="caption">本行程按风格自动保存修改，成片时长共用。轻触上方画面可放大预览。</p>'+
    section('trail','轨迹与标记',trail,true)+section('components','画面组件',components)+section('words',p?'标题、阶段卡与摘要':'视频标题',words)+
    section('map','地图与质感',map)+section('camera','镜头与跟拍',camera)+
    '<h3>'+themes[o.theme]+' · 我的风格</h3><div class="styleActions">'+
    btn('saveStyle','保存本款','tonal')+btn('usePreset','套用本款','outline')+'</div>'+
    btn('useStyle','套用上次保存的风格','outline full')+
    '<p class="caption">每款可在本机保存一份样式，供其他行程套用。标题和行程文字仅保留在当前行程。</p>'+
    btn('resetStyle','恢复本款默认设置','danger full')+'</div>';
}
