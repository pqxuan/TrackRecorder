package cn.roadlog;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Read labelled amounts only. Do not retain the OCR transcript. */
final class FareText {
    static final class Line {
        final String s;
        final int x,y,r,b;
        Line(String text,int l,int t,int right,int bottom){
            s=Normalizer.normalize(text,Normalizer.Form.NFKC).replaceAll("[\\s\\u3000]","")
                .replace("。",".").replaceAll("[·…⋯]{2,}",":").replaceAll("\\.{3,}",":");
            x=l;y=t;r=right;b=bottom;
        }
        int h(){return Math.max(1,b-y);}
        boolean beside(Line other){
            return other.x>=r-h()/4&&Math.min(b,other.b)-Math.max(y,other.y)>Math.min(h(),other.h())*.4;
        }
    }
    private static final Pattern AMOUNT=Pattern.compile("^[:：]?(?:[¥￥])?([0-9]{1,6}\\.[0-9]{2})元$");
    private static final Pattern DISTANCE=Pattern.compile("^[:：]?([0-9]{1,5}\\.[0-9]{1,3})(?:公里|千米|km)$",Pattern.CASE_INSENSITIVE);
    private final Map<String,FareReader.Hit> fields=new LinkedHashMap<>();
    private final Set<String> ambiguous=new HashSet<>();
    private void accept(int index,String text){
        boolean km=index==1||index==2;
        if(km)text=text.replaceFirst("(?<=公里)(?:[0-9]+小时)?[0-9]+分钟$","");
        Matcher m=(km?DISTANCE:AMOUNT).matcher(text);
        if(!m.matches())return;
        int n=new BigDecimal(m.group(1)).movePointRight(km?3:2).intValueExact();
        FareReader.Hit hit=new FareReader.Hit(index,n);
        FareReader.Hit old=fields.putIfAbsent(hit.key,hit);
        if(old!=null&&old.units!=n)ambiguous.add(hit.key);
    }
    private void value(int index,String s,Line box,List<Line> rows){
        accept(index,s);
        if(!s.matches("[:：]?[¥￥]?[0-9]+\\.[0-9]+"))return;
        for(Line unit:rows)if(box.beside(unit)&&unit.x-box.r<=box.h()*.8)accept(index,s+unit.s);
    }
    List<FareReader.Hit> parse(List<Line> rows){
        fields.clear();ambiguous.clear();
        for(Line a:rows)for(int i=0;i<FareReader.LABELS.length;i++){
            String label=FareReader.LABELS[i];
            if(!a.s.startsWith(label))continue;
            String tail=a.s.substring(label.length()).replaceFirst("^[:：]+","");
            if(!tail.isEmpty()){value(i,tail,a,rows);continue;}
            boolean prefix=false;
            for(Line left:rows)if(left.beside(a)&&a.x-left.r<a.h()*.4&&left.s.matches(".*[\\p{IsHan}]$"))prefix=true;
            if(prefix)continue;
            for(Line cand:rows){
                if(cand==a)continue;
                boolean same=a.beside(cand);
                boolean below=cand.y>=a.b-a.h()/6&&cand.y-a.b<2.4*a.h()&&
                    (Math.abs(cand.x-a.x)<a.h()||Math.abs(cand.x+cand.r-a.x-a.r)<a.h()*2);
                if(!same&&!below)continue;
                boolean blocked=false;
                for(Line mid:rows){
                    if(mid==a||mid==cand||mid.s.matches("[.:·⋯…]+"))continue;
                    if(same&&a.beside(mid)&&mid.x<cand.x)blocked=true;
                    if(!same&&mid.y>=a.b&&mid.b<=cand.y&&mid.x<a.r&&mid.r>a.x)blocked=true;
                }
                if(!blocked)value(i,cand.s,cand,rows);
            }
        }
        fields.keySet().removeAll(ambiguous);
        return new ArrayList<>(fields.values());
    }
    boolean conflict(){return !ambiguous.isEmpty();}
}
