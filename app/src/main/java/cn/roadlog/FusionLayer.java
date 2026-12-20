package cn.roadlog;

import android.graphics.*;

/** Shared picture-in-picture layout for the editor and the MP4 encoder. Coordinates are local to this clip. */
final class FusionLayer {
    boolean enabled,left,large;
    int color=0xff26e0b5;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path route=new Path(),past=new Path();
    private DashTrack cached;
    private int last=-1;
    private double cx,cy,zoom;
    FusionLayer copy(){
        FusionLayer out=new FusionLayer();
        out.enabled=enabled;out.left=left;out.large=large;out.color=color;return out;
    }
    private float x(DashTrack.Point p){return 180+(float)((p.x-cx)*zoom);}
    private float y(DashTrack.Point p){return 195+(float)((p.y-cy)*zoom);}
    private void append(Path path,DashTrack line,int i){
        DashTrack.Point p=line.points.get(i);
        if(i==0||p.cut||p.t-line.points.get(i-1).t>5000)path.moveTo(x(p),y(p));
        else path.lineTo(x(p),y(p));
    }
    private void fit(DashTrack line){
        cached=line;route.reset();past.reset();last=-1;
        double west=Double.POSITIVE_INFINITY,east=Double.NEGATIVE_INFINITY,north=west,south=east;
        for(DashTrack.Point p:line.points){
            west=Math.min(west,p.x);east=Math.max(east,p.x);
            north=Math.min(north,p.y);south=Math.max(south,p.y);
        }
        cx=(west+east)/2;cy=(north+south)/2;
        zoom=250/Math.max(0.000001,Math.max(east-west,south-north));
        for(int i=0;i<line.points.size();i++)append(route,line,i);
    }
    private void caption(Canvas c,String value,float y){
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(25);paint.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(value,180,y,paint);
    }
    private void animate(Canvas c,DashTrack line,int i,long utc){
        if(cached!=line)fit(line);
        paint.setColor(0x1937b6a0);paint.setStrokeWidth(1);
        for(int n=30;n<360;n+=30){c.drawLine(n,0,n,360,paint);c.drawLine(0,n,360,n,paint);}
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(7);paint.setColor(0x88849cb1);c.drawPath(route,paint);
        if(i<last){past.reset();last=-1;}
        while(last<i)append(past,line,++last);
        paint.setColor(color);paint.setStrokeWidth(9);c.drawPath(past,paint);
        DashTrack.Point p=line.points.get(i);
        float x=x(p),y=y(p),progress=(float)FusionClock.fraction(line,i,utc);
        if(progress>0){
            DashTrack.Point next=line.points.get(i+1);
            float nx=x+(x(next)-x)*progress,ny=y+(y(next)-y)*progress;
            c.drawLine(x,y,nx,ny,paint);x=nx;y=ny;
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);c.drawCircle(x,y,14,paint);
        paint.setColor(color);c.drawCircle(x,y,10,paint);
        caption(c,"行程轨迹",40);
    }
    void draw(Canvas c,int w,int h,DashHud hud,DashTrack line,long time,boolean movie,Bitmap frame){
        if(!enabled){hud.draw(c,w,h,line,time);return;}
        float ratio=movie?9f/16:1f;
        float panel=Math.min(w*(large?.42f:.32f),h*ratio*(large?.90f:.66f));
        boolean belowDial=(hud.has(OriginalMarks.COMPASS)&&!left||hud.has(OriginalMarks.TIME)&&left);
        if(belowDial)panel=Math.min(panel,h*ratio*.64f);
        float inset=Math.min(w,h)*.028f;
        int room=Math.max(1,(int)(w-panel-inset));
        c.save();
        if(left)c.translate(w-room,0);
        c.clipRect(0,0,room,h);
        hud.drawBeside(c,room,h,line,time);
        c.restore();
        c.save();
        c.translate(left?inset:w-inset-panel,belowDial?h-panel/ratio-inset:(h-panel/ratio)/2);
        c.scale(panel/360,panel/360);
        float height=360/ratio;
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xf00b202b);
        c.drawRoundRect(-3,-3,363,height+3,16,16,paint);
        int index=line.index(time);
        if(index<0)caption(c,"无定位数据",height/2+10);
        else if(!movie)animate(c,line,index,time);
        else if(frame!=null)c.drawBitmap(frame,null,new RectF(0,0,360,height),paint);
        else caption(c,"正在读取地图",height/2+10);
        c.restore();
    }
}
