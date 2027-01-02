package duo;

import android.app.*;
import android.os.*;
import android.view.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.util.Log;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import static android.view.WindowManager.LayoutParams.*;

public final class Game extends com.unity3d.player.UnityPlayerActivity implements DisplayManager.DisplayListener {
    final java.util.ArrayList<String> dialogueHistory=new java.util.ArrayList<>();
    static { System.loadLibrary("duo"); }
    static native String tick(int request,int flags,int action,int id,int who,int slot);
    final Handler ui=new Handler(Looper.getMainLooper());
    final AtomicReference<int[]> pending=new AtomicReference<>();
    volatile int generation,request,flags;
    Panel panel;Presentation dialog;WindowManager windows;int display=-1;
    boolean foreground;
    Handler gameThread;
    protected void onResume(){
        super.onResume();foreground=true;
        getSystemService(DisplayManager.class).registerDisplayListener(this,ui);
        ui.postDelayed(this::mount,650);
    }
    protected void onPause(){
        if(panel!=null)panel.mini.cancel();
        foreground=false;getSystemService(DisplayManager.class).unregisterDisplayListener(this);
        unmount();super.onPause();
    }
    public void onDisplayAdded(int id){ui.postDelayed(this::mount,500);}
    public void onDisplayChanged(int id){if(id==display&&panel!=null)panel.invalidate();else if(panel==null)mount();}
    public void onDisplayRemoved(int id){if(id==display){unmount();ui.postDelayed(this::mount,500);}}
    void unmount(){
        if(panel!=null)panel.mini.leave();
        generation++;pending.set(null);flags=0;request=0;
        if(gameThread!=null){
            gameThread.post(()->tick(0,0,-2,0,0,0));
            gameThread=null;
        }
        try{if(windows!=null&&panel!=null)windows.removeViewImmediate(panel);}catch(Exception ignored){}
        try{if(dialog!=null)dialog.dismiss();}catch(Exception ignored){}
        panel=null;dialog=null;windows=null;display=-1;
    }
    void mount(){
        if(!foreground||panel!=null)return;
        Display d=Start.secondary(this);if(d==null)return;
        int mode=FLAG_NOT_FOCUSABLE|FLAG_LAYOUT_IN_SCREEN|FLAG_KEEP_SCREEN_ON;
        if(Settings.canDrawOverlays(this))try{
            Context ctx=createDisplayContext(d);
            if(Build.VERSION.SDK_INT>=30)ctx=ctx.createWindowContext(TYPE_APPLICATION_OVERLAY,null);
            windows=ctx.getSystemService(WindowManager.class);
            panel=new Panel(ctx,this);
            windows.addView(panel,new WindowManager.LayoutParams(-1,-1,TYPE_APPLICATION_OVERLAY,mode,PixelFormat.OPAQUE));
        }catch(Exception e){Log.w("PalDuo","overlay",e);windows=null;panel=null;}
        if(panel==null)try{
            dialog=new Presentation(this,d,android.R.style.Theme_Material_NoActionBar_Fullscreen);
            dialog.getWindow().addFlags(mode);panel=new Panel(dialog.getContext(),this);
            dialog.setContentView(panel);dialog.show();
        }catch(Exception e){unmount();Log.w("PalDuo","display",e);return;}
        display=d.getDisplayId();connect(++generation,0);
    }
    static Object member(Object obj,String name)throws Exception{
        Field f=obj.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(obj);
    }
    void connect(int gen,int attempt){
        if(gen!=generation||panel==null)return;
        try{
            Object player=getClass().getMethod("getUnityPlayerConnection").invoke(this);
            Object thread=member(player,"m_MainThread");
            Handler h=(Handler)member(thread,"c");
            if(h==null||h.getLooper().getThread()!=thread)throw new IllegalStateException();
            Handler unity=new Handler(h.getLooper());
            gameThread=unity;
            unity.postDelayed(new Runnable(){
                public void run(){
                    if(gen!=generation)return;
                    int[] cmd=pending.getAndSet(null);
                    if(cmd==null)cmd=new int[4];
                    String data=tick(request,flags,cmd[0],cmd[1],cmd[2],cmd[3]);
                    ui.post(()->{
                        if(gen!=generation||panel==null)return;
                        try{panel.update(data);}catch(Exception e){Log.w("PalDuo","snapshot",e);panel.alert("状态同步失败");}
                        if(gen==generation)unity.postDelayed(this,panel.mini.kind!=0?44:panel.hint!=null?42:panel.combat?150:panel.dialogueActive||panel.state==2?50:(flags&12288)!=0&&request!=4?48:request==0?(panel.cameraUp?48:95):240);
                    });
                }
            },450);
        }catch(Exception e){
            if(attempt<12)ui.postDelayed(()->connect(gen,attempt+1),400);
            else{panel.alert("未连接游戏线程，请重新启动");Log.w("PalDuo","thread",e);}
        }
    }
}
