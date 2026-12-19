import {btn,esc,icon,tabs,ib} from './ui.js';

export function today(now=new Date()){
  return [now.getFullYear(),String(now.getMonth()+1).padStart(2,'0'),String(now.getDate()).padStart(2,'0')].join('-');
}
export function validDay(day){
  if(!/^[1-9]\d{3}-\d\d-\d\d$/.test(day))return false;
  const date=new Date(day+'T00:00:00Z');
  return !Number.isNaN(+date)&&date.toISOString().slice(0,10)===day;
}
export function parseUnits(text,places){
  const value=text.trim().replace('。','.').replace('．','.');
  if(!/^[0-9]+(\.[0-9]+)?$/.test(value))return null;
  const [whole,fraction='']=value.split('.');
  if(fraction.length>places)return null;
  const units=Number(whole+fraction.padEnd(places,'0'));
  return units<=99999999?units:null;
}
export function decimal(n,digits){
  const s=String(n).padStart(digits+1,'0');
  return s.slice(0,-digits)+'.'+s.slice(-digits);
}
export const money=n=>n==null?'待结算':'¥'+decimal(n,2);
export const distance=n=>n==null?'待补里程':decimal(n,3).replace(/\.?0+$/,'')+' 公里';
export function totals(rows){
  let cents=0,meters=null,count=0;
  for(const row of rows){if(row.cents==null)continue;cents+=row.cents;if(row.meters!=null)meters=(meters??0)+row.meters;count+=row.count??1}
  return {count,cents,meters};
}
const datePicker=(id,value)=>'<input type="date" id="'+id+'" value="'+esc(value)+'" min="1000-01-01" max="9999-12-31" aria-label="订单日期">';
export function orderRows(rows){
  return rows.map(r=>btn('orderEdit:'+esc(r.id),'<span class="grow"><b>'+money(r.cents)+'</b><small>'+esc(r.day)+' · '+esc((r.id||'').slice(0,6))+(r.estimateCents==null?'':' · 预估 '+money(r.estimateCents))+'</small></span><span>'+distance(r.meters)+'</span>'+icon('next'),'trip','receipt')).join('');
}
export function ledger(day,rows){
  const {cents,meters,count}=totals(rows);
  return '<div class="row dayPicker">'+datePicker('ledgerDay',day)+btn('today','今天','tonal')+'</div>'+
    (rows.length?'<section class="card income"><span>当日已记录收入（仅统计实收）</span><strong>'+(count?money(cents):'待结算')+'</strong>'+
    '<div class="row wrap"><span>'+count+' 单</span><span>订单里程 '+distance(meters)+'</span></div></section>'+
    '<h3>当日订单</h3>'+orderRows(rows):
    '<div class="empty">'+icon('receipt')+'<h2>暂无记录</h2><p>可以新增当天订单，也可以选择其他日期补录。</p></div>');
}
export function orderForm(draft){
  const field=(key,label,places,unit)=>'<label>'+label+'（'+unit+'）<input type="text" inputmode="decimal" autocomplete="off" maxlength="16" placeholder="最多 '+places+' 位小数" id="'+key+'" value="'+esc(draft[key])+'"></label>';
  return '<div class="card stack orderFields"><label>订单日期'+datePicker('day',draft.day)+'</label>'+
    field('amount','实际到手费用',2,'元')+field('km','实际订单里程',3,'公里')+
    btn('mileTrips','从 GPS 片段估算','tonal full','road')+
    field('estimate','平台预估费用',2,'元')+field('expectedKm','预计全程里程',3,'公里')+
    '<small>可分次保存，未知请留空。统计只计已填实收的订单和已填实际里程。</small>'+
    Object.entries(draft.meta||{}).map(([key,m])=>'<small>'+({cents:'实收',meters:'实际里程',estimateCents:'预估费用',estimateMeters:'预计里程'})[key]+' · '+esc(({本单收入:'截图 · 价格详情 · ',行驶里程:'截图 · 价格详情 · ',全程预估:'截图 · 更多操作 · ',预估金额:'截图 · 更多操作 · ',司机总收入:'截图 · 收费明细 · ',司机劳动报酬:'截图 · 收费明细 · '})[m.label]||'')+esc(m.label)+' · '+esc(new Date(m.at).toLocaleString())+'</small>').join('')+
    '<p class="danger" role="alert" id="orderError"></p></div>'+
    '<p class="caption">请停车后录入。订单里程单独保存，不会改变 GPS 总里程。收入只保存在本机。</p>';
}

const iso=d=>d.toISOString().slice(0,10);
const dateAt=day=>new Date(day+'T00:00:00Z');
const step=(day,n)=>{
  const d=dateAt(day);d.setUTCDate(d.getUTCDate()+n);return iso(d);
};
export function bounds(day,unit){
  let from=day,to=day;
  if(unit==='week'){
    const weekday=(dateAt(day).getUTCDay()+6)%7;
    from=step(day,-weekday);to=step(day,6-weekday);
    if(!validDay(from))from='1000-01-01';
    if(!validDay(to))to='9999-12-31';
  }
  if(unit==='month'){
    from=day.slice(0,7)+'-01';
    const d=dateAt(from);d.setUTCMonth(d.getUTCMonth()+1,0);to=iso(d);
  }
  if(unit==='year'){from=day.slice(0,4)+'-01-01';to=day.slice(0,4)+'-12-31'}
  return {from,to};
}
export function adjacent(day,unit,dir){
  const {from,to}=bounds(day,unit);
  const next=dir<0?step(from,-1):step(to,1);
  return validDay(next)?next:day;
}
export function groups(rows,unit){
  const parts=new Map();
  for(const row of rows){
    const key=row.day.slice(0,unit==='year'?7:10);
    const part=parts.get(key)||{key,count:0,cents:0,meters:null};
    part.count+=row.count;part.cents+=row.cents;if(row.meters!=null)part.meters=(part.meters??0)+row.meters;
    parts.set(key,part);
  }
  return [...parts.values()].sort((a,b)=>b.key.localeCompare(a.key));
}
const periods={day:'日',week:'周',month:'月',year:'年'};
export function incomePanel(anchor,unit,rows){
  const {from,to}=bounds(anchor,unit);
  const {count,cents,meters}=totals(rows);
  const top=tabs('incomeUnit',periods,unit)+
    '<div class="row scope">'+ib('incomeStep:-1','上一期','back')+'<b>'+from+' 至 '+to+'</b>'+ib('incomeStep:1','下一期','next')+'</div>';
  if(!count)return top+'<div class="empty">'+icon('receipt')+'<h2>暂无记录</h2><p>本期还没有录入订单</p></div>';
  const average=Math.floor((cents+Math.floor(count/2))/count);
  return top+'<section class="card income"><span>本期已记录收入</span><strong>'+(count?money(cents):'待结算')+'</strong>'+
    '<div class="row wrap"><div>订单数<b>'+count+' 单</b></div><div>平均每单<b>'+money(average)+'</b></div>'+
    '<div>订单里程<b>'+distance(meters)+'</b></div></div></section>'+
    '<p class="caption">按订单日期合计实收，里程只累计实收订单已填的实际里程。单均收入四舍五入到分。</p>'+
    (unit==='day'?'':'<h3>按'+(unit==='year'?'月':'日')+'汇总</h3><div class="card breakdown">'+
    groups(rows,unit).map(r=>'<div class="row wrap"><span>'+r.key+'<small>'+r.count+' 单 · '+distance(r.meters)+'</small></span><b>'+money(r.cents)+'</b></div>').join('')+'</div>');
}
