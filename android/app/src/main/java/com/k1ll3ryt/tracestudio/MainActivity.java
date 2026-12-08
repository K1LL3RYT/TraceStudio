package com.k1ll3ryt.tracestudio;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends Activity {
    private static final int FILE_PICKER=42, CAMERA_PERMISSION=43;
    private static final String APP_URL="https://k1ll3ryt.github.io/TraceStudio/";
    private WebView web; private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingWebPermission; private boolean immersive=false;
    private CameraManager cameraManager; private String torchCameraId=null; private boolean torchOn=false;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cameraManager=(CameraManager)getSystemService(CAMERA_SERVICE);
        web=new WebView(this); web.setLayerType(View.LAYER_TYPE_HARDWARE,null); web.setBackgroundColor(0xff11131a);
        WebSettings settings=web.getSettings(); settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false); settings.setAllowFileAccess(true);
        settings.setLoadWithOverviewMode(true); settings.setUseWideViewPort(true);
        web.addJavascriptInterface(new AndroidBridge(),"AndroidBridge");
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){runOnUiThread(()->handleWebPermission(request));}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null); fileCallback=callback;
                try{startActivityForResult(params.createIntent(),FILE_PICKER);return true;}
                catch(Exception e){fileCallback=null;Toast.makeText(MainActivity.this,"Nie można otworzyć galerii",Toast.LENGTH_LONG).show();return false;}
            }
        });
        web.setWebViewClient(new WebViewClient()); setContentView(web); web.loadUrl(APP_URL);
    }
    private void handleWebPermission(PermissionRequest request){
        boolean camera=false; for(String r:request.getResources()) if(PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) camera=true;
        if(!camera){request.deny();return;}
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        else{if(pendingWebPermission!=null)pendingWebPermission.deny();pendingWebPermission=request;ActivityCompat.requestPermissions(this,new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results); if(code==CAMERA_PERMISSION){PermissionRequest r=pendingWebPermission;pendingWebPermission=null;if(r==null)return;
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)r.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});else r.deny();}
    }
    private class AndroidBridge {
        @JavascriptInterface public boolean setTorch(boolean enabled){
            if(ContextCompat.checkSelfPermission(MainActivity.this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return false;
            try{if(torchCameraId==null){for(String id:cameraManager.getCameraIdList()){CameraCharacteristics c=cameraManager.getCameraCharacteristics(id);Boolean flash=c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);Integer facing=c.get(CameraCharacteristics.LENS_FACING);if(Boolean.TRUE.equals(flash)&&facing!=null&&facing==CameraCharacteristics.LENS_FACING_BACK){torchCameraId=id;break;}}}
                if(torchCameraId==null)return false;cameraManager.setTorchMode(torchCameraId,enabled);torchOn=enabled;return true;
            }catch(CameraAccessException|SecurityException e){return false;}
        }
        @JavascriptInterface public void setFullscreen(boolean enabled){runOnUiThread(()->applyImmersiveMode(enabled));}
        @JavascriptInterface public boolean isFullscreen(){return immersive;}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);if(code==FILE_PICKER&&fileCallback!=null){Uri[] uris=WebChromeClient.FileChooserParams.parseResult(result,data);fileCallback.onReceiveValue(uris);fileCallback=null;}}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus&&immersive)applyImmersiveMode(true);}
    private void applyImmersiveMode(boolean enabled){immersive=enabled;int flags=View.SYSTEM_UI_FLAG_LAYOUT_STABLE;if(enabled)flags|=View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;getWindow().getDecorView().setSystemUiVisibility(flags);}
    @Override public void onBackPressed(){if(immersive){applyImmersiveMode(false);if(web!=null)web.evaluateJavascript("window.setFullscreenMode&&window.setFullscreenMode(false)",null);return;}if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){if(pendingWebPermission!=null)pendingWebPermission.deny();if(fileCallback!=null)fileCallback.onReceiveValue(null);try{if(torchOn&&torchCameraId!=null)cameraManager.setTorchMode(torchCameraId,false);}catch(Exception ignored){}if(web!=null)web.destroy();super.onDestroy();}
}
