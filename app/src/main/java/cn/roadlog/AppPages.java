package cn.roadlog;

import android.content.res.AssetManager;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Serve the packaged UI on one HTTPS origin. The JS bridge must never navigate off it. */
final class AppPages extends WebViewClient {
    private static final String HOST="appassets.androidplatform.net";
    static final String HOME="https://"+HOST+"/assets/index.html";
    private final AssetManager assets;

    AppPages(AssetManager assets){this.assets=assets;}

    @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
        return true;
    }
    @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
        return intercept(request.getUrl(),request.getMethod(),request.isForMainFrame());
    }

    WebResourceResponse intercept(Uri uri,String method,boolean mainFrame){
        String path=uri.getEncodedPath();
        if("https".equals(uri.getScheme()) && "GET".equals(method) && path!=null){
            if(!mainFrame && "tiles.openfreemap.org".equals(uri.getEncodedAuthority())
                && (path.equals("/planet") || path.startsWith("/planet/")))return null;
            if(!mainFrame && "s3.amazonaws.com".equals(uri.getEncodedAuthority()) && uri.getEncodedQuery()==null
                && path.matches("/elevation-tiles-prod/terrarium/([0-9]|1[0-4])/[0-9]{1,5}/[0-9]{1,5}\\.png"))return null;
            if(HOST.equals(uri.getEncodedAuthority()) && (!mainFrame || HOME.equals(uri.toString()))
                && path.matches("/assets/[A-Za-z0-9_-]+\\.(html|js|css)")){
                String mime=path.endsWith(".js")?"text/javascript":path.endsWith(".css")?"text/css":"text/html";
                try{return new WebResourceResponse(mime,"UTF-8",assets.open(path.substring(8)));}
                catch(IOException ignored){}
            }
        }
        return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",null,new ByteArrayInputStream(new byte[0]));
    }
}
