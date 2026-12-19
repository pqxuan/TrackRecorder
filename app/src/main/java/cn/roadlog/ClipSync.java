package cn.roadlog;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;

/** Local recordings cover [start, end). A point in a GPS gap is never a synchronization anchor. */
final class ClipSync {
    static long start(long segmentElapsed,long wallStart,long fixElapsed,long fixUtc){
        return fixUtc>0&&fixElapsed>0&&segmentElapsed>0?fixUtc+(segmentElapsed-fixElapsed):wallStart;
    }
    static long next(long elapsed,long duration,long callback){
        long byMedia=elapsed+duration;
        return duration>0&&Math.abs(byMedia-callback)<2000?byMedia:callback;
    }
    static final class Match {
        final File file;
        final long start,at;
        final boolean linked,gps;
        Match(File file,long start,long at,boolean linked,boolean gps){
            this.file=file;this.start=start;this.at=at;this.linked=linked;this.gps=gps;
        }
    }
    final ArrayList<Match> clips=new ArrayList<>();
    final DashTrack track;
    final long target;
    ClipSync(DashTrack track,long target){
        this.track=track;this.target=Math.max(track.start(),Math.min(target,track.end()));
    }
    void add(File file,String owner,String trip,long start,long duration,boolean gps){
        if(owner!=null&&!owner.equals(trip))return;
        if(duration<=0||duration>Integer.MAX_VALUE||start>track.end()||start+duration<=track.start())return;
        long end=start+duration;
        long at=Math.max(start,Math.min(target,end-1));
        if(track.index(at)<0){
            int low=0,high=track.points.size();
            while(low<high){
                int mid=(low+high)>>>1;
                if(track.points.get(mid).t<at)low=mid+1;else high=mid;
            }
            long before=low>0?track.points.get(low-1).t:Long.MIN_VALUE;
            long after=low<track.points.size()?track.points.get(low).t:Long.MAX_VALUE;
            if(before<start&&after>=end)return;
            at=before>=start&&(after>=end||at-before<=after-at)?before:after;
        }
        clips.add(new Match(file,start,at,owner!=null,gps));
    }
    int best(){
        clips.sort(Comparator.comparingLong(m->m.start));
        int best=-1;
        boolean ambiguous=false;
        for(int i=0;i<clips.size();i++){
            Match m=clips.get(i);
            if(best<0){best=i;continue;}
            Match prev=clips.get(best);
            long distance=Math.abs(m.at-target),prior=Math.abs(prev.at-target);
            if(distance<prior||distance==prior&&m.linked&&!prev.linked){
                best=i;ambiguous=false;
            }else if(distance==prior&&m.linked==prev.linked&&m.at==prev.at){
                ambiguous=true;
            }
        }
        return ambiguous?-1:best;
    }
}
