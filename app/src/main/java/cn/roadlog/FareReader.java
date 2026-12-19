package cn.roadlog;

import java.io.*;
import java.util.*;

/** Small offline reader. Only emits allowlisted labels and integer units. */
final class FareReader {
    private static final String[] PAGES={"价格详情","更多操作","收费明细"};
    static String page(String label){
        return PAGES[Arrays.asList(LABELS).indexOf(label)/2];
    }
    static final String[] LABELS={"本单收入","行驶里程","全程预估","预估金额","司机总收入","司机劳动报酬"};
    static final String[] KEYS={"cents","meters","estimateMeters","estimateCents","cents","cents"};
    static final class Hit {
        final String key,label;
        final int units;
        Hit(int i,int n){key=KEYS[i];label=LABELS[i];units=n;}
    }
    private final Map<Character,List<byte[]>> fonts=new HashMap<>();
    FareReader(InputStream stream)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(stream))){
            for(int hi;(hi=in.read())!=-1;){
                char c=(char)(hi*256+in.readUnsignedByte());
                byte[] glyph=new byte[256];in.readFully(glyph);
                fonts.computeIfAbsent(c,k->new ArrayList<>()).add(glyph);
            }
        }
    }
    private int width;
    private boolean[] ink;
    private final class Box {
        int l,r,t,b;
        int[] vector;
        Box(int x,int end,int top,int bottom){
            l=x;r=end;t=bottom;b=top;
            for(int y=top;y<bottom;y++)for(int i=x;i<end;i++)if(ink[y*width+i]){
                t=Math.min(t,y);b=Math.max(b,y+1);break;
            }
        }
        int w(){return r-l;}
        int h(){return b-t;}
        int score(char c){
            if(vector==null){
                vector=new int[256];
                for(int y=0;y<48;y++){
                    int base=(t+(2*y+1)*h()/96)*width+l;
                    for(int x=0;x<48;x++)if(ink[base+(2*x+1)*w()/96])vector[y/3*16+x/3]+=28;
                }
            }
            int best=Integer.MAX_VALUE;
            for(byte[] glyph:fonts.get(c)){
                int diff=0;
                for(int i=0;i<256;i++)diff+=Math.abs(vector[i]-(glyph[i]&255));
                best=Math.min(best,diff/256);
            }
            return best;
        }
        char digit(){
            if(w()*4<h()||w()>h())return '?';
            int best=68;char result='?';
            for(char c='0';c<='9';c++){
                if((c=='1')!=(w()*100<52*h()))continue;
                int s=score(c);
                if(s<best){result=c;best=s;}
            }
            if(result=='6'&&Math.abs(score('5')-best)<4)return '?';
            if(result=='5'){
                int dark=0;
                for(int row=4;row<7;row++)for(int x=0;x<4;x++)dark+=vector[row*16+x];
                if(dark<300&&score('3')<80)return '3';
            }
            return result;
        }
    }
    private final class Line {
        final int y,end,h;
        final ArrayList<Box> boxes=new ArrayList<>();
        Line(int top,int bottom){
            y=top;end=bottom;h=end-y;
            int left=-1;
            for(int x=0;x<=width;x++){
                int n=0;
                if(x<width)for(int row=y;row<end;row++)if(ink[row*width+x])n++;
                if(n>=2){if(left<0)left=x;}
                else if(left>=0){
                    Box g=new Box(left,x,y,end);
                    if(g.h()*2>=h&&g.w()>h*.78&&g.w()<h*1.25){
                        // A decimal can sit directly underneath the preceding 7.
                        int base=y+h*2/3,k=x-1;
                        while(k>left){
                            boolean blank=true;
                            for(int j=base;j<end;j++)if(ink[j*width+k]){blank=false;break;}
                            if(blank)break;
                            k--;
                        }
                        if(k>left+h*.5&&x-k>h*.12&&x-k<h*.37){
                            Box dot=new Box(k+1,x,base,end);
                            Box before=new Box(left,k,y,end);
                            if(dot.t>base&&dot.h()>h*.1&&before.digit()=='7'){
                                boxes.add(before);g=dot;
                            }
                        }
                    }
                    boxes.add(g);left=-1;
                }
            }
        }
        int match(int index,String word){
            int cost=0,last=-1;
            for(char c:word.toCharArray()){
                if(index>=boxes.size())return -1;
                Box a=boxes.get(index++);
                if(last>=0&&(a.l-last<h*.69||a.l-last>h*1.38))return -1;
                last=a.l;
                while(a.w()<h*.64&&index<boxes.size()&&boxes.get(index).r-a.l<=h*1.14)
                    a=new Box(a.l,boxes.get(index++).r,y,end);
                if(a.h()<h*.67||a.w()<h*.62||a.w()>h*1.22)return -1;
                int n=a.score(c);
                if(n>86)return -1;
                cost+=n;
            }
            return cost<=word.length()*64?index:-1;
        }
        int number(int i,boolean km){
            StringBuilder s=new StringBuilder();
            int start=i,last=boxes.get(i).l;
            for(;i<boxes.size()&&i-start<=9;i++){
                Box g=boxes.get(i);
                if(g.l-last>h*.55)return -1;
                last=g.r;
                if(g.h()<h*.37&&g.h()>h*.10&&g.w()<h*.37&&g.b>end-h*.22){
                    s.append('.');continue;
                }
                if(g.h()<h*.64||g.w()>h*.87)break;
                char c=g.digit();
                if(c=='?')break;
                s.append(c);
            }
            String num=s.toString();
            if(!num.matches(km?"[0-9]{1,5}\\.[0-9]{1,3}":"[0-9]{1,6}\\.[0-9]{2}"))return -1;
            for(char c:(km?"公里":"元").toCharArray()){
                if(i>=boxes.size())return -1;
                Box g=boxes.get(i++);
                if(g.l-boxes.get(i-2).r>h*.55||g.h()<h*.34||g.w()<g.h()*.65||g.score(c)>74)return -1;
            }
            return new java.math.BigDecimal(num).movePointRight(km?3:2).intValueExact();
        }
    }
    List<Hit> read(int[] pixels,int w,int height){
        width=w;ink=new boolean[pixels.length];
        Set<String> pages=new HashSet<>();
        Map<String,Hit> found=new LinkedHashMap<>();
        Set<String> conflicts=new HashSet<>();
        for(int threshold:new int[]{175,125,-135,-80}){
            List<Line> lines=new ArrayList<>();
            int start=-1;
            for(int y=0;y<height;y++){
                int count=0;
                for(int x=0;x<w;x++){
                    int pos=y*w+x,p=pixels[pos],value=((p>>16&255)*3+(p>>8&255)*6+(p&255))/10;
                    ink[pos]=threshold>0?value<threshold:value>-threshold;
                    if(ink[pos]&&x>w*.07&&x<w*.93)count++;
                }
                if(count>=Math.max(2,w/240)&&count<w*.55){if(start<0)start=y;}
                else if(start>=0){
                    if(y-start>=14&&y-start<=w/7)lines.add(new Line(start,y));
                    start=-1;
                }
            }
            for(Line line:lines)for(int i=0;i<line.boxes.size();i++)
                for(String page:PAGES)if(line.match(i,page)>=0)pages.add(page);
            for(Line line:lines)for(int i=0;i<line.boxes.size();i++)for(int n=0;n<LABELS.length;n++){
                int after=line.match(i,LABELS[n]);if(after<0)continue;
                Box a=line.boxes.get(i),b=line.boxes.get(after-1);
                if(i>0&&a.l-line.boxes.get(i-1).r<line.h*.32&&line.boxes.get(i-1).h()>line.h*.65)continue;
                for(Line row:lines){
                    if(row!=line&&(row.y<line.end||row.y-line.end>line.h*1.9||n==1||n>=4))continue;
                    for(int k=row==line?after:0;k<row.boxes.size();k++){
                        Box first=row.boxes.get(k);
                        if(first.h()<row.h*.64)continue;
                        if(n==5&&k==after&&first.l-b.r<line.h*.4&&first.w()>line.h*.7)continue;
                        if(row!=line&&(first.l<a.l-line.h*1.8||first.l>a.l+line.h*.75))continue;
                        int units=row.number(k,n==1||n==2);
                        if(units>=0){
                            Hit hit=new Hit(n,units),old=found.get(hit.key);
                            if(old!=null&&old.units!=units)conflicts.add(hit.key);
                            else if(old==null)found.put(hit.key,hit);
                        }
                        break;
                    }
                }
            }
        }
        ink=null;
        found.values().removeIf(hit->pages.size()!=1||!pages.contains(page(hit.label)));
        found.keySet().removeAll(conflicts);
        return new ArrayList<>(found.values());
    }
}
