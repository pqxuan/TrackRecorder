import {btn,esc,date,warning} from './ui.js';
export function inventory(info,title){
  return '<section class="card"><h2>'+title+'</h2>'+
    '<div class="row wrap"><b>'+info.trips+' 趟已保存行程</b><span>'+info.points+' 个原始点</span></div>'+
    (info.trips?'<p class="caption">'+date(info.start)+' 至 '+date(info.end)+'</p>':'')+'</section>';
}
export function backupPanel(info,recording,feedback){
  return (feedback?'<div class="card" role="status">'+esc(feedback)+'</div>':'')+
    inventory(info,'本机可备份内容')+
    '<p class="caption">包含完整 GPS、分段与记录质量、每趟地图视频设置。不含未结束行程、最近删除、视频和诊断日志。</p>'+
    '<p class="caption">可读取原版备份，仅导入已保存行程和关联的轨迹数据、视频设置。分享副本的裁剪范围只保留在本机。</p>'+
    warning('备份未经加密，包含精确位置和时间。请在系统文件选择器中选择可信的本机目录或移动存储。')+
    (recording?warning('正在记录，请暂停或保存后再操作。','home','返回记录页'):
      btn('backupWrite','选择位置并导出备份','primary full','export')+
      btn('backupRead','选择备份并预览','outline full','import'))+
    (info.savedName?'<p class="caption">上次写入所选目录的文件 · '+esc(info.savedName)+'</p>':'');
}

export function previewPanel(info){
  return inventory(info,'备份内容 · '+date(info.created))+
    '<section class="card"><h2>预计新增</h2><p>'+info.addTrips+' 趟行程 · '+info.addPoints+' 个定位点</p></section>'+
    '<section class="card"><h2>保留本机数据</h2><p>跳过 '+info.skipTrips+' 趟相同行程。</p>'+
    '<small>已删除到回收站的行程也按已有记录处理。同编号的本机修改保留。</small></section>'+
    '<p class="caption">目前只在临时区域核对，尚未写入行程。返回将清除预览。</p>';
}
