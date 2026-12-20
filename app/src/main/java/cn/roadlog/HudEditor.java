package cn.roadlog;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;

/** Saved appearance is shared by live view and future exports. Never persist income or a location. */
final class HudEditor {
    static final String[] STYLES={"彩色表盘","数字卡片","竞速条"};
    static final String[] DIALS={"跟随仪表风格","精刻圆盘","极简刻度","竞速方框"};
    static final int[] COLORS={0xff58f5c0,0xff74caff,0xffffbb47,0xffff6681,0xffffffff};
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("hud-style",Context.MODE_PRIVATE);}
    static boolean compassEnabled(Context c){return prefs(c).getBoolean("compass",true);}
    static boolean needsOverview(Context c){
        var p=prefs(c);
        return p.getBoolean("route",true)&&p.getInt("mapKind",0)>0;
    }
    static void load(Context c,DashHud hud){
        var p=prefs(c);
        hud.style=Math.max(0,Math.min(2,p.getInt("style",0)));
        hud.accent=p.getInt("accent",COLORS[0]);hud.size=p.getInt("size",100);
        hud.opacity=p.getInt("opacity",70);hud.caption=p.getString("caption","");
        hud.mapKind=Math.max(0,Math.min(2,p.getInt("mapKind",0)));
        hud.combine=p.getBoolean("combine",false);
        hud.compassStyle=Math.max(0,Math.min(DIALS.length-1,p.getInt("compassStyle",0)));
        hud.compass=p.getBoolean("compass",true);
        hud.route=p.getBoolean("route",true);hud.speed=p.getBoolean("speed",true);
        hud.mileage=p.getBoolean("mileage",true);hud.clock=p.getBoolean("clock",hud.clock);
        hud.altitude=p.getBoolean("altitude",hud.altitude);hud.grade=p.getBoolean("grade",hud.grade);
        hud.raiseMap=p.getBoolean("raiseMap",false);hud.raiseSpeed=p.getBoolean("raiseSpeed",false);
    }
    private static void save(Context c,DashHud h){

        prefs(c).edit().putInt("style",h.style).putInt("accent",h.accent).putInt("size",h.size)
            .putInt("opacity",h.opacity).putString("caption",h.caption)
            .putBoolean("compass",h.compass).putInt("compassStyle",h.compassStyle)
            .putInt("mapKind",h.mapKind).putBoolean("combine",h.combine)
            .putBoolean("route",h.route).putBoolean("speed",h.speed).putBoolean("mileage",h.mileage)
            .putBoolean("clock",h.clock).putBoolean("altitude",h.altitude).putBoolean("grade",h.grade)
            .putBoolean("raiseMap",h.raiseMap).putBoolean("raiseSpeed",h.raiseSpeed).apply();
    }
    private final Activity host;
    private final DashHud edit;
    private final LinearLayout fields;
    private final View example;
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private void flag(String title,boolean value,Consumer<Boolean> change){
        CheckBox box=new CheckBox(host);box.setText(title);box.setChecked(value);box.setMinHeight(dp(46));
        box.setOnCheckedChangeListener((v,on)->{change.accept(on);example.invalidate();});
        fields.addView(box,-1,-2);
    }
    private void slider(String name,int min,int max,int value,Consumer<Integer> change){
        TextView text=new TextView(host);text.setText(name+"  "+value+"%");fields.addView(text);
        SeekBar bar=new SeekBar(host);bar.setMax(max-min);bar.setProgress(value-min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int pos,boolean touch){
                change.accept(min+pos);text.setText(name+"  "+(pos+min)+"%");example.invalidate();
            }
        });
        fields.addView(bar,-1,dp(44));
    }
    private Spinner select(String[] names,int current,Consumer<Integer> change){
        Spinner selector=new Spinner(host);
        selector.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,names));
        selector.setSelection(current);
        selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> v,View item,int i,long id){change.accept(i);example.invalidate();}
        });
        fields.addView(selector,-1,dp(48));return selector;
    }
    static DashHud live(Context context){
        DashHud settings=new DashHud();
        settings.altitude=true;settings.grade=true;
        load(context,settings);
        settings.clock=true;
        return settings;
    }
    HudEditor(Activity host,DashHud source,Consumer<DashHud> applied){
        this.host=host;edit=source.copy();
        DashTrack demo=new DashTrack();
        for(int i=0;i<=20;i++)demo.add(new DashTrack.Point(i*1000,0.5+i*.00000035,0.5-i*i*.00000002,
            17,120+i*.5,12540+i*15,false,0,0,5,1));
        LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);
        example=new View(host){
            @Override protected void onDraw(Canvas c){
                int w=getWidth(),h=getHeight();
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setShader(new LinearGradient(0,0,0,h,0xff81aec1,0xff213941,Shader.TileMode.CLAMP));
                c.drawRect(0,0,w,h,paint);
                edit.draw(c,w,h,demo,12000);
            }
        };
        int height=host.getResources().getConfiguration().screenHeightDp;
        body.addView(example,-1,dp(Math.max(72,Math.min(180,height/4))));
        ScrollView scroll=new ScrollView(host);
        fields=new LinearLayout(host);fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(16),dp(8),dp(16),dp(10));scroll.addView(fields);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,dp(Math.max(80,Math.min(350,height/2-60)))));
        TextView hint=new TextView(host);hint.setText("上方为示例。选择「时间和全部已选行程水印」后，勾选的项目会永久写入新原片。已录制的内容无法移除。");
        fields.addView(hint);
        select(STYLES,edit.style,i->edit.style=i);
        int color=0;
        for(int i=0;i<COLORS.length;i++)if(COLORS[i]==edit.accent)color=i;
        select(new String[]{"薄荷绿","天蓝","琥珀","玫红","白色"},color,i->edit.accent=COLORS[i]);
        CheckBox compass=new CheckBox(host);compass.setText("行驶指南针水印");compass.setMinHeight(dp(48));
        compass.setChecked(edit.compass);fields.addView(compass,-1,-2);
        Spinner dial=select(DIALS,edit.compassStyle,v->edit.compassStyle=v);
        dial.setContentDescription("指南针风格");dial.setEnabled(edit.compass);
        CheckBox map=new CheckBox(host);map.setText("小地图");map.setMinHeight(dp(48));
        map.setChecked(edit.route);fields.addView(map,-1,-2);
        CheckBox join=new CheckBox(host);join.setText("将指南针与全程地图合并");join.setMinHeight(dp(48));
        join.setChecked(edit.combine);
        Spinner shape=select(new String[]{"周边轨迹","全程 · 圆形","全程 · 方形"},edit.mapKind,i->{
            edit.mapKind=i;join.setEnabled(edit.compass&&edit.route&&i!=0);
        });
        shape.setContentDescription("小地图范围与形状");
        fields.addView(join,-1,-2);
        Runnable enable=()->{
            dial.setEnabled(edit.compass);shape.setEnabled(edit.route);
            join.setEnabled(edit.compass&&edit.route&&edit.mapKind!=0);example.invalidate();
        };
        compass.setOnCheckedChangeListener((v,on)->{edit.compass=on;enable.run();});
        map.setOnCheckedChangeListener((v,on)->{edit.route=on;enable.run();});
        join.setOnCheckedChangeListener((v,on)->{edit.combine=on;example.invalidate();});
        enable.run();
        TextView explain=new TextView(host);
        explain.setText("实景显示起点到当前的路线。行程结束后合成时显示全程与里程百分比。");
        fields.addView(explain,-1,-2);
        EditText title=new EditText(host);title.setSingleLine();title.setHint("自定义文字（可留空，最多 14 字）");
        title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(14)});title.setText(edit.caption);
        title.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){edit.caption=s.toString().trim();example.invalidate();}
        });
        fields.addView(title,-1,-2);
        slider("仪表大小",70,110,edit.size,v->edit.size=v);
        slider("底色不透明度",0,100,edit.opacity,v->edit.opacity=v);
        flag("车速",edit.speed,v->edit.speed=v);flag("上移车速",edit.raiseSpeed,v->edit.raiseSpeed=v);
        flag("累计里程",edit.mileage,v->edit.mileage=v);
        flag("上移路线和里程",edit.raiseMap,v->edit.raiseMap=v);
        if(host instanceof CameraActivity||edit.has(OriginalMarks.TIME)){
            TextView clock=new TextView(host);
            clock.setText("日期和时间 · 原片始终保留");clock.setMinHeight(dp(44));
            fields.addView(clock,-1,-2);
        }else flag("日期和时间",edit.clock,v->edit.clock=v);
        flag("GPS 海拔",edit.altitude,v->edit.altitude=v);flag("估算坡度",edit.grade,v->edit.grade=v);
        new AlertDialog.Builder(host).setTitle("行程水印").setView(body).setPositiveButton("保存",(d,i)->{
            save(host,edit);applied.accept(edit);
        }).setNegativeButton("取消",null).setNeutralButton("恢复默认",(d,i)->{
            DashHud reset=new DashHud();reset.clock=true;reset.altitude=true;reset.grade=true;
            save(host,reset);load(host,edit);applied.accept(edit);
        }).show();
    }
}
