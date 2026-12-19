package cn.roadlog;

import android.content.Context;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The only accepted details are module, event, short diagnostic ID and count. */
final class Events {
    private final ExecutorService queue = Executors.newSingleThreadExecutor();
    private final File file;
    Events(Context context) { this(new File(context.getFilesDir(),"events.json")); }
    Events(File file) { this.file = file; }

    private JSONArray read() {
        try {
            if (file.length() > 196608) return new JSONArray();
            JSONArray saved=new JSONArray(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            long since=System.currentTimeMillis()-14L*86400000;
            JSONArray kept=new JSONArray();
            for(int i=Math.max(0,saved.length()-500);i<saved.length();i++){
                JSONObject event=saved.getJSONObject(i);
                if(event.optLong("time")>=since)kept.put(event);
            }
            if(kept.length()!=saved.length())try{
                Files.write(file.toPath(),kept.toString().getBytes(StandardCharsets.UTF_8));
            }catch(Exception ignored){}
            return kept;
        } catch (Exception ignored) { return new JSONArray(); }
    }

    void add(String group,String code,String ref,long count) {
        if (!group.matches("gps|map|export|system") || !code.matches("[A-Z_]{2,32}")) return;
        long time = System.currentTimeMillis();
        String id = ref != null && ref.matches("[a-f0-9-]{36}") ? ref.substring(0,8) : "";
        queue.execute(() -> {
            try {
                JSONArray records = read();
                records.put(new JSONObject().put("time",time).put("group",group).put("code",code)
                    .put("ref",id).put("count",count).put("version",BuildConfig.VERSION_NAME)
                    .put("api", Build.VERSION.SDK_INT).put("brand",Build.MANUFACTURER)
                    .put("result",code.matches(".*(EXIT_|FAIL|ERROR|LOST|DENIED|INTERRUPTED|SPACE|NETWORK_OFF|GPS_OFF|CANCEL|TIMEOUT|LOAD|STOPPED|NO_FIX|TAIL_GAP|FIRST_WAIT|GPX_NAME_CHECK).*") ? "注意":"事件"));
                while (records.length()>500 || (records.length()>0 && records.getJSONObject(0).getLong("time") < time-14L*86400000))
                    records.remove(0);
                Files.write(file.toPath(),records.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) { /* storage errors never feed back into the GPS writer */ }
        });
    }
    JSONArray list() throws Exception { return queue.submit(this::read).get(); }
    void clear() throws Exception { queue.submit(() -> { Files.deleteIfExists(file.toPath());return true; }).get(); }
}
