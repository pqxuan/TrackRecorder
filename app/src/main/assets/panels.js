import {styleFields} from './style-editor.js';
import {studio,studioLicense} from './studio-palettes.js';
import {covers} from './theme-covers.js';
import {themes,movieStyle,collections,groupOf} from './movie-style.js';
import {interrupted,btn,icon,warning,tag,stamp,esc,tabs,scrub,offline} from './ui.js';
export const messages={
 ...interrupted,
 COPY_BEGIN:'开始合成分享副本',COPY_DONE:'分享副本已生成',EXPORT_CHECK:'检查导出条件',AUTO_HOLD:'临停，暂停自动结束',AUTO_RELEASE:'恢复自动结束，重新计时',
 AUTO_STILL:'断电静止，开始计时',AUTO_RESUME:'自动结束计时已清除',AUTO_END:'断电静止 10 分钟，已自动保存',
 AUTO_ARM:'本趟自动待命已开启',AUTO_CANCEL:'自动待命已取消',AUTO_POWER:'接电稳定，自动开始',AUTO_MANUAL:'已手动接管',AUTO_START_FAIL:'接电自动开始失败',
 OCR_MODEL_FAIL:'中文识别引擎未能运行，已尝试字形匹配',
 CAMERA_START:'开始行车录像',CAMERA_SEGMENT:'行车录像已分段保存',CAMERA_STOP:'停止行车录像',CAMERA_FAIL:'行车录像异常，请检查权限和空间',
 CLIP_ENTER:'进入录像编辑',CLIP_READY:'录像编辑已加载',CLIP_NULL_FAIL:'录像界面组件未就绪',CLIP_API_FAIL:'系统组件不兼容',CLIP_INIT_FAIL:'录像编辑初始化失败',
 CLIP_CROP:'仅合成保留片段',CLIP_ENCODE:'开始合成录像',CLIP_DONE:'合成录像已完成',CLIP_CANCEL:'录像合成已中止',CLIP_SHORT:'录像帧缺失或不足',
 CLIP_COLOR_FAIL:'不支持该录像的像素格式',CLIP_ENCODE_FAIL:'录像解码或合成失败',
 CLIP_OPEN:'已读取录像',CLIP_INPUT_FAIL:'无法读取录像',CLIP_NO_TIME:'录像缺少时间戳',CLIP_OFFSET:'录像时间校准',CLIP_NO_GPS:'所选时刻无定位',
 BACKUP_RESTORED:'恢复完成',BACKUP_RESTORE_FAIL:'恢复未完成，请检查可用空间并重新预览。本机已有记录不会被覆盖。',
 OFFLINE_MISS:'离线导出前检查发现缺图',OFFLINE_BEGIN:'已确认覆盖，启动离线编码',OFFLINE_DONE:'离线视频已保存',OFFLINE_FAIL:'离线导出未完成，请核对缺图区间及编码状态',
 CACHE_READY:'当前影片缓存覆盖完整',CACHE_MISS:'部分画面缺少本机底图',CACHE_DONE:'沿线底图缓存完成',CACHE_FAIL:'部分底图未保存，可重试补齐',CACHE_CANCEL:'已停止下载，保留已有缓存',
 BACKUP_READY:'已核对备份，等待确认',BACKUP_READ_FAIL:'无法读取备份，请检查文件格式、完整性和可用空间。本机数据未修改。',
 BACKUP_BUSY:'有记录或迁移任务正在运行，请稍后再试',BACKUP_OPEN_FAIL:'无法打开系统文件选择器，请检查文件应用',
 BACKUP_CANCEL:'已取消操作，本机数据不变',BACKUP_SAVED:'备份已保存到所选目录',
 BACKUP_WRITE_FAIL:'备份写入失败。本机数据已保留，请检查存储空间和写入权限，丢弃未完成的备份后重试。',
 WEB_START:'记录页加载异常',START:'开始记录',PAUSE:'已暂停',RESUME:'在同一行程继续记录',SAVE:'行程已保存',RESTORE:'已恢复行程',TRASH:'已移至最近删除',
 FIRST_WAIT:'本段首点等待超过 15 秒',FIRST_FIX:'已写入本段首个定位',NO_FIX:'本段未收到定位',TAIL_GAP:'结束前超过 15 秒未收到定位',
 SCREEN_ON:'设备处于交互状态',SCREEN_OFF:'设备处于非交互状态',SCREEN_UNKNOWN:'无法读取交互状态',
 SEGMENT:'本段记录结束',POINTS:'已写入定位点',SIGNAL_LOST:'暂时无定位',SIGNAL_BACK:'定位已恢复',GAP:'定位中断后开启新段',
 GPS_ON:'系统定位已开启',GPS_OFF:'系统定位已关闭，请开启后再记录',NETWORK_ON:'网络已恢复',NETWORK_OFF:'已离线，轨迹仍保存在本机',
 IMPORT:'GPX 导入成功',GPX:'已生成原始 GPX',GPX_EMPTY:'文件中没有轨迹点',GPX_XML:'无法识别 GPX 文件',
 GPX_NAME_CHECK:'已保存，请确认文件名以 .gpx 结尾',GPX_TIME:'轨迹时间缺失、缺少时区或顺序错误',GPX_POINT:'坐标超出有效范围',REPLAY:'打开行程回放',
 START_FAIL:'服务启动失败，请检查 GPS 和权限',PERMISSION_ON:'精确定位已授权',PERMISSION_DENIED:'需要精确定位，请在系统设置中授权',NOTICE_DENIED:'未允许记录通知',
 STORAGE_ERROR:'存储异常，请检查可用空间后重试',FILE_FAIL:'读写失败，请检查文件、空间及授权',OPEN_FAIL:'无法打开系统选择器',
 FILE_SAVED:'文件已保存',SERVICE_STOPPED:'记录服务被中断',INTERRUPTED:'上次任务已中断',
 SPACE:'存储空间不足，请清理后重试',MOVIE_FAIL:'视频编码失败，请检查设备支持与空间',MAP_LOAD:'底图不完整，请查看缺图时段并联网补齐',
 EXPORT_START:'已开始生成视频',EXPORT_CANCEL:'导出已中止，设置已保留',EXPORT_DONE:'视频已完成',BUSY:'先记录，暂停导出',
 NO_DATA:'没有可供回放的有效定位',IMPORT_FAIL:'导入失败，请检查 GPX 格式',EXPORT_FAIL:'视频未完成，原始行程仍可用'
};
function themeGallery(opts){
  const {theme}=movieStyle(opts),group=groupOf(theme);
  const tabsByGroup=tabs('themeGroup',collections.map(([name])=>name),group);
  const cards=collections.map(([,ids],i)=>
    '<div class="themeList" '+(group===i?'':'hidden')+'>'+ids.map(id=>
      '<button data-action="theme:'+id+'" aria-pressed="'+(id===theme)+'">'+
      '<img alt="" src="data:image/jpeg;base64,'+covers[id]+'">'+
      (id===theme?icon('check'):'')+'<span>'+themes[id]+'</span></button>'
    ).join('')+(ids.includes('terrain')?'<small>选择地形风格会向 Mapzen 在 Amazon S3 上的高程服务请求沿线数据，可能暴露大致区域。</small>':'')+'</div>').join('');
  const {relief}=movieStyle(opts);
  const terrain=relief==null?'':'<label for="relief">地形强度　<output id="reliefValue">'+relief+'%</output></label>'+
    '<input id="relief" type="range" min="0" max="300" step="10" value="'+relief+'">'+
    '<p class="caption">设为 0% 只使用配色。高程数据缺失时请联网补齐或关闭地形。</p>';
  return '<div class="themeTabs">'+tabsByGroup+'</div>'+cards+
    '<p class="caption"><b>当前 · '+themes[theme]+'</b>　'+(studio[theme]?.desc||'经典系列')+'</p>'+
    terrain+'<small class="mapCredit">OpenFreeMap © OpenMapTiles © OpenStreetMap contributors · Terrain Tiles © Mapzen</small>';
}
export function moviePanel(t,track,pct,opts,s,expanded){
  const palette={'#ed4268':'玫红','#006c60':'松绿','#2557da':'蓝色','#a63b00':'赤橙','#7438c2':'紫色'};
  const colors=Object.entries(palette).map(([c,name])=>'<button aria-label="'+name+'" class="'+(opts.color===c?'selected':'')+
    '" data-action="color:'+c+'"><span style="background:'+c+'">'+(opts.color===c?icon('check'):'')+'</span></button>').join('');
  return offline(s)+btn('crop','隐藏敏感路段 · 制作分享副本','tonal full')+
    '<div class="filmStand"><button data-action="zoomFilm" aria-label="放大预览" aria-expanded="false"><canvas width="720" height="1280" class="preview" id="film"></canvas></button>'+
    '<div class="filmInfo"><b>'+themes[movieStyle(opts).theme]+'</b>'+scrub(track,pct,true)+'</div></div>'+
    '<div class="card stack"><div class="row"><h2>轨迹风格</h2>'+tag('9∶16 · 720p')+'</div><p id="mapHint" class="caption" hidden></p>'+
    themeGallery(opts)+
    '<label>成片时长</label>'+tabs('seconds',{15:'15 秒',30:'30 秒',60:'60 秒',90:'90 秒'},opts.seconds)+
    '<details id="advanced" '+(expanded?'open':'')+'><summary>自定义编辑 · 高级设置</summary>'+styleFields(opts,colors)+'</details></div>';
}
export function movieFoot(t,opts,error,busy,exists,recording){
  if(busy)return '<div class="foot"><p id="stage">'+(opts.private?'准备分享副本…':'准备地图…')+'</p><progress id="progress" value="0" max="1"></progress>'+btn('cancel','中止导出','full')+'</div>';
  const retry=error||t.job==='retry';
  const note=recording?warning('先记录，暂停导出。暂停或保存行程后即可重试。','home','返回记录页'):
    error?warning((messages[error]||messages.EXPORT_FAIL)+'（'+esc(error)+'）。原行程与设置已保留。','errors:'+error,'查看诊断'):
    retry?warning('上次视频未完成，原行程和设置已保留。','logs','查看诊断'):'';
  return '<div class="foot">'+note+(exists?'<p class="caption">'+(opts.private?'已完成的分享副本':'最近完成的视频 · 完整行程')+'</p><div class="row wrap">'+btn('moviePlay','播放','tonal','play')+btn('movieSave','保存')+btn('movieShare','分享')+btn('movieDelete','删除','danger')+'</div>':'')+
    (!recording?btn('encode',(retry?'用原设置重试':opts.private?'导出分享副本':'导出 MP4')+' · '+opts.seconds+' 秒 · 9∶16','primary full','video'):'')+'</div>';
}
export function settings(s){
  const choice=(k,text,detail,symbol)=>btn(k,'<span class="grow">'+text+'<small>'+detail+'</small></span>'+icon('next'),'setting',symbol);
  const on=s.rides!==false;
  const mode='<button data-action="rideMode" role="switch" aria-checked="'+on+'" class="setting">'+icon('receipt')+
    '<span class="grow">网约车模式<small>'+(on?'显示订单、截图识单与收入':'纯记录 · 已隐藏订单，原有数据保留')+'</small></span>'+
    '<span class="rideSwitch" aria-hidden="true"></span></button>';
  return mode+choice('cameraOpen','行车录像',s.filming?'正在录像 · 点按管理':s.linked?'跟随 GPS 启停 · 已开启':'联动录像、横版规格、实时预览与原片','video')+choice('automation','自动启停 · 试用',s.drive==='driving'?'本趟自动记录':'手动模式 · 仅本趟可开启','record')+choice('videos','本机视频','管理完整行程视频和分享副本','video')+choice('areas','离线地图','查看沿线缓存范围和占用空间','road')+choice('backup','备份与迁移',on?'保存本机行程、GPS 与订单':'保存行程及迁移本机数据','export')+choice('logs','帮助与诊断','查看、导出或清空本机事件','help')+choice('trash','最近删除','行程保留 7 天，可手动恢复','trash')+
    choice('choose','导入 GPX','支持带时间戳的轨迹文件，最大 24 MiB','import')+
    choice('system','系统权限与电池','精确定位'+(s.fine?'已授权':'未授权')+' · 通知'+(s.notice?'已开启':'未开启'),'settings')+
    '<div class="card"><h3>设备状态</h3><p class="caption">系统省电模式 · '+(s.low?'开启':'关闭')+'<br>后台限制 · '+
    (s.restricted==null?'无法检测':s.restricted?'已限制':'未检测到限制')+'<br>厂商额外限制 · 无法检测</p></div>'+
    '<div class="card"><h3>数据与隐私</h3><p class="caption">定位和诊断保存在本机。行程记录还会保存定位时的息屏、省电及电池信息，供核对记录质量。这些设备信息不会写进 GPX 和视频。联网查看地图、主动缓存或制片时，应用会向 OpenFreeMap 请求本机缺少的底图，启用地形时还会向 Amazon S3 请求沿线 Mapzen 高程数据。服务方可推断大致区域。断网不影响记录。卸载会移除应用内数据，请先保存所需文件。</p>'+
    '<small>轨迹记录仪 '+esc(s.version)+'<br>OpenFreeMap © OpenMapTiles © OpenStreetMap contributors</small>'+
    '<details><summary>Route Map Studio · MIT 许可</summary><pre class="studioLicense">'+esc(studioLicense)+'</pre></details></div>';
}
export function selectLogs(rows,filter,ref,code,query,day){
  const words=query.trim().toUpperCase().split(/\s+/);
  const indices=[];
  rows.forEach((r,i)=>{
    if(filter!=='all'&&r.group!==filter||ref&&(!r.ref||!ref.startsWith(r.ref))||code&&code!==r.code)return;
    if(day){
      const d=new Date(r.time);
      if(day!==[d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-'))return;
    }
    const haystack=[r.code,r.ref,r.result,messages[r.code],stamp(r.time),r.version].join(' ').toUpperCase();
    if(words.every(q=>haystack.includes(q)))indices.push(i);
  });
  return indices;
}
export function logResults(rows,indices){
  const groups={gps:'记录',map:'地图',export:'导出',system:'系统'};
  return '<p class="caption" role="status">匹配 '+indices.length+' / '+rows.length+' 条。仅导出匹配项，清空会移除全部日志。</p>'+
    (indices.length?[...indices].reverse().map(i=>{
      const r=rows[i],ref=/^[0-9a-f]{8}$/.test(r.ref)?r.ref:'';
      return '<details class="card"><summary>'+esc(messages[r.code]||r.code)+
        '<small>'+stamp(r.time)+' · '+esc(groups[r.group]||'系统')+'</small></summary><p class="caption">'+
        esc([r.code,r.result,r.ref,r.code==='CLIP_OFFSET'?r.count+' 毫秒':r.count?r.count+' 点':'',r.version,'API '+r.api,r.brand].filter(Boolean).join(' · '))+
        '</p>'+(ref?btn('related:'+ref,'查看同编号事件','tonal'):'')+'</details>';
    }).join(''):'<p>暂无相关事件</p>');
}
export function logs(filter,ref,code,query,day){
  return tabs('filter',{all:'全部',gps:'记录',map:'地图',export:'导出',system:'系统'},filter)+
    (ref||code?btn('logs','清除关联 · '+esc(code||ref.slice(0,8)),'tonal'):'')+
    '<div class="orderFields"><input id="logQuery" type="search" maxlength="80" autocomplete="off" aria-label="搜索诊断" placeholder="错误码、事件、编号或时间" value="'+esc(query)+'"></div>'+
    '<div class="row dayPicker"><input type="date" id="logDay" aria-label="诊断日期" value="'+esc(day)+'">'+btn('logs','重置筛选','outline')+'</div>'+
    '<p class="caption">本机近 14 天内最新 500 条事件。可输入多个关键词，用空格分开。</p><div id="logResults"></div>';
}

export function movieList(rows){
  return '<p class="caption">这里保留本应用生成的地图视频。删除行程或清空日志不会删除成片。另存到其他目录的文件由系统文件管理器管理。</p>'+
    (rows.length?rows.map((item,i)=>'<section class="card stack"><div class="row wrap"><h2>'+
      (item.private?'分享副本':'完整行程')+'</h2>'+tag((item.size/1048576).toFixed(2)+' MiB')+'</div>'+
      '<p class="caption">生成于 '+stamp(item.modified)+'</p><div class="row wrap">'+
      btn('moviePlay:'+i,'播放','tonal','play')+btn('movieSave:'+i,'保存')+btn('movieShare:'+i,'分享')+
      btn('movieDelete:'+i,'删除','danger')+'</div></section>').join(''):
      '<div class="empty">'+icon('video')+'<h2>暂无本机视频</h2><p class="caption">可从行程详情导出视频。</p></div>');
}
