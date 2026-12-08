package com.k1ll3ryt.tracestudio;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.camera.camera2.interop.Camera2Interop;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.hardware.camera2.CaptureRequest;
import android.util.Size;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.concurrent.TimeUnit;

public class MainActivity extends ComponentActivity {
    private static final int FILE_PICKER=42, CAMERA_PERMISSION=43;
    private static final String APP_URL="https://k1ll3ryt.github.io/TraceStudio/";
    private FrameLayout root;
    private PreviewView previewView;
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private ProcessCameraProvider cameraProvider;
    private Camera camera;
    private boolean frontCamera=false, immersive=false, torchOn=false, cameraPermissionPending=false;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root=new FrameLayout(this);
        previewView=new PreviewView(this);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        previewView.setVisibility(View.GONE);
        root.addView(previewView,new FrameLayout.LayoutParams(1,1));
        web=new WebView(this);
        web.setLayerType(View.LAYER_TYPE_HARDWARE,null);
        web.setBackgroundColor(Color.TRANSPARENT);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true); settings.setLoadWithOverviewMode(true); settings.setUseWideViewPort(true);
        web.addJavascriptInterface(new AndroidBridge(),"AndroidBridge");
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null); fileCallback=callback;
                try{startActivityForResult(params.createIntent(),FILE_PICKER);return true;}
                catch(Exception e){fileCallback=null;Toast.makeText(MainActivity.this,"Nie można otworzyć galerii",Toast.LENGTH_LONG).show();return false;}
            }
        });
        web.setWebViewClient(new WebViewClient());
        root.addView(web,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        web.loadUrl(APP_URL);
        previewView.setOnTouchListener((v,event)->{
            if(event.getAction()==MotionEvent.ACTION_UP && camera!=null){
                try {
                    var point=previewView.getMeteringPointFactory().createPoint(event.getX(),event.getY());
                    camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point,FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE).setAutoCancelDuration(3,TimeUnit.SECONDS).build());
                } catch(Exception ignored) {}
            }
            return true;
        });
    }

    private void startNativeCamera(){
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            cameraPermissionPending=true; ActivityCompat.requestPermissions(this,new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION); return;
        }
        ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(this);
        future.addListener(()->{
            try {
                cameraProvider=future.get();
                CameraSelector selector=new CameraSelector.Builder().requireLensFacing(frontCamera?CameraSelector.LENS_FACING_FRONT:CameraSelector.LENS_FACING_BACK).build();
                Preview.Builder builder=new Preview.Builder().setTargetResolution(new Size(1920,1080));
                Camera2Interop.Extender<Preview> ext=new Camera2Interop.Extender<>(builder);
                ext.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);
                ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE,CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY);
                ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE,CaptureRequest.EDGE_MODE_HIGH_QUALITY);
                Preview preview=builder.build(); preview.setSurfaceProvider(previewView.getSurfaceProvider());
                cameraProvider.unbindAll();
                camera=cameraProvider.bindToLifecycle(this,selector,preview);
                previewView.setVisibility(View.VISIBLE);
                torchOn=false;
                syncNativePreviewBounds();
                notifyPage(true,frontCamera?"Przedni aparat aktywny":"Tylny aparat aktywny · autofokus i redukcja szumu");
            } catch(Exception e){
                camera=null; previewView.setVisibility(View.GONE);
                notifyPage(false,"Nie udało się uruchomić aparatu: "+(e.getMessage()==null?"błąd CameraX":e.getMessage()));
            }
        },ContextCompat.getMainExecutor(this));
    }

    private void stopNativeCamera(){
        if(cameraProvider!=null)cameraProvider.unbindAll(); camera=null; previewView.setVisibility(View.GONE); torchOn=false;
    }
    private void notifyPage(boolean active,String message){
        if(web!=null)web.post(()->web.evaluateJavascript("window.onNativeCameraState&&window.onNativeCameraState("+active+",\""+message.replace("\\","\\\\").replace("\"","\\\"")+"\")",null));
    }
    private void syncNativePreviewBounds(){
        if(web==null||previewView==null)return;
        web.post(()->web.evaluateJavascript("(function(){var e=document.getElementById('stage');if(!e)return;var r=e.getBoundingClientRect();if(window.AndroidBridge)AndroidBridge.updatePreviewBounds(r.left,r.top,r.width,r.height)})()",null));
    }

    private class AndroidBridge {
        @JavascriptInterface public void startCamera(boolean front){runOnUiThread(()->{frontCamera=front;startNativeCamera();});}
        @JavascriptInterface public void updatePreviewBounds(float x,float y,float width,float height){runOnUiThread(()->{
            if(previewView==null)return; float d=getResources().getDisplayMetrics().density*web.getScale();
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.max(1,(int)(width*d)),Math.max(1,(int)(height*d)));
            lp.leftMargin=(int)(x*d); lp.topMargin=(int)(y*d); previewView.setLayoutParams(lp);
        });}
        @JavascriptInterface public boolean setTorch(boolean enabled){
            if(camera==null||!camera.getCameraInfo().hasFlashUnit())return false;
            runOnUiThread(()->camera.getCameraControl().enableTorch(enabled)); torchOn=enabled; return true;
        }
        @JavascriptInterface public void setMirror(boolean enabled){runOnUiThread(()->previewView.setScaleX(enabled?-1f:1f));}
        @JavascriptInterface public void setFullscreen(boolean enabled){runOnUiThread(()->applyImmersiveMode(enabled));}
        @JavascriptInterface public boolean isFullscreen(){return immersive;}
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==CAMERA_PERMISSION&&cameraPermissionPending){cameraPermissionPending=false;
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startNativeCamera();
            else notifyPage(false,"Brak zgody na aparat. Zezwól Trace Studio na dostęp do kamery w ustawieniach Androida.");
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);if(code==FILE_PICKER&&fileCallback!=null){Uri[] uris=WebChromeClient.FileChooserParams.parseResult(result,data);fileCallback.onReceiveValue(uris);fileCallback=null;}}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus&&immersive)applyImmersiveMode(true);if(hasFocus)syncNativePreviewBounds();}
    private void applyImmersiveMode(boolean enabled){immersive=enabled;int flags=View.SYSTEM_UI_FLAG_LAYOUT_STABLE;if(enabled)flags|=View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;getWindow().getDecorView().setSystemUiVisibility(flags);syncNativePreviewBounds();}
    @Override public void onBackPressed(){if(immersive){applyImmersiveMode(false);if(web!=null)web.evaluateJavascript("window.setFullscreenMode&&window.setFullscreenMode(false)",null);return;}if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){stopNativeCamera();if(fileCallback!=null)fileCallback.onReceiveValue(null);if(web!=null)web.destroy();super.onDestroy();}
}
