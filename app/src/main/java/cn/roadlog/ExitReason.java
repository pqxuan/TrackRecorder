package cn.roadlog;

import static android.app.ApplicationExitInfo.*;

/** Only emit fixed codes. Never read a process description, trace or crash payload. */
final class ExitReason {
    static String classify(long lastWrite,long now,long exit,String expected,String process,int reason){
        if(lastWrite<=0||exit<lastWrite||exit>now||!expected.equals(process))return "INTERRUPTED";
        switch(reason){
            case REASON_ANR:return "EXIT_ANR";
            case REASON_CRASH:
            case REASON_CRASH_NATIVE:return "EXIT_CRASH";
            case REASON_LOW_MEMORY:return "EXIT_MEMORY";
            case REASON_PERMISSION_CHANGE:return "EXIT_PERMISSION";
            case REASON_USER_REQUESTED:return "EXIT_REQUESTED";
            default:return "INTERRUPTED";
        }
    }
}
