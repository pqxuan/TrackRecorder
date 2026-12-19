package cn.roadlog;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.util.*;

final class OrderScan {
    static List<FareReader.Hit> read(Context context,Bitmap image)throws Exception{
        FareText parser=new FareText();
        List<FareReader.Hit> hits=new ArrayList<>();
        try(TextRecognizer recognizer=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build())){
            Text text=Tasks.await(recognizer.process(InputImage.fromBitmap(image,0)));
            List<FareText.Line> rows=new ArrayList<>();
            for(Text.TextBlock block:text.getTextBlocks())for(Text.Line line:block.getLines()){
                Rect r=line.getBoundingBox();
                if(r!=null)rows.add(new FareText.Line(line.getText(),r.left,r.top,r.right,r.bottom));
            }
            hits=parser.parse(rows);
        }catch(Exception|LinkageError failure){
            ((RoadApp)context.getApplicationContext()).events.add("system","OCR_MODEL_FAIL",null,0);
        }
        if(parser.conflict()||hits.size()>=2)return hits;
        int w=image.getWidth(),h=image.getHeight();
        int[] pixels=new int[w*h];
        try{
            image.getPixels(pixels,0,w,0,0,w,h);
            List<FareReader.Hit> fallback=new FareReader(context.getAssets().open("fare.dat")).read(pixels,w,h);
            for(FareReader.Hit extra:fallback){
                boolean seen=false;
                for(FareReader.Hit hit:hits)if(hit.key.equals(extra.key)){seen=true;break;}
                if(!seen)hits.add(extra);
            }
            return hits;
        }finally{Arrays.fill(pixels,0);}
    }
}
