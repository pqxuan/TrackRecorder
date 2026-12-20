package cn.roadlog;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import java.util.Locale;

/** Shared preview and output artwork, in units of 1/720 of the shorter image dimension. */
final class DashHud {
    private static final int WHITE=0xfff7fffd,AQUA=0xff58f5c0,FAINT=0xffc6dde0,PLATE=0xb30a171e;
    boolean combine;
    int baked;
    boolean has(int mark){return (baked&mark)!=0;}
    int fields(){
        return (clock?OriginalMarks.TIME:0)|(compass?OriginalMarks.COMPASS:0)|
            (speed?OriginalMarks.SPEED:0)|(mileage?OriginalMarks.DISTANCE:0)|
            (route?OriginalMarks.MAP:0)|(altitude?OriginalMarks.ALTITUDE:0)|
            (grade?OriginalMarks.GRADE:0)|(caption.isEmpty()?0:OriginalMarks.CAPTION)|
            (incomeValue==null?0:OriginalMarks.INCOME);
    }
    void forRecording(int mode){
        baked=0;incomeDay=null;incomeValue=null;incomeRight=false;
        int keep=OriginalMarks.select(mode,fields());
        clock=true;
        compass=(keep&OriginalMarks.COMPASS)!=0;
        speed=(keep&OriginalMarks.SPEED)!=0;
        mileage=(keep&OriginalMarks.DISTANCE)!=0;
        route=(keep&OriginalMarks.MAP)!=0;
        altitude=(keep&OriginalMarks.ALTITUDE)!=0;
        grade=(keep&OriginalMarks.GRADE)!=0;
        if((keep&OriginalMarks.CAPTION)==0)caption="";
    }
    int mapKind;
    int style,compassStyle,accent=AQUA,size=100,opacity=70;
    String caption="";
    private int plate;
    boolean compass=true,route=true,speed=true,mileage=true,clock,altitude,grade,raiseMap,raiseSpeed;
    String incomeDay,incomeValue;
    boolean incomeRight;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Typeface numbers=Typeface.create("sans-serif",Typeface.BOLD_ITALIC);
    DashHud copy(){
        DashHud out=new DashHud();
        out.baked=baked;out.mapKind=mapKind;out.combine=combine;
        out.style=style;out.compassStyle=compassStyle;out.accent=accent;out.size=size;out.opacity=opacity;out.caption=caption;
        out.compass=compass;out.speed=speed;out.route=route;out.mileage=mileage;out.clock=clock;out.altitude=altitude;out.grade=grade;
        out.raiseMap=raiseMap;out.raiseSpeed=raiseSpeed;
        out.incomeDay=incomeDay;out.incomeValue=incomeValue;out.incomeRight=incomeRight;
        return out;
    }
    private void fill(int color){paint.setStyle(Paint.Style.FILL);paint.setColor(color);}
    private void stroke(int color,float width){
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
    }
    private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        fill(color);paint.setTypeface(bold?numbers:Typeface.DEFAULT_BOLD);paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);c.drawText(s,x,y,paint);
    }
    private void dial(Canvas c,DashTrack.Point point,float cx,float cy,float r){
        boolean known=point!=null&&Double.isFinite(point.v)&&point.v>=0;
        long kph=known?Math.round(point.v*3.6):0;
        if(style!=0){
            float x=cx-16,top=cy-56;
            fill(plate);c.drawRoundRect(x-122,top,cx+r,cy+r,style==1?26:8,style==1?26:8,paint);
            if(style==1){
                text(c,known?Long.toString(kph):"—",x,cy+36,84,accent,true);
                text(c,known?"km/h":"车速缺测",x,cy+78,24,WHITE,false);
            }else{
                text(c,known?Long.toString(kph):"—",x-32,cy+23,66,WHITE,true);
                text(c,known?"km/h":"缺测",x+65,cy+20,23,accent,true);
                for(int bar=0;bar<18;bar++){
                    fill(known&&bar*9<kph?accent:0x6684a1a5);
                    float left=x-105+bar*12;
                    c.drawRect(left,cy+54-bar*1.45f,left+8,cy+79,paint);
                }
            }
            return;
        }
        fill(plate);c.drawCircle(cx,cy,r,paint);
        float a=r-10;
        stroke(0x77efffff,7);c.drawArc(cx-a,cy-a,cx+a,cy+a,135,270,false,paint);
        if(known){
            float sweep=270*Math.min(1,kph/160f);
            c.save();c.rotate(135,cx,cy);
            stroke(accent,10);
            paint.setShader(new android.graphics.SweepGradient(cx,cy,
                new int[]{accent,0xfff5ef73,0xffffaa43,0xffff544b,0xffff544b},
                new float[]{0,.27f,.51f,.75f,1}));
            c.drawArc(cx-a,cy-a,cx+a,cy+a,0,270,false,paint);
            paint.setShader(null);
            c.rotate(sweep,cx,cy);
            path.reset();
            path.moveTo(cx+a-23,cy);path.lineTo(cx+a+6,cy-9);path.lineTo(cx+a+6,cy+9);path.close();
            stroke(0xcc111c21,4);c.drawPath(path,paint);
            fill(WHITE);c.drawPath(path,paint);c.restore();
        }
        stroke(FAINT,2);
        for(int i=0;i<=16;i++){
            double theta=Math.toRadians(135+i*270.0/16);
            float x=(float)Math.cos(theta),y=(float)Math.sin(theta),b=a-(i%4==0?18:11);
            c.drawLine(cx+x*(a-6),cy+y*(a-6),cx+x*b,cy+y*b,paint);
        }
        text(c,known?Long.toString(kph):"—",cx-2,cy+16,kph>=100?62:76,WHITE,true);
        text(c,known?"km/h":"车速缺测",cx,cy+52,23,FAINT,false);
    }
    // Dial and direction label use the true course. Camera rotation never enters here.
    private static final String[] ROSE={"N","E","S","W"};
    int dialDesign(){return compassStyle==0?style+1:compassStyle;}
    private void compass(Canvas c,float cx,float cy,double course,boolean stopped,boolean missing){
        c.save();c.translate(cx,cy);
        boolean valid=Double.isFinite(course),simple=dialDesign()==2,racing=dialDesign()==3;
        fill(plate);
        if(racing)c.drawRoundRect(-65,-65,65,65,14,14,paint);
        else c.drawCircle(0,0,65,paint);
        if(racing){
            stroke(accent,2.5f);
            for(int i=0;i<4;i++){
                c.drawLine(-63,-44,-63,-56,paint);c.drawLine(-56,-63,-44,-63,paint);c.rotate(90);
            }
        }else{
            stroke(simple?FAINT:0x75ccf9ff,simple?1:1.7f);c.drawCircle(0,0,65,paint);
        }
        ticks(c,course,61,41);
        if(valid){
            if(!simple){
                path.reset();path.moveTo(0,27);path.lineTo(-8,1);path.lineTo(8,1);path.close();
                fill(0xff8098a5);c.drawPath(path,paint);
            }
            path.reset();path.moveTo(0,-28);path.lineTo(-13,9);path.lineTo(0,2);path.lineTo(13,9);path.close();
            stroke(WHITE,2.4f);c.drawPath(path,paint);fill(accent);c.drawPath(path,paint);
            if(racing){
                stroke(accent,3);c.drawLine(-12,17,0,10,paint);c.drawLine(0,10,12,17,paint);
            }
        }else text(c,"—",0,8,23,FAINT,false);
        float corner=racing?5:17;
        fill(plate);c.drawRoundRect(-64,61,64,95,corner,corner,paint);
        text(c,DashTrack.compassLabel(course,stopped,missing),0,85,20,racing?accent:WHITE,false);
        c.restore();
    }
    private void ticks(Canvas c,double course,float outer,float letters){
        boolean valid=Double.isFinite(course),simple=dialDesign()==2,racing=dialDesign()==3;
        int north=0xffff867e;
        int count=simple?8:racing?48:24;
        double turn=valid?Math.toRadians(course):0;
        for(int i=0;i<count;i++){
            boolean major=i%(count/8)==0;
            double a=2*Math.PI*i/count-turn;
            float x=(float)Math.sin(a),y=-(float)Math.cos(a),r=outer-(major?9:4);
            stroke(i==0&&valid?north:major?WHITE:0x8ad1e7eb,major?3:1.6f);
            c.drawLine(x*r,y*r,x*outer,y*outer,paint);
            if(valid&&i%(count/4)==0){
                text(c,ROSE[i*4/count],x*letters,y*letters+5,simple?17:15,i==0?north:WHITE,false);
            }
        }
    }
    private final OverviewTrace overview=new OverviewTrace();
    private void fullMap(Canvas c,DashTrack track,int index,long time,float cx,float cy,float r,
                         double course,boolean stopped,boolean live,boolean joined){
        c.save();c.translate(cx,cy);c.scale(r/106,r/106);
        fill(plate);
        if(mapKind==1)c.drawCircle(0,0,106,paint);
        else c.drawRoundRect(-106,-106,106,106,23,23,paint);
        boolean valid=Double.isFinite(course);
        if(joined){
            ticks(c,course,99,78);
            stroke(0x55c6dde0,1.3f);c.drawCircle(0,0,64,paint);
            if(valid){
                path.reset();path.moveTo(0,-109);path.lineTo(-10,-93);path.lineTo(10,-93);path.close();
                stroke(WHITE,2);c.drawPath(path,paint);fill(accent);c.drawPath(path,paint);
            }
        }
        if(index<0)text(c,"无定位",0,8,24,FAINT,false);
        else{
            c.save();
            if(joined&&valid)c.rotate((float)-course);
            overview.draw(c,paint,track,index,time,joined?54:80,accent);
            c.restore();
        }
        String value=joined?DashTrack.compassLabel(course,stopped,index<0):"";
        if(index>=0&&!live)value+=(joined?"  ":"里程 ")+track.progress(time)+"%";
        if(live&&!joined&&index>=0)value="已录路线";
        if(!value.isEmpty()&&index>=0){
            fill(plate);c.drawRoundRect(-94,90,94,119,14,14,paint);
            text(c,value,0,111,19,WHITE,false);
        }
        c.restore();
    }
    private void miniMap(Canvas c,DashTrack line,int index,double heading,float cx,float cy,float r){
        fill(plate);c.drawRoundRect(cx-r,cy-r,cx+r,cy+r,38,38,paint);
        if(index<0){text(c,"无定位",cx,cy+10,30,FAINT,false);return;}
        DashTrack.Point p=line.points.get(index);
        // Local north-up trace. A cut always starts a new path.
        double scale=(r-22)/0.000019;
        path.reset();
        int first=Math.max(0,index-800);
        for(int i=first;i<=index;i++){
            DashTrack.Point q=line.points.get(i);
            float x=cx+(float)((q.x-p.x)*scale),y=cy+(float)((q.y-p.y)*scale);
            if(i==first||q.cut||q.t-line.points.get(i-1).t>5000)path.moveTo(x,y);
            else path.lineTo(x,y);
        }
        c.save();c.clipRect(cx-r+12,cy-r+12,cx+r-12,cy+r-12);
        stroke(0xaa001c20,13);c.drawPath(path,paint);stroke(accent,7);c.drawPath(path,paint);
        c.restore();
        if(Double.isFinite(heading)){
            c.save();c.rotate((float)heading,cx,cy);
            path.reset();path.moveTo(cx,cy-21);path.lineTo(cx+14,cy+14);
            path.lineTo(cx,cy+8);path.lineTo(cx-14,cy+14);path.close();
            stroke(WHITE,6);c.drawPath(path,paint);fill(0xff068cf9);c.drawPath(path,paint);c.restore();
        }else{
            fill(WHITE);c.drawCircle(cx,cy,12,paint);fill(0xff007b68);c.drawCircle(cx,cy,7,paint);
        }
        text(c,"N",cx,cy-r+32,20,WHITE,false);
    }
    void draw(Canvas c,int width,int height,DashTrack line,long time){
        draw(c,width,height,line,time,time,720,route,false,null);
    }
    void live(Canvas c,int width,int height,DashTrack line,long now){
        draw(c,width,height,line,line.points.isEmpty()?now:line.end(),now,640,route,false,null);
    }
    void live(Canvas c,int width,int height,DashTrack line,long now,CourseMonitor.Reading direction){
        draw(c,width,height,line,line.points.isEmpty()?now:line.end(),now,640,route,true,direction);
    }
    void drawBeside(Canvas c,int width,int height,DashTrack line,long time){
        draw(c,width,height,line,time,time,720,route&&mapKind>0,false,null);
    }
    private void draw(Canvas c,int width,int height,DashTrack line,long time,long clockTime,float units,boolean mini,
                      boolean live,CourseMonitor.Reading reading){
        plate=(Math.round(opacity*2.55f)<<24)|(PLATE&0xffffff);
        float scale=Math.min(width,height)/units*size/100f;
        if(scale<=0)return;
        c.save();c.scale(scale,scale);
        float w=width/scale,h=height/scale,margin=36,r=106;
        String incomeValue=has(OriginalMarks.INCOME)?null:this.incomeValue;
        boolean stamped=has(OriginalMarks.COMPASS);
        boolean compass=this.compass&&!stamped;
        boolean clock=this.clock&&!has(OriginalMarks.TIME);
        boolean speed=this.speed&&!has(OriginalMarks.SPEED);
        boolean mileage=this.mileage&&!has(OriginalMarks.DISTANCE);
        boolean altitude=this.altitude&&!has(OriginalMarks.ALTITUDE);
        boolean grade=this.grade&&!has(OriginalMarks.GRADE);
        mini&=!has(OriginalMarks.MAP);
        float topWidth=stamped?Math.max(w*.4f,w-h*.27f):w;
        if(has(OriginalMarks.CAPTION)){c.translate(0,56);h-=56;}
        else if(!caption.isEmpty()){
            c.save();c.translate(topWidth/2,has(OriginalMarks.TIME)?92:0);
            float fit=Math.min(1,(topWidth-10)/432);c.scale(fit,fit);
            fill(plate);c.drawRoundRect(-216,12,216,64,15,15,paint);
            text(c,caption,0,48,26,accent,false);
            c.restore();c.translate(0,56);h-=56;
        }
        int index=line.index(time);
        DashTrack.Point p=index<0?null:line.points.get(index);
        float bottom=h-margin-r;
        float lift=Math.max(0,Math.min(h*.16f,bottom-r-98-236));
        // Never fall back to the last saved bearing after a live fix expires.
        double course=live?(reading==null?Double.NaN:reading.degrees):line.courseAt(index,time);
        boolean stopped=live?reading!=null&&reading.stopped:p!=null&&p.v<1.5;
        boolean joined=mini&&mapKind>0&&combine&&compass&&!stamped;
        if(mini&&mapKind>0)fullMap(c,line,index,time,margin+r,bottom-(raiseMap?lift:0),r,course,stopped,live,joined);
        else if(mini)miniMap(c,line,index,course,margin+r,bottom-(raiseMap?lift:0),r);
        if(speed)dial(c,p,w-margin-r,bottom-(raiseSpeed?h*.16f:0),r);
        if(mileage){
            float y=bottom-(raiseMap?lift:0)+(mini||has(OriginalMarks.MAP)?-r-98:r-88);
            fill(plate);c.drawRoundRect(margin,y,margin+2*r,y+88,20,20,paint);
            text(c,"累计里程 · km",margin+r,y+28,21,FAINT,false);
            text(c,p==null?"—":String.format(Locale.ROOT,"%.2f",p.meters/1000),margin+r,y+70,37,WHITE,true);
        }
        // Reserve a separate column for the compass. Fit the entire top group above
        // raised bottom instruments, including in narrow side-by-side fusion layouts.
        boolean left=!has(OriginalMarks.TIME)&&w>=h&&(incomeValue==null||incomeRight)&&bottom-r-98>=235;
        float right=w-margin;
        if(compass||stamped||incomeValue!=null){
            boolean rightIncome=incomeValue!=null&&incomeRight;
            left=rightIncome;
            float leftWidth=Math.max(clock||has(OriginalMarks.TIME)?333:0,incomeValue!=null&&!rightIncome?270:left?245:0);
            float second=rightIncome?270:altitude||grade?245:0;
            float required=margin*2+leftWidth+(second>0?second+15:0)+(compass&&!joined?156:0);
            float ceiling=mini?bottom-(raiseMap?lift:0)-r-(mileage?98:0):h;
            if(speed)ceiling=Math.min(ceiling,bottom-(raiseSpeed?h*.16f:0)-r);
            float topScale=Math.min(1,Math.min(topWidth/required,(ceiling-10)/(left&&grade?227:196)));
            c.scale(topScale,topScale);
            right=topWidth/topScale-margin;
            if(compass&&!joined){
                compass(c,right-65,margin+65,course,stopped,live?reading==null:p==null);
                right-=156;
            }
        }
        if(clock){
            fill(plate);c.drawRoundRect(margin,margin,margin+333,margin+52,16,16,paint);
            paint.setShadowLayer(2.5f,0,1,0xee000000);
            text(c,DashTrack.local(clockTime).substring(0,19),margin+166,margin+35,27,WHITE,false);
            paint.clearShadowLayer();
        }
        if(incomeValue!=null){
            float x=incomeRight?right-270:margin,y=margin+65;
            fill(plate);c.drawRoundRect(x,y,x+270,y+91,18,18,paint);
            text(c,incomeDay+" 已记录",x+135,y+30,23,FAINT,false);
            text(c,incomeValue,x+135,y+72,incomeValue.length()>11?26:36,WHITE,true);
        }
        if(grade&&p!=null){
            double value=line.grade(index);
            if(Double.isFinite(value)){
                float y=left?margin+139:margin+(incomeValue!=null&&incomeRight?(altitude?236:171):altitude?65:0);
                float x=left?margin:right-245;
                fill(plate);c.drawRoundRect(x,y,x+245,y+52,16,16,paint);
                text(c,String.format(Locale.ROOT,"估算坡度 %.1f%%",value),x+122,y+35,24,WHITE,false);
            }
        }
        if(altitude&&p!=null&&Double.isFinite(p.h)){
            float x=left?margin:right-200,y=left?margin+72:incomeValue!=null&&incomeRight?margin+171:margin;
            fill(plate);c.drawRoundRect(x,y,x+200,y+52,16,16,paint);
            text(c,"海拔 "+Math.round(p.h)+" m",x+100,y+35,24,WHITE,false);
        }
        c.restore();
    }
}
