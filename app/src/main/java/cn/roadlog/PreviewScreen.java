package cn.roadlog;

/** Only wide windows enter immersive mode. A tap in portrait temporarily requests landscape. */
final class PreviewScreen {
    private boolean horizontal,full,temporary;

    boolean update(boolean nowHorizontal){
        if(horizontal!=nowHorizontal){
            horizontal=nowHorizontal;
            full=horizontal;
            if(!horizontal)temporary=false;
        }
        return full;
    }
    void expand(){
        if(horizontal)full=true;
        else temporary=true;
    }
    boolean temporary(){return temporary;}
    boolean waiting(){return temporary&&!horizontal;}
    void exit(){full=temporary=false;}
    void reset(){horizontal=false;exit();}
}
