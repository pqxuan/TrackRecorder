package cn.roadlog;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.math.BigDecimal;
import java.util.*;
import org.json.*;

/** All writes are explicit and refer to an order chosen in this session. */
public final class CaptureActivity extends Activity {
    private static final String[] FIELDS={"实际到手费用","实际订单里程","预估费用","预计全程里程"};
    private String day,id;
    private Orders orders;
    private TextView title,status;
    private boolean busy;
    private void button(LinearLayout parent,String caption,Runnable action){
        Button button=new Button(this);
        button.setText(caption);
        button.setOnClickListener(v->{if(!busy)action.run();});
        parent.addView(button);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!((RoadApp)getApplication()).rides()){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        orders=((RoadApp)getApplication()).orders;
        day=getIntent().getStringExtra("day");
        if(day==null){finish();return;}
        if(state!=null)id=state.getString("id");
        ScrollView scroll=new ScrollView(this);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        body.setPadding(pad,pad,pad,pad);
        scroll.addView(body);
        title=new TextView(this);title.setTextSize(20);body.addView(title);
        status=new TextView(this);status.setPadding(0,pad/2,0,pad/2);body.addView(status);
        status.setText("停车后操作。自动查找里程、预估和实收，可修改后一起确认。截图仅在本机处理。");
        button(body,"选择截图 · 自动识别全部",this::pick);
        button(body,"新建订单 / 切换订单",this::choose);
        button(body,"直接手填",()->confirm(Collections.emptyList()));
        button(body,"返回订单页",this::finish);
        setContentView(scroll);
        update();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putString("id",id);super.onSaveInstanceState(b);
    }
    private void update(){title.setText(getString(R.string.order_title,day,id==null?"新订单":"订单 "+id.substring(0,6)));}
    private static String show(JSONObject row,String key){
        if(row==null||row.isNull(key))return "未填";
        boolean km=key.endsWith("eters");
        return BigDecimal.valueOf(row.optLong(key),km?3:2).toPlainString()+(km?" 公里":" 元");
    }
    private void choose(){choose(()->{});}
    private void choose(Runnable selected){
        try{
            JSONArray rows=orders.range(day,day);
            String[] names=new String[rows.length()+1],ids=new String[names.length];
            names[0]="＋ 新建订单";
            for(int i=1;i<names.length;i++){
                JSONObject row=rows.getJSONObject(i-1);
                ids[i]=row.getString("id");
                names[i]=ids[i].substring(0,6)+" · 实收 "+show(row,"cents")+" · 预估 "+show(row,"estimateCents")+
                    "\n实际 "+show(row,"meters")+" · 预计 "+show(row,"estimateMeters");
            }
            new AlertDialog.Builder(this).setTitle(day).setItems(names,(d,i)->{
                id=ids[i];update();status.setText("已选择，请核对订单后再识别。");selected.run();
            }).show();
        }catch(Exception e){failed();}
    }
    private void pick(){
        if(((RoadApp)getApplication()).moving()){status.setText("检测到移动，请停车后再操作。");return;}
        try{
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY,true),1);
        }catch(RuntimeException e){failed();}
    }
    private void error(String message){
        busy=false;status.setText(message);
    }
    private void failed(){
        busy=false;
        status.setText("未保存。请核对订单、权限和可用空间。");
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null){status.setText("已取消，订单未变。");return;}
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){failed();return;}
        scan(()->{
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
            try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
            if(opts.outWidth<240||opts.outHeight<240||opts.outWidth>16000||opts.outHeight>16000)throw new IOException();
            opts.inSampleSize=1;
            while(opts.outWidth/opts.inSampleSize>1800||(long)opts.outWidth*opts.outHeight/opts.inSampleSize/opts.inSampleSize>5000000)opts.inSampleSize*=2;
            opts.inJustDecodeBounds=false;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            try(InputStream in=getContentResolver().openInputStream(uri)){return BitmapFactory.decodeStream(in,null,opts);}
        });
    }
    private void scan(java.util.concurrent.Callable<Bitmap> source){
        busy=true;status.setText("正在本机识别…");
        new Thread(()->{
            Bitmap image=null;
            try{
                image=source.call();
                if(image==null)throw new IOException();
                final List<FareReader.Hit> hits=OrderScan.read(this,image);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    busy=false;
                    if(hits.isEmpty()){
                        error("未找到带明确标签和单位的数值。请打开「更多操作」或司机收入明细。导航剩余里程、计费中和已支付不入账。");
                        return;
                    }
                    confirm(hits);
                });
            }catch(IOException e){runOnUiThread(()->error("无法读取图片，请选本机原始截图。"));}
            catch(Exception|LinkageError|OutOfMemoryError ex){runOnUiThread(()->error("本机识别失败，请换图重试或直接手填。"));}
            finally{if(image!=null)image.recycle();}
        },"local-fare").start();
    }
    private JSONObject current()throws Exception{
        if(id==null)return new JSONObject().put("day",day).put("meta",new JSONObject());
        JSONArray rows=orders.range(day,day);
        for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).getString("id")))return rows.getJSONObject(i);
        throw new IllegalStateException();
    }
    private void confirm(List<FareReader.Hit> hits){
        try{
            JSONObject before=current();
            ScrollView scroll=new ScrollView(this);
            LinearLayout box=new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            int pad=(int)(18*getResources().getDisplayMetrics().density);
            box.setPadding(pad,0,pad,0);scroll.addView(box);
            TextView hint=new TextView(this);
            hint.setText(id==null?"请核对新订单。留空的项目不保存。":
                "请确认是否仍为同一单。留空保留旧值，若已换单请选择「存为下一单」。");
            box.addView(hint);
            Map<String,EditText> inputs=new LinkedHashMap<>();
            Map<String,FareReader.Hit> byKey=new HashMap<>();
            for(FareReader.Hit hit:hits)byKey.put(hit.key,hit);
            boolean overlap=false;
            for(int i:new int[]{2,3,0,1}){
                String key=Orders.KEYS[i];
                FareReader.Hit hit=byKey.get(key);
                if(!hits.isEmpty()&&hit==null)continue;
                boolean km=key.endsWith("eters");
                TextView label=new TextView(this);
                String caption=FIELDS[i]+(km?"（公里）":"（元）")+(hit==null?"":" · "+hit.label);
                if(!before.isNull(key)){
                    caption+="\n当前单已有 "+show(before,key);
                    overlap=true;
                }
                label.setText(caption);box.addView(label);
                EditText input=new EditText(this);
                input.setContentDescription(FIELDS[i]);
                input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
                if(hit!=null)input.setText(BigDecimal.valueOf(hit.units,km?3:2).toPlainString());
                box.addView(input);inputs.put(key,input);
            }
            status.setText("请核对识别结果及订单归属，取消不会保存。");
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title.getText())
                .setView(scroll).setPositiveButton(id==null?"保存新单":"补入当前单",null)
                .setNegativeButton("取消",null)
                .setNeutralButton(id==null?"切换订单":"存为下一单",null).create();
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            if(!hits.isEmpty())button(box,"重新识别",()->{
                dialog.dismiss();
                pick();
            });
            dialog.show();
            boolean verify=overlap||!before.isNull("cents")||
                (!before.isNull("estimateCents")&&byKey.containsKey("estimateMeters"))||
                (!before.isNull("estimateMeters")&&byKey.containsKey("estimateCents"));
            dialog.getButton(-1).setOnClickListener(v->{
                Runnable write=()->save(dialog,before,inputs,byKey,false);
                if(id!=null&&verify){
                    new AlertDialog.Builder(this).setTitle("仍是当前订单？")
                        .setMessage("订单 "+id.substring(0,6)+" 已有相关信息。确认后仅更新本次填写项。")
                        .setNegativeButton("返回核对",null).setPositiveButton("确认同一单",(d,n)->write.run()).show();
                }else write.run();
            });
            dialog.getButton(-3).setOnClickListener(v->{
                if(id!=null)save(dialog,before,inputs,byKey,true);
                else{
                    List<FareReader.Hit> candidates=new ArrayList<>(hits);
                    choose(()->{dialog.dismiss();confirm(candidates);});
                }
            });
        }catch(Exception e){failed();}
    }
    private void save(AlertDialog dialog,JSONObject before,Map<String,EditText> inputs,
                      Map<String,FareReader.Hit> hits,boolean next){
        try{
            JSONObject row=next?new JSONObject().put("day",day).put("meta",new JSONObject()):new JSONObject(before.toString());
            boolean any=false,changed=false;
            for(Map.Entry<String,EditText> item:inputs.entrySet()){
                String key=item.getKey();
                EditText input=item.getValue();
                String text=input.getText().toString().trim();
                if(text.isEmpty())continue;
                int places=key.endsWith("eters")?3:2;
                if(!text.matches("[0-9]{1,"+(8-places)+"}(\\.[0-9]{1,"+places+"})?")){
                    input.setError("请核对数值与小数位数");return;
                }
                any=true;
                int n=new BigDecimal(text).movePointRight(places).intValueExact();
                if(!row.isNull(key)&&row.getInt(key)==n)continue;
                FareReader.Hit hit=hits.get(key);
                row.put(key,n);changed=true;
                row.getJSONObject("meta").put(key,new JSONObject().put("at",System.currentTimeMillis())
                    .put("label",hit!=null&&n==hit.units?hit.label:"手填"));
            }
            if(!any){inputs.values().iterator().next().setError("至少填写一项");return;}
            if(next||id==null)id=orders.add(row);
            else if(changed)orders.update(id,row.put("expected",before));
            update();dialog.dismiss();
            String message=(changed?"已保存 · ":"同值未重复记账 · ")+id.substring(0,6);
            status.setText(message);
            Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
        }catch(Exception ex){Toast.makeText(this,"订单已变化或保存失败，请重新核对",Toast.LENGTH_LONG).show();}
    }
}
