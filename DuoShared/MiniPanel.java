package duo;

import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.ArrayList;
import static duo.Panel.*;

// UI thread only. Unity supplies the current screen token and all gameplay state.
final class MiniPanel {
    private final Panel p;
    private final Game game;
    int kind,token,phase,detail;
    boolean ready;
    String caption="",round="",notice="";
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final RectF view=new RectF();
    final ArrayList<int[]> points=new ArrayList<>();
    int[] course;
    Bitmap map,front,spare;
    int xmin,ymin,xmax,ymax;
    SurfaceView surface;
    boolean copying,loupe,drag;
    float lensX,lensY,ax,ay;
    int revision,downRevision=-1,drawRevision=-1;
    int contact=-1,helm;
    long first,updated,frameTime;
    float lastX,lastY;
    private static final String[] TITLES={"","古董鉴定","打苍蝇","冰风谷 · 滑雪","行船","永安当捉鬼"};
    MiniPanel(Panel p){this.p=p;game=p.game;}

    void leave(){
        if(kind==0)return;
        cancel();revision++;kind=token=helm=0;view.setEmpty();
        p.removeCallbacks(pump);front=spare=map=null;surface=null;
        p.hits.clear();p.tasks.clear();p.downTicket=-1;p.ignoreUntil=SystemClock.uptimeMillis()+200;
        p.invalidate();
    }
    boolean accept(String text){
        if(text==null||!text.startsWith("M0\t")){leave();return false;}
        String[] lines=text.split("\n"),v=lines[0].split("\t",-1);
        int k=i(v,1),id=i(v,2),mode=i(v,3),info=i(v,5);
        boolean open=i(v,4)!=0;
        boolean fresh=k!=kind||id!=token;
        if(fresh){
            leave();closeup=hasRoute=loupe=false;panX=panY=0;p.confirm=null;p.hint=null;p.ticket=0;p.dragging=p.pinching=false;
            p.hits.clear();p.tasks.clear();
        }
        if(fresh||mode!=phase||open!=ready||((k==1||k==5)&&detail!=info)){
            cancel();revision++;view.setEmpty();p.confirm=null;
            if(kind==4&&mode!=phase)map=null;
            if(mode!=phase){frameTime=0;loupe=false;if(k==5){panX=panY=0;closeup=false;}}
        }
        kind=k;token=id;phase=mode;ready=open;detail=info;
        caption=v.length>6?v[6]:"";updated=SystemClock.uptimeMillis();
        points.clear();course=null;round=notice="";
        for(int j=1;j<lines.length;j++){
            String[] a=lines[j].split("\t");
            if(a[0].equals("MG"))grid(i(a,1),i(a,2),a[3]);
            if(a[0].equals("MP"))points.add(new int[]{i(a,1),i(a,2),i(a,3)});
            if(a[0].equals("MH")){
                round="第 "+a[1]+" 档   ·   "+(phase==2?"精 "+a[3]+"   ·   "+a[4]+" 秒":"余钱 "+a[2]+" 文");
                if(a.length>5&&!a[5].startsWith("方向移动"))notice=a[5];
            }
            if(a[0].equals("MR"))route(a);
            if(a[0].equals("MB")){
                ball=i(a,1);warning=i(a,2)!=0;won=i(a,3)!=0;overflow=i(a,4)!=0;
            }
            if(a[0].equals("MC")){allowed=i(a,1)!=0;boss=i(a,2);selectedTrap=i(a,3);}
            if(a[0].equals("ME")){
                result=phase==9?"离开捉鬼布置？":i(a,1)!=0?"第 "+a[2]+" 档获胜":"捉鬼失败";
                notice=a.length>3?a[3]:"";
            }
            if(a[0].equals("MS")){
                course=new int[a.length-1];
                for(int z=1;z<a.length;z++)course[z-1]=i(a,z);
            }
        }
        if(fresh&&map==null&&(kind==4||kind==5))send(99);
        if(fresh&&kind==3&&!hasRoute)send(99);
        if(fresh&&(kind==1||kind==2||kind==4))capture();
        p.invalidate();return true;
    }
    void grid(int w,int h,String data){
        if(w<=0||h<=0||(long)w*h>4000000||data.length()!=(w*h+3)/4)return;
        int[] b=new int[w*h];xmin=w;ymin=h;xmax=ymax=0;
        for(int j=0;j<b.length;j++){
            if((Character.digit(data.charAt(j/4),16)&(1<<(j%4)))==0)continue;
            int x=j%w,y=j/w;
            b[j]=kind==4?0xff307a80:0xff245e80;
            xmin=Math.min(xmin,x);ymin=Math.min(ymin,y);xmax=Math.max(xmax,x+1);ymax=Math.max(ymax,y+1);
        }
        map=xmin>=xmax||ymin>=ymax?null:Bitmap.createBitmap(b,w,h,Bitmap.Config.ARGB_8888);
    }
    static SurfaceView find(View v){
        if(v instanceof SurfaceView&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0)return (SurfaceView)v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int j=0;j<g.getChildCount();j++){
                SurfaceView s=find(g.getChildAt(j));if(s!=null)return s;
            }
        }
        return null;
    }
    private final Runnable pump=this::capture;
    void later(int delay){p.removeCallbacks(pump);if(kind!=0)p.postDelayed(pump,delay);}
    void capture(){
        if(copying||(kind!=1&&kind!=2&&kind!=4)||game.panel!=p)return;
        if(surface==null||!surface.isShown())surface=find(game.getWindow().getDecorView());
        if(kind==4){if(surface==null)later(150);return;}
        if(surface==null||!surface.getHolder().getSurface().isValid()){later(180);return;}
        Rect box=surface.getHolder().getSurfaceFrame();
        int w=box.width(),h=box.height(),unit=Math.min(w/4,h/3);
        if(unit<=0){later(150);return;}
        // Unity's CanvasScaler is Expand, with a centered 800 x 600 playfield.
        int x=(w-4*unit)/2,y=(h-3*unit)/2;
        final int rev=revision;
        if(spare==null)spare=Bitmap.createBitmap(960,720,Bitmap.Config.ARGB_8888);
        Bitmap dst=spare;spare=null;copying=true;
        try{
            PixelCopy.request(surface,new Rect(x,y,x+4*unit,y+3*unit),dst,result->{
                copying=false;
                if((kind!=1&&kind!=2)||game.panel!=p)return;
                if(result==PixelCopy.SUCCESS&&rev==revision){
                    spare=front;front=dst;frameTime=SystemClock.uptimeMillis();p.invalidate();
                }else spare=dst;
                later(result==PixelCopy.SUCCESS?(kind==2?16:kind==1?49:33):160);
            },game.ui);
        }catch(IllegalArgumentException|IllegalStateException ignored){copying=false;spare=dst;surface=null;later(180);}
    }
    void send(int op){if(ready||op==99)p.cmd(11,token,op,phase);}
    void key(Canvas c,String title,int x,int y,int w,int h,int op,boolean on){
        p.button(c,title,x,y,w,h,on,()->send(op));
    }
    void board(Canvas c,int x,int y,int w,int h){
        view.set(x,y,x+w,y+h);
        p.rect(c,x-2,y-2,w+4,h+4,0xff719c92);
        p.rect(c,x,y,w,h,BG);
        if(front==null||frameTime==0||SystemClock.uptimeMillis()-frameTime>900){
            p.label(c,"请看上屏  ·  正在同步画面",x+w/2,y+h/2,24,QUIET,true);return;
        }
        Rect src=null;
        if(loupe){
            int l=Math.round(Math.max(0,Math.min(480,lensX-240)));
            int t=Math.round(Math.max(0,Math.min(360,lensY-180)));
            src=new Rect(l,t,l+480,t+360);
        }
        c.drawBitmap(front,src,view,ink);
    }
    void chart(Canvas c,int x,int y,int w,int h,boolean local){
        p.rect(c,x,y,w,h,0xcf031e28);
        if(map==null){p.label(c,"等待地图数据",x+w/2,y+h/2,23,QUIET,true);return;}
        float u=Math.min((w-26f)/(xmax-xmin),(h-26f)/(ymax-ymin));
        float left=x+(w-u*(xmax-xmin))*.5f,top=y+(h-u*(ymax-ymin))*.5f;
        if(local&&!points.isEmpty()){
            int[] boat=points.get(0);
            u=Math.max(u,Math.min(6*u,(w-24f)/(xmax-xmin)));
            left=x+w*.5f-(boat[1]+.5f-xmin)*u;
            top=y+h*.32f-(boat[2]+.5f-ymin)*u;
        }
        c.save();c.clipRect(x,y,x+w,y+h);
        // GameBox X is reversed relative to Unity. Orient the river downstream up.
        if(kind==4)c.rotate(180,x+w*.5f,y+h*.5f);
        c.drawBitmap(map,new Rect(xmin,ymin,xmax,ymax),new RectF(left,top,left+u*(xmax-xmin),top+u*(ymax-ymin)),ink);
        for(int j=points.size()-1;j>=0;j--){
            int[] a=points.get(j);
            float px=left+(a[1]+.5f-xmin)*u,py=top+(a[2]+.5f-ymin)*u;
            int k=a[0],color=k==0?GOLD:k==1?JADE:RED;
            ink.setColor(BG);c.drawCircle(px,py,k==0?10:6,ink);
            ink.setColor(color);c.drawCircle(px,py,k==0?8:4,ink);
        }
        c.restore();
    }

    final Path snow=new Path(),passed=new Path();
    final float[] snowX=new float[161],snowY=new float[161];
    boolean hasRoute,warning,won,overflow,allowed;
    int ball=-1,selectedTrap,boss;
    String result="";
    // Rotate the sampled course so its start is on the left and finish on the right.
    void route(String[] a){
        if(a.length!=323)return;
        float x0=i(a,1),z0=i(a,2);
        double angle=Math.atan2(i(a,322)-z0,i(a,321)-x0);
        float co=(float)Math.cos(angle),si=(float)Math.sin(angle);
        float l=0,r=0,t=0,b=0;
        for(int j=0;j<=160;j++){
            float x=i(a,j*2+1)-x0,z=i(a,j*2+2)-z0;
            float u=snowX[j]=x*co+z*si,v=snowY[j]=x*si-z*co;
            l=Math.min(l,u);r=Math.max(r,u);t=Math.min(t,v);b=Math.max(b,v);
        }
        snow.rewind();
        for(int j=0;j<=160;j++){
            // Schematic map. Preserve bends even on a very long narrow descent.
            snowX[j]=55+425*(.8f*(snowX[j]-l)/Math.max(1,r-l)+.2f*j/160);
            snowY[j]=267+224*((snowY[j]-t)/Math.max(1,b-t)-.5f);
            if(j==0)snow.moveTo(snowX[j],snowY[j]);else snow.lineTo(snowX[j],snowY[j]);
        }
        hasRoute=true;
    }
    float sample(float[] data,int pct){
        float f=Math.max(0,Math.min(10000,pct))*.016f;
        int n=Math.min(159,(int)f);
        return data[n]+(data[n+1]-data[n])*(f-n);
    }
    void dot(Canvas c,float x,float y,float radius,int color){
        ink.setStyle(Paint.Style.FILL);ink.setColor(BG);c.drawCircle(x,y,radius+2,ink);
        ink.setColor(color);c.drawCircle(x,y,radius,ink);
    }
    void path(Canvas c,Path line,float width,int color){
        ink.setColor(color);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(width);
        ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(line,ink);ink.setStyle(Paint.Style.FILL);
    }
    void ski(Canvas c){
        if(course==null||course.length!=9){p.label(c,"请在上屏操作",400,300,28,INK,true);return;}
        int now=course[0],next=10001;
        p.label(c,"剩余 "+course[1]+" 秒    ·    拾取 "+course[2]+" 件",548,29,24,INK,true);
        p.rect(c,16,73,504,399,0xd8052332);
        p.rect(c,533,73,251,399,0xca031e28);
        p.label(c,"冰风谷雪道",38,101,22,QUIET,false);
        if(hasRoute){
            path(c,snow,21,0xff24607a);path(c,snow,13,0xffb8dded);
            passed.rewind();passed.moveTo(snowX[0],snowY[0]);
            for(int k=1;k<=160&&k*10000<=now*160;k++)passed.lineTo(snowX[k],snowY[k]);
            float px=sample(snowX,now),py=sample(snowY,now);
            passed.lineTo(px,py);path(c,passed,11,0xff318989);
            for(int k=3;k<9;k++){
                int d=course[k];
                if(d>now)next=Math.min(next,d);
                dot(c,sample(snowX,d),sample(snowY,d),6,d>now?RED:QUIET);
            }
            float endX=snowX[160],endY=snowY[160];
            dot(c,endX,endY,10,JADE);
            p.label(c,"终点",endX,endY-27,19,INK,true);
            if(ball>=0)dot(c,sample(snowX,ball),sample(snowY,ball),11,Color.WHITE);
            dot(c,px,py,12,GOLD);
        }
        p.label(c,"金 · 自己",95,438,20,GOLD,true);
        p.label(c,"红 · 障碍",260,438,20,RED,true);
        p.label(c,"白 · 雪球",426,438,20,INK,true);
        p.label(c,phase==3?"本局得分":"雪道进度",658,123,24,QUIET,true);
        p.label(c,phase==3?""+detail:now/100+"%",658,198,57,GOLD,true);
        p.rect(c,559,257,199,5,0xff29565e);p.rect(c,559,257,199*now/10000f,5,JADE);
        for(int k=3;k<9;k++){
            float x=559+199*course[k]/10000f;
            p.rect(c,x-1.5f,251,3,17,course[k]>now?RED:QUIET);
        }
        dot(c,559+199*now/10000f,259,6,GOLD);
        boolean near=next<=10000&&next-now<450;
        String advice=phase==0?"跳起避开障碍":phase==2?"正在结算":phase==3?(won?"顺利抵达":"未能抵达"):
            near?"前方有障碍":warning?"注意雪球":now>=5000?"连按加速":next>10000?"冲向终点":"留意红点";
        p.label(c,advice,658,325,27,near||warning?RED:INK,true);
        String hint=phase==0?"后半程连按加速":phase==3?(overflow?"行囊已满":"本局结束"):
            phase==1&&next<=10000?"距障碍约 "+Math.max(1,Math.round((next-now)/100f))+"%":"";
        p.label(c,hint,658,392,21,QUIET,true);
        if(phase==1){
            key(c,"跳 跃",18,490,373,93,1,true);key(c,"加 速",409,490,373,93,2,false);
        }else if(phase==0||phase==3){
            if(phase==3&&overflow){
                key(c,"重试领取",18,490,373,93,3,true);
                p.label(c,"放弃奖励请在上屏确认",594,535,22,QUIET,true);
            }else key(c,phase==0?"开始滑雪":"继续",170,490,460,93,3,true);
        }
    }
    final RectF field=new RectF(16,72,480,526);
    boolean closeup,movingMap;
    float gridX,gridY,cell,panX,panY,startX,startY;
    void ghostChart(Canvas c){
        p.rect(c,16,72,464,454,0xdb041e2c);cell=0;
        if(map==null){p.label(c,"等待场地数据",248,290,24,QUIET,true);return;}
        cell=Math.min(434f/(xmax-xmin),426f/(ymax-ymin))*(closeup?2.5f:1);
        float maxX=Math.max(0,(xmax-xmin)*cell*.5f-175);
        float maxY=Math.max(0,(ymax-ymin)*cell*.5f-175);
        panX=Math.max(-maxX,Math.min(maxX,panX));panY=Math.max(-maxY,Math.min(maxY,panY));
        gridX=248-(xmax+xmin)*.5f*cell+panX;gridY=299-(ymax+ymin)*.5f*cell+panY;
        c.save();c.clipRect(field);
        ink.setColor(INK);ink.setFilterBitmap(false);
        c.drawBitmap(map,null,new RectF(gridX,gridY,gridX+cell*map.getWidth(),gridY+cell*map.getHeight()),ink);
        ink.setFilterBitmap(true);
        for(int j=points.size()-1;j>=0;j--){
            int[] a=points.get(j);int k=a[0];
            float px=gridX+(a[1]+.5f)*cell,py=gridY+(a[2]+.5f)*cell;
            if(k==0&&phase==0){
                ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(3);ink.setColor(GOLD);
                c.drawCircle(px,py,12,ink);c.drawLine(px-18,py,px-8,py,ink);c.drawLine(px+8,py,px+18,py,ink);
                c.drawLine(px,py-18,px,py-8,ink);c.drawLine(px,py+8,px,py+18,ink);
                ink.setStyle(Paint.Style.FILL);
            }else if(k==4){
                ink.setColor(GOLD);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2);
                c.drawRect(px-7,py-7,px+7,py+7,ink);ink.setStyle(Paint.Style.FILL);
            }else dot(c,px,py,k==0?8:k==3?7:5,k==0?GOLD:k==2?RED:k==3?0xff58f1b8:JADE);
        }
        c.restore();
    }
    void chooseTile(float x,float y){
        if(cell<=0||map==null||phase==1)return;
        int tx=(int)Math.floor((x-gridX)/cell),ty=(int)Math.floor((y-gridY)/cell);
        if(phase==0&&detail==0){
            float best=12;
            for(int[] a:points)if(a[0]==3||a[0]==4){
                float d=(float)Math.hypot(x-gridX-(a[1]+.5f)*cell,y-gridY-(a[2]+.5f)*cell);
                if(d<best){best=d;tx=a[1];ty=a[2];}
            }
        }
        if(tx>=0&&tx<map.getWidth()&&ty>=0&&ty<map.getHeight()&&tx<32768&&ty<32768)
            send(0x40000000|(tx<<15)|ty);
    }
    boolean hasTrigger(){
        for(int[] a:points)if(a[0]==4)return true;
        return false;
    }
    void ghost(Canvas c){
        if(phase>=9){
            p.rect(c,62,132,676,323,0xd8041f32);
            p.label(c,result,400,208,33,GOLD,true);
            p.label(c,p.clip(notice,28),400,292,22,INK,true);
            if(phase==9||phase==15||phase==16){
                key(c,phase==9?"退出并退款":phase==15?"继续下一档":"重试",94,355,286,74,8,phase!=9);
                key(c,phase==9?"继续布置":"离开",420,355,286,74,9,phase==9);
            }else if(phase==13)p.label(c,"请在上屏确认是否放弃现金",400,383,22,QUIET,true);
            else if(phase==12||phase==14||phase==17)key(c,"继续",240,355,320,74,8,true);
            return;
        }
        p.label(c,round,424,29,22,INK,true);
        p.button(c,closeup?"全图":"放大",656,5,128,49,closeup,()->{
            closeup=!closeup;panX=panY=0;
            if(closeup&&map!=null)for(int[] a:points)if(a[0]==0){
                panX=((xmin+xmax-1)*.5f-a[1])*cell*2.5f;panY=((ymin+ymax-1)*.5f-a[2])*cell*2.5f;break;
            }
        });
        ghostChart(c);
        p.label(c,phase==0?"金 · 选点":"金 · 自己",90,562,20,GOLD,true);
        p.label(c,"青 · 机关",247,562,20,JADE,true);
        p.label(c,"红 · 鬼怪",406,562,20,RED,true);
        p.rect(c,491,72,293,104,0xb4031e31);
        String[] title=caption.split(" · ",2);
        p.label(c,title[0],637,103,27,GOLD,true);
        if(title.length==2)p.label(c,title[1],637,149,19,INK,true);
        boolean placing=phase==0&&detail==1;
        if(placing)p.label(c,"已选定机关",637,216,22,QUIET,true);
        else{
            key(c,"上一种",492,187,140,60,1,false);
            key(c,"下一种",643,187,140,60,2,false);
        }
        boolean remote=selectedTrap==1||selectedTrap==3;
        if(phase==2){
            p.label(c,"龙葵 · 精 "+boss,637,288,23,INK,true);
            key(c,"使用道具",492,331,291,81,4,true);
            p.label(c,"点地图行走",637,452,22,JADE,true);
            p.label(c,"放大后可拖动地图",637,492,19,QUIET,true);
            return;
        }
        if(placing)p.label(c,remote?"点空地选择触发位置":"点空地调整朝向",637,286,21,GOLD,true);
        else key(c,phase==0?"切到道具":"切到机关",492,257,291,59,3,false);
        if(phase==1&&detail==0)p.label(c,"血咒无需购买",637,366,22,QUIET,true);
        else if(phase==0&&!allowed)p.label(c,"请选择另一处空地",637,366,21,QUIET,true);
        else key(c,phase==1?"购买":placing?(remote?"确认触发点":"确认朝向"):"布置机关",492,328,291,72,4,true);
        if(phase==0)key(c,placing?"取消本件并退款":"拆除退款",492,411,291,56,placing?7:5,false);
        String tip=notice.contains("不足")||notice.contains("已满")||notice.contains("无法容纳")?notice:
            phase==1?"购买后可在捉鬼时使用":placing?"金圈标出当前选点":hasTrigger()?"选金色方框可拆除远程机关":"点地图选位置或已有机关";
        p.label(c,p.clip(tip,14),637,493,18,QUIET,true);
        if(!placing){
            key(c,"离开",492,527,104,59,7,false);
            key(c,"开始捉鬼",605,527,178,59,6,false);
        }
    }
    void draw(Canvas c){
        drawRevision=revision;view.setEmpty();
        if(kind==2){board(c,0,0,800,600);return;}
        p.rect(c,0,0,800,59,0xb0001826);
        p.label(c,TITLES[kind],24,29,28,GOLD,false);
        if(kind==1){
            p.button(c,loupe?"还原":"放大",651,4,140,49,loupe,()->{
                loupe=!loupe;lensX=480;lensY=360;
            });
            p.label(c,loupe?"拖动查看细节，先还原再操作":"轻触画面操作",421,28,21,QUIET,true);
            board(c,84,62,632,474);
            if(loupe){p.label(c,"二倍查看  ·  不改变游戏内的放大镜次数",400,568,22,JADE,true);return;}
            if(phase==1){
                key(c,"选左",22,541,238,55,1,detail==0);
                key(c,"选右",281,541,238,55,2,detail==1);
                key(c,"确认鉴定",540,541,238,55,3,detail>=0);
            }else if(phase==7){
                key(c,"回到展柜",62,541,310,55,5,false);
                key(c,"开始鉴定",428,541,310,55,4,true);
            }else if(phase==4||phase==5)key(c,"继续",264,541,272,55,6,true);
            else p.label(c,phase==0?"点选一件古董，查看细节":"按画面提示操作",400,568,23,QUIET,true);
        }else if(kind==3){
            ski(c);
        }else if(kind==4){
            p.label(c,caption.isEmpty()?"航段 "+(phase+1)+"/5   ·   船体 "+detail:caption,458,29,21,INK,true);
            chart(c,20,70,224,357,false);
            chart(c,253,70,527,357,true);
            p.label(c,"全程",55,94,20,INK,true);
            p.label(c,"近景",289,94,20,INK,true);
            p.label(c,"金点为船位   ·   按住左右舵转向",400,453,21,QUIET,true);
            p.tablet(c,15,487,152,94,helm<0,434);p.tablet(c,633,487,152,94,helm>0,434);
            p.label(c,"左舵",91,534,27,INK,true);p.label(c,"右舵",709,534,27,INK,true);
            String[] speeds={"低速","中速","高速","全速"};
            for(int j=0;j<4;j++)key(c,speeds[j],174+j*114,487,110,94,j+1,caption.contains(speeds[j]));
        }else if(kind==5)ghost(c);
    }
    // Forward a single pointer only to our own Unity surface. Fit 800:600
    // inside it just as CanvasScaler does, irrespective of the two displays' DPI.
    void dispatch(int action,float x,float y){
        if(surface==null||!surface.isShown()||!game.foreground)return;
        float u=Math.min(surface.getWidth()/800f,surface.getHeight()/600f);
        int[] pos=new int[2];surface.getLocationInWindow(pos);
        lastX=x;lastY=y;
        MotionEvent e=MotionEvent.obtain(first,SystemClock.uptimeMillis(),action,
            pos[0]+surface.getWidth()*.5f+(x-400)*u,
            pos[1]+surface.getHeight()*.5f+(y-300)*u,0);
        try{e.setSource(InputDevice.SOURCE_TOUCHSCREEN);game.dispatchTouchEvent(e);}
        finally{e.recycle();}
    }
    void cancel(){
        if(contact>=0)dispatch(MotionEvent.ACTION_CANCEL,lastX,lastY);
        contact=-1;downRevision=-1;helm=0;drag=movingMap=false;
    }
    boolean touch(MotionEvent e,float x,float y){
        int a=e.getActionMasked();
        if(!ready||drawRevision!=revision||SystemClock.uptimeMillis()-updated>500||
           a==MotionEvent.ACTION_CANCEL||e.getPointerCount()!=1){cancel();return true;}
        if(a==MotionEvent.ACTION_DOWN){
            cancel();first=SystemClock.uptimeMillis();ax=x;ay=y;downRevision=revision;
            if(kind==4&&y>=487&&y<581&&x>=15&&x<785&&(x<167||x>=633)){
                helm=x<167?-1:1;contact=e.getPointerId(0);
                dispatch(a,helm<0?90:710,545);p.invalidate();return true;
            }
            if(kind==5&&phase<9&&field.contains(x,y)){
                startX=panX;startY=panY;movingMap=true;return true;
            }
            if(view.contains(x,y)){
                if(loupe){drag=true;return true;}
                if(front==null||frameTime==0||first-frameTime>450){cancel();return true;}
                contact=e.getPointerId(0);
            }
        }
        if(downRevision!=revision)return true;
        if(movingMap){
            if(Math.hypot(x-ax,y-ay)>8)drag=true;
            if(drag&&closeup){panX=startX+x-ax;panY=startY+y-ay;p.invalidate();}
            if(!drag&&a==MotionEvent.ACTION_UP&&field.contains(x,y))chooseTile(x,y);
        }else if(drag){
            lensX=Math.max(240,Math.min(720,lensX+(ax-x)*480/view.width()));
            lensY=Math.max(180,Math.min(540,lensY+(ay-y)*360/view.height()));
            ax=x;ay=y;p.invalidate();
        }else if(contact>=0){
            if(e.getPointerId(0)!=contact||(helm==0&&!view.contains(x,y))){cancel();return true;}
            if(helm!=0){
                if(a==MotionEvent.ACTION_UP)dispatch(a,lastX,lastY);
            }else dispatch(a,(x-view.left)*800/view.width(),(y-view.top)*600/view.height());
        }else if(a==MotionEvent.ACTION_UP){
            for(int j=p.hits.size()-1;j>=0;j--){
                RectF box=p.hits.get(j);
                if(box.contains(x,y)&&box.contains(ax,ay)){
                    p.tasks.get(j).run();p.invalidate();break;
                }
            }
        }
        if(a==MotionEvent.ACTION_UP){contact=-1;helm=0;downRevision=-1;drag=false;p.invalidate();}
        return true;
    }
}
