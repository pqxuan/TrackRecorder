import {btn,warning} from './ui.js';

export function automation(s,active){
  const permitted=s.fine&&s.gps&&s.notice;
  const status=active?'正在记录或存在未结束的行程':'仅本趟启用，重启应用后回到手动模式';
  const permission=!s.fine||!s.notice?warning('自动开始前需要精确定位和通知权限。请到系统设置允许。','system','应用权限'):
    !s.gps?warning('系统定位已关闭。','gpsSettings','打开定位设置'):'';
  return '<section class="card"><h2>接通电源自动开始</h2><p>停车时开启本次待命。保持记录首页在前台，连续检测到外接电源 10 秒后开始记录。</p>'+
    '<p>已在充电时也会开始倒计时。切页、切到后台、锁屏或待命超过 30 分钟会取消待命。开始后可锁屏继续记录。</p></section>'+
    '<section class="card"><h2>断电停车后自动保存</h2><p>仅本次自动开始的行程适用。断电并连续静止 10 分钟，定位可靠时才结束。移动、重新接电或信号丢失会清除倒计时。</p>'+
    '<p>临停时可暂停自动结束，GPS 会继续记录。恢复后重新计时。手动接管后，本趟行程需手动结束。车库内可能无法自动结束，请检查记录状态。</p></section>'+
    '<p class="caption">本功能不会区分车载电源和普通充电器。只在准备出发时开启，不申请后台定位权限。</p>'+
    '<p>'+status+'</p>'+permission+
    (s.drive==='driving'?driveHint(s):
      !active&&permitted?btn('autoArm','开启本次自动待命','primary full'):btn('home','返回记录页','tonal full'));
}

export function driveHint(s,saved){
  if(s.drive==='ready'){
    const text=s.autoIn>=0?'已接电 · 约 '+s.autoIn+' 秒后记录':'等待接通车载电源';
    return '<div class="card"><b>'+text+'</b><p class="caption">离开记录页将取消待命</p>'+btn('manual','取消待命','tonal full')+'</div>';
  }
  if(s.drive==='starting')return '<p class="caption">已接电，正在启动记录…</p>';
  if(s.drive==='driving'){
    const n=s.autoStopIn;
    const text=s.autoHeld?'自动结束已暂停 · GPS 继续记录':n>=0?'断电静止 · 约 '+Math.floor(n/60)+' 分 '+n%60+' 秒后保存':'已自动开始';
    return '<div><b>'+text+'</b><div class="row wrap">'+
      btn('autoHold:'+(s.autoHeld?'resume':'hold'),s.autoHeld?'恢复自动结束':'临停 · 暂停自动结束','tonal')+
      btn('manual','手动接管','outline')+'</div></div>';
  }
  if(saved)return btn('detail:'+s.autoSaved,'已自动保存 · 查看行程','tonal full');
  return '';
}
