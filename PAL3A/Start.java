package duo;

import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.net.Uri;
import java.io.*;
import java.security.*;
import java.util.*;
import java.nio.file.*;

public final class Start extends Activity {
    static final String VERSION="06";
    Typeface kai;
    private TextView note, enter, permission;
    private boolean ready;
    static Display secondary(Context c){
        for(Display d:c.getSystemService(DisplayManager.class).getDisplays())
            if(d.getDisplayId()!=Display.DEFAULT_DISPLAY && d.isValid() &&
                (d.getFlags() & Display.FLAG_PRIVATE)==0 &&
                (d.getFlags() & Display.FLAG_PRESENTATION)!=0) return d;
        for(Display d:c.getSystemService(DisplayManager.class).getDisplays())
            if(d.getDisplayId()!=Display.DEFAULT_DISPLAY && d.isValid() &&
                (d.getFlags() & Display.FLAG_PRIVATE)==0) return d;
        return null;
    }
    TextView row(LinearLayout box,String text,int size,int color){
        TextView t=new TextView(this);t.setGravity(Gravity.CENTER);t.setTextSize(size);
        t.setTypeface(kai);t.setShadowLayer(3,1,2,0xff001817);
        t.setTextColor(color);t.setText(text);t.setPadding(24,12,24,12);box.addView(t);return t;
    }
    protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        kai=Typeface.createFromAsset(getAssets(),"duoskin/kai.ttf");
        box.setGravity(Gravity.CENTER);
        ScrollView viewport=new ScrollView(this);
        viewport.setFillViewport(true);
        viewport.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(),Panel.read(this,530)));
        viewport.addView(box,ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        setContentView(viewport);
        row(box,"仙剑三外传 · 问情篇  ·  双屏",30,0xffffdea1);
        note=row(box,"检查本地资源…",15,0xffd5ede1);
        permission=row(box,"",15,0xff87dfc9);
        permission.setOnClickListener(v->{
            try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName())));}
            catch(Exception e){note.setText("请在系统设置中允许本应用显示在其他应用上层");}
        });
        enter=row(box,"准备中",18,0xffffdea1);
        enter.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(),Panel.read(this,13)));
        enter.setPadding(24,12,24,12);
        enter.getLayoutParams().width=(int)(getResources().getDisplayMetrics().density*274);
        enter.setOnClickListener(v->{if(ready){startActivity(new Intent(this,Game.class));finish();}});
        row(box,"Pal3.Unity v0.88 · 柒才    /    RP Duo Lite Plus    ·    测试版 "+VERSION,12,0xffa1bcb3);
        row(box,Imprint.NOTICE,15,0xffffdea1).setPadding(24,3,24,2);
        row(box,Imprint.ADDRESS,13,0xffb7ddd2).setPadding(24,2,24,8);
        new Thread(()->{
            try{prepare();runOnUiThread(()->{
                ready=true;note.setText("本地资源就绪   ·   首次打开游戏可能需要稍候");
                enter.setText("    进入游戏    ");
            });}
            catch(Exception e){runOnUiThread(()->note.setText("准备失败  "+e.getMessage()+"\n请检查可用空间后重启")); }
        },"DuoData").start();
    }
    protected void onResume(){
        super.onResume();
        permission.setText(secondary(this)==null?"未检测到副屏，可单屏启动":Settings.canDrawOverlays(this)?
            "下屏悬浮窗已允许":"点此授权下屏悬浮窗，或直接进入尝试系统副屏");
    }
    void prepare() throws Exception {
        File base=getExternalFilesDir(null);
        if(base==null)throw new IOException("应用存储不可用");
        File root=new File(base,"PAL3A");
        BufferedReader in=new BufferedReader(new InputStreamReader(getAssets().open("files.tsv"),"UTF-8"));
        byte[] buf=new byte[512*1024];
        ArrayList<String[]> todo=new ArrayList<>();long total=0;
        try{for(String s;(s=in.readLine())!=null;){
            String[] p=s.split("\t");File f=new File(root,p[0]);
            if(!f.getCanonicalPath().startsWith(root.getCanonicalPath()+"/"))throw new IOException("资源路径错误");
            if(f.isFile()&&f.length()==Long.parseLong(p[1]))continue;
            todo.add(p);total+=Long.parseLong(p[1]);
        }}finally{in.close();}
        if(base.getUsableSpace()<total+134217728L)throw new IOException("解包需要约 2 GB 空间");
        int last=-1;long done=0;
        for(String[] p:todo){
            File f=new File(root,p[0]);f.getParentFile().mkdirs();File tmp=new File(f.getPath()+".part");
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(InputStream src=getAssets().open("duodata/"+p[0]);OutputStream out=new FileOutputStream(tmp)){
                int n;while((n=src.read(buf))!=-1){
                    out.write(buf,0,n); hash.update(buf,0,n);done+=n;final int pct=(int)(done*100/total);
                    if(pct!=last){last=pct;runOnUiThread(()->note.setText("首次准备并校验游戏数据    "+pct+"%"));}
                }
            }
            if(!String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,hash.digest())).equals(p[2]))
                throw new IOException("校验失败 "+p[0]);
            Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
