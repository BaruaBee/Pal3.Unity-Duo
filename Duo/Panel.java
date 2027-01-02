package duo;

import android.content.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

final class Panel extends View {
    static final int BG=0xff001e25, CARD=0xff073e44, LIGHT=0xff10645e, INK=0xfffff6dd,
        QUIET=0xffb7ddd2, JADE=0xff83efd2, GOLD=0xffffde91, RED=0xfffa9378;
    static final int[] portraits={297,299,301,298,300}, faces={405,403,401,404,406};
    static final int[] navIdle={549,526,527,550}, navGold={552,544,545,520};
    static final String[] nav={"地图","背包","人物","更多"};
    final android.util.SparseArray<Bitmap> atlas=new android.util.SparseArray<>();
    final Paint brush=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    final RectF dest=new RectF();
    final Rect strip=new Rect();
    final Path frame=new Path();
    static Bitmap read(Context context,int id){
        try(java.io.InputStream in=context.getAssets().open("duoskin/"+id+".png")){
            return BitmapFactory.decodeStream(in);
        }catch(java.io.IOException ex){throw new IllegalStateException(ex);}
    }
    void sprite(Canvas c,int id,float x,float y,float w,float h,int alpha){
        Bitmap img=atlas.get(id);
        if(img==null){img=read(game,id);atlas.put(id,img);}
        dest.set(x,y,x+w,y+h);brush.setAlpha(alpha);c.drawBitmap(img,null,dest,brush);
    }
    void panelFrame(Canvas c){
        Bitmap art=atlas.get(76);
        if(art==null){art=read(game,76);atlas.put(76,art);}
        int h=art.getHeight(),bottom=combat?597:522;
        brush.setAlpha(255);
        // Keep the horizontal rules inside narrow margins, clear of the text.
        strip.set(0,0,art.getWidth(),32);dest.set(5,66,795,87);c.drawBitmap(art,strip,dest,brush);
        strip.set(0,32,art.getWidth(),h-18);dest.set(5,87,795,bottom-12);c.drawBitmap(art,strip,dest,brush);
        strip.set(0,h-18,art.getWidth(),h);dest.set(5,bottom-12,795,bottom);c.drawBitmap(art,strip,dest,brush);
    }
    static final String[] names={"景天","雪见","龙葵","紫萱","长卿","花楹"};
    static final String[] gear={"武器","冠帽","衣饰","鞋履","佩饰一","佩饰二"};
    static final String[] categories={"全部","药品","装备","其他"};
    static final int EXPLORATION_SKIN=434;
    final Exploration exploration=new Exploration(this);
    final Game game;
    final SharedPreferences prefs;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Imprint imprint;
    final ArrayList<Runnable> tasks=new ArrayList<>();
    final ArrayList<RectF> hits=new ArrayList<>();
    final ArrayList<String[]> party=new ArrayList<>(),items=new ArrayList<>(),markers=new ArrayList<>(),
        enemies=new ArrayList<>(),favors=new ArrayList<>();
    final String[][] equipment=new String[5][6];
    final ScaleGestureDetector pinch;
    String place="",room="",message="",delta="",prompt="";
    String waiting="正在连接游戏";
    Runnable confirm;
    long until;
    boolean combat,automatic,canAct,dragging,pinching;
    boolean mazeSaving,exploreHelp;
    int state=-1,money,selected=0,actor=0,slot=-1,category=0,offset=0,menu=0,flags,prefsBits;
    int mw,mh,x,y,yaw,layer;
    float scale,ox,oy,zoom=1,dx,dy,rx,ry,downX,downY,unit,cx,cy;
    Bitmap terrain;
    boolean cameraUp;
    int heading=-1;
    float rotation;
    long mapTime;
    final Matrix mapTurn=new Matrix();
    final float[] markerXY=new float[2],playerXY=new float[2];
    void changeMapDirection(){
        cameraUp=!cameraUp;mapTime=0;
        prefs.edit().putBoolean("cameraUp",cameraUp).apply();
    }
    final HashSet<String> events=new HashSet<>();
    final ArrayList<String[]> chapters=new ArrayList<>();
    final DialogueHints dialogue=new DialogueHints();
    boolean dialogueActive;
    String[] hint;
    int ticket,shownTicket,downTicket,waitingTicket,sentTicket,failedTicket,remainMs,pressed=-1;
    long ignoreUntil;
    boolean showEffects(){return (prefsBits&4)!=0&&DialogueHints.effects(hint);}
    boolean touchChoices(){return (prefsBits&32)!=0;}
    boolean timedChoice(){return hint[1].equals("T")||hint[1].equals("W");}
    void answer(int token,int j){
        if(hint==null||ticket!=token||!touchChoices()||sentTicket==token)return;
        if(timedChoice()&&j==1){
            waitingTicket=waitingTicket==token?0:token;
            invalidate();return;
        }
        if(waitingTicket==token)return;
        int count=timedChoice()?0:(hint.length-2)/2;
        if(!game.pending.compareAndSet(null,new int[]{9,token,j,count})){
            failedTicket=token;invalidate();return;
        }
        failedTicket=0;sentTicket=token;pressed=j;
        ignoreUntil=SystemClock.uptimeMillis()+330;
        invalidate();
    }
    String area="";
    int chapter=-1,catalogPage,story;
    boolean localOnly;
    void loadTable(String filename,boolean guide){
        try(java.io.BufferedReader src=new java.io.BufferedReader(new java.io.InputStreamReader(
                game.getAssets().open("duoskin/"+filename+".tsv"),"UTF-8"))){
            String line;
            while((line=src.readLine())!=null){
                String[] cols=line.split("\t",-1);
                if(filename.equals("choices")||filename.equals("dialogue"))dialogue.add(cols);
                else if(guide&&cols.length==6)chapters.add(cols);
                else if(!guide)events.add(line);
            }
        }catch(java.io.IOException err){alert("未能加载 "+filename);}
    }
    final ArrayList<Point> trail=new ArrayList<>();
    long downAt;
    int page(){return game.request;}
    final MiniPanel mini;
    final Companion extra;
    Panel(Context ctx,Game g){
        super(ctx);game=g;mini=new MiniPanel(this);extra=new Companion(this);prefs=g.getSharedPreferences("duo",0);
        loadTable("events",false);loadTable("guide",true);loadTable("choices",false);loadTable("dialogue",false);
        paint.setTypeface(Typeface.createFromAsset(g.getAssets(),"duoskin/kai.ttf"));
        imprint=new Imprint(paint.getTypeface());
        cameraUp=prefs.getBoolean("cameraUp",false);
        prefsBits=prefs.getInt("storyView4",prefs.getInt("storyView",1|16)&25 | 2 | 4);
        if(prefs.getBoolean("touchChoices",true))prefsBits|=32;
        flags=(prefs.getInt("optional",0)&128)|(prefs.getInt("mapLoot",0)&0xc000);
        game.flags=flags;setBackgroundColor(BG);
        pinch=new ScaleGestureDetector(ctx,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector detector){
                if(!extra.mapReady())return false;
                float before=zoom;zoom=Math.min(8,Math.max(1,zoom*detector.getScaleFactor()));
                float ratio=zoom/before;
                dx=dx*ratio+(1-ratio)*((detector.getFocusX()-ox)/scale-400);
                dy=dy*ratio+(1-ratio)*((detector.getFocusY()-oy)/scale-291);
                if(zoom==1){dx=dy=0;}
                pinching=true;invalidate();return true;
            }
        });
        game.pending.set(new int[]{-1,0,0,0});
    }
    static int i(String[] r,int k){return Integer.parseInt(r[k]);}
    void alert(String s){message=s;until=SystemClock.uptimeMillis()+2800;postInvalidateDelayed(2850);invalidate();}
    void cmd(int op,int id,int who,int where){
        if(!game.pending.compareAndSet(null,new int[]{op,id,who,where}))alert("正在同步，请稍候");
    }
    void update(String text){
        if(mini.accept(text)){extra.reset();return;}
        if(text==null||text.isEmpty())return;
        extra.begin();
        dialogueActive=false;dialogue.special=null;
        hint=null;ticket=0;party.clear();items.clear();favors.clear();enemies.clear();
        for(String[] a:equipment)Arrays.fill(a,null);
        boolean mapped=false;int old=state;
        for(String line:text.split("\n")){
            String[] r=line.split("\t",-1);
            if(r[0].startsWith("X")){extra.record(r);continue;}
            switch(r[0]){
                case "W":waiting=r[1];state=-1;canAct=false;combat=false;break;
                case "R":alert(r[1]);break;
                case "S":state=i(r,1);money=i(r,2);canAct=i(r,3)>0;combat=i(r,4)>0;break;
                case "Y":mazeSaving=i(r,1)>0;break;
                case "L":area=r[1].toLowerCase(Locale.ROOT);break;
                case "M":
                    mapped=true;
                    area=r[1].split("\\.")[0].toLowerCase(Locale.ROOT);
                    if(!room.equals(r[1])||mw!=i(r,3)||mh!=i(r,4)){
                        room=r[1];mapTime=0;trail.clear();terrain=null;markers.clear();exploration.loot.clear();zoom=1;dx=dy=0;
                    }
                    place=r[2];mw=i(r,3);mh=i(r,4);x=i(r,5);y=i(r,6);yaw=i(r,7);layer=i(r,8);heading=r.length>9?i(r,9):-1;
                    if(trail.isEmpty()||!trail.get(trail.size()-1).equals(x,y))trail.add(new Point(x,y));
                    if(trail.size()>4000)trail.remove(0);
                    break;
                case "G":
                    int[] pixels=new int[mw*mh];
                    for(int j=0;j<pixels.length;j++){
                        int bits=Character.digit(r[1].charAt(j/4),16);
                        if((bits&(1<<(j%4)))!=0)pixels[j]=0xe3215b56;
                    }
                    for(int j=0;j<pixels.length;j++){
                        if(pixels[j]!=0 && (j<mw||j>=pixels.length-mw||j%mw==0||j%mw==mw-1||
                            pixels[j-1]==0||pixels[j+1]==0||pixels[j-mw]==0||pixels[j+mw]==0))
                            pixels[j]=0xff0a3b40;
                    }
                    terrain=Bitmap.createBitmap(pixels,mw,mh,Bitmap.Config.ARGB_8888);break;
                case "J":failedTicket=i(r,1);sentTicket=0;break;
                case "DH":
                    dialogueActive=true;
                    dialogue.event(r,(prefsBits&4)!=0);
                    break;
                case "HJ":
                    dialogueActive=true;
                    dialogue.status="未识别 "+r[1]+" · "+r[2];
                    break;
                case "H":
                    dialogueActive=true;
                    hint=dialogue.resolve(r,prefsBits);
                    if(hint!=null){ticket=i(r,5);remainMs=i(r,6);}
                    break;
                case "O":story=i(r,1);markers.clear();exploration.loot.clear();break;
                case "LO":case "AL":case "AC":case "AR":exploration.record(r);break;
                case "T":
                    boolean main=events.contains(area+"."+r[1]+"."+story);
                    if(main)r[5]="";
                    if(main||!r[5].isEmpty()){
                        boolean seen=false;
                        for(int j=0;j<markers.size();j++){
                            String[] m=markers.get(j);
                            // One side quest may have many adjacent trigger rectangles.
                            if(!main&&m[1].equals(r[1])&&!m[5].isEmpty()){
                                if(Math.hypot(i(r,2)-x,i(r,3)-y)<Math.hypot(i(m,2)-x,i(m,3)-y))markers.set(j,r);
                                seen=true;break;
                            }
                            if(m[2].equals(r[2])&&m[3].equals(r[3])){
                                if(main)markers.set(j,r);
                                seen=true;break;
                            }
                        }
                        if(!seen)markers.add(r);
                    }break;
                case "P":party.add(r);break;
                case "E":equipment[i(r,1)][i(r,2)]=r[3];break;
                case "I":items.add(r);break;
                case "F":favors.add(r);break;
                case "A":automatic=i(r,1)==1;break;
                case "B":enemies.add(r);break;
                case "D":delta="武 "+signed(i(r,1))+"   防 "+signed(i(r,2))+"   速 "+signed(i(r,3))+"   运 "+signed(i(r,4));break;
            }
        }
        if(old!=state){confirm=null;selected=0;delta="";if(state!=1)canAct=false;}
        if(page()==0&&!mapped){place="";}
        if(state!=1)area="";
        if(!party.isEmpty()&&member()==null&&!(actor==-1&&page()==1&&selected>0&&slot<0))actor=i(party.get(0),1);
        extra.finish();invalidate();
    }
    String signed(int n){return n>0?"+"+n:""+n;}
    String[] member(){for(String[] a:party)if(i(a,1)==actor)return a;return null;}
    void page(int p){exploreHelp=false;extra.reset();if(p!=page()){items.clear();offset=0;}game.request=p;selected=0;menu=0;delta="";confirm=null;invalidate();}
    void rect(Canvas c,float x,float y,float w,float h,int color){
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);c.drawRect(x,y,x+w,y+h,paint);
    }
    void tablet(Canvas c,int x,int y,int w,int h,boolean on,int pattern){
        float l=x+2,r=x+w-2,t=y+2,b=y+h-2,k=Math.min(11,h*.16f);
        frame.rewind();frame.moveTo(l+k,t);frame.lineTo(r-k,t);frame.lineTo(r,t+k);
        frame.lineTo(r,b-k);frame.lineTo(r-k,b);frame.lineTo(l+k,b);
        frame.lineTo(l,b-k);frame.lineTo(l,t+k);frame.close();
        c.save();c.clipPath(frame);rect(c,x,y,w,h,on?LIGHT:BG);
        sprite(c,pattern,x,y,w,h,on?164:67);
        if(on)rect(c,x,y,w,h,0x66fff2bc);
        c.restore();
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(on?2:1.25f);
        paint.setColor(on?GOLD:0xff559d96);c.drawPath(frame,paint);
        if(on){
            paint.setColor(0xaa345e4e);paint.setStrokeWidth(1);
            c.drawLine(l+k,t+3,r-k,t+3,paint);c.drawLine(l+k,b-3,r-k,b-3,paint);
        }
    }
    void label(Canvas c,String s,float x,float y,float size,int color,boolean center){
        paint.setTextSize(size);paint.setColor(color);paint.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
        if(Color.red(color)+Color.green(color)+Color.blue(color)>440)paint.setShadowLayer(2,1,1.4f,0xff001619);
        paint.setStyle(Paint.Style.FILL);c.drawText(s,x,y+size*.34f,paint);paint.clearShadowLayer();
    }
    String clip(String s,int n){return s.length()>n?s.substring(0,n-1)+"…":s;}
    void button(Canvas c,String s,int x,int y,int w,int h,boolean on,Runnable job){
        tablet(c,x,y,w,h,on,434);
        label(c,s,x+w*.5f,y+h*.5f,Math.min(26,(w-16f)/Math.max(1,s.length())),on?0xff163a35:INK,true);
        hit(x,y,w,h,job);
    }
    void person(Canvas c,int id,int x,int y,int w,int h,Runnable job){
        boolean on=id==actor;
        tablet(c,x,y,w,h,on,436);
        if(id<faces.length)sprite(c,faces[id],x+8,y+(h-45)*.5f,43,45,255);
        label(c,names[id],x+w*.5f+19,y+h*.5f,24,on?0xff153e36:INK,true);
        hit(x,y,w,h,job);
    }
    void navigation(Canvas c){
        sprite(c,440,0,522,256,78,255);sprite(c,441,256,522,288,78,255);
        c.save();c.translate(800,0);c.scale(-1,1);sprite(c,440,0,522,256,78,255);c.restore();
        rect(c,0,529,800,64,0x73002027);
        for(int j=0;j<4;j++){
            final int p=j;int x=12+196*j;boolean on=page()==j||(page()==4&&j==3);
            if(j>0)rect(c,x-5,541,1.5f,40,0x907cbca7);
            if(on){rect(c,x+20,531,148,2,GOLD);rect(c,x+20,589,148,2,GOLD);}
            sprite(c,on?navGold[j]:navIdle[j],x-1,535,112,51,255);
            label(c,nav[j],x+132,560,29,on?GOLD:INK,true);
            hit(x,526,188,70,()->page(p));
        }
    }
    void hit(int x,int y,int w,int h,Runnable job){hits.add(new RectF(x,y,x+w,y+h));tasks.add(job);}
    void question(String s,Runnable act){prompt=s;confirm=act;invalidate();}
    protected void onDraw(Canvas c){
        super.onDraw(c);scale=Math.min(getWidth()/800f,getHeight()/600f);
        ox=(getWidth()-800*scale)/2;oy=(getHeight()-600*scale)/2;
        c.save();c.translate(ox,oy);c.scale(scale,scale);hits.clear();tasks.clear();
        sprite(c,278,0,0,800,600,255);
        rect(c,0,0,800,600,0x63001d25);
        if(mini.kind!=0){mini.draw(c);c.restore();return;}
        shownTicket=ticket;
        if(hint!=null&&!combat){
            showHint(c);c.restore();return;
        }
        boolean idle=!combat&&((page()==0&&place.isEmpty())||((page()==1||page()==4)&&state!=1)
            ||(page()==2&&(state!=1||member()==null)));
        if(!idle){
            rect(c,12,6,776,60,0x72001b24);
            if(page()!=0||combat)panelFrame(c);
        }
        if(extra.shop!=null&&!combat){extra.comparison(c);c.restore();return;}
        if(extra.historyOpen)extra.memories(c);
        else if(combat)fight(c);
        else if(page()==0)map(c);
        else if(page()==1||page()==4)bag(c);
        else if(page()==2)stats(c);
        else more(c);
        if(!combat)navigation(c);
        if(extra.selecting&&page()==0&&!combat)extra.leaders(c);
        if(confirm!=null){
            hits.clear();tasks.clear();c.drawColor(0xb0001012);sprite(c,228,76,168,648,274,255);
            label(c,prompt,400,241,24,GOLD,true);
            button(c,"取消",110,304,266,70,false,()->confirm=null);
            button(c,"确认",422,304,266,70,true,()->{Runnable f=confirm;confirm=null;f.run();});
        }
        if(SystemClock.uptimeMillis()<until){tablet(c,70,443,660,67,false,438);label(c,message,400,477,22,INK,true);}
        c.restore();
    }
    void showHint(Canvas c){
        rect(c,12,6,776,60,0x85001b24);
        panelFrame(c);
        boolean timed=timedChoice(),touch=touchChoices(),effects=showEffects();
        final int token=ticket;
        boolean locked=waitingTicket==token,sent=sentTicket==token;
        header(c,timed?"限时回应":"对话选择",timed?"剩余 "+((remainMs+999)/1000)+" 秒":
            touch?"轻触下屏作答  ·  手柄可用":"请在上屏作答");
        if(timed)rect(c,23,62,754f*remainMs/4000f,4,remainMs<1000?RED:GOLD);
        int n=(hint.length-2)/2;
        int pitch=Math.min(153,408/n),height=Math.min(114,pitch-8);
        String[] digits={"壹","贰","叁","肆","伍","陆"};
        for(int j=0;j<n;j++){
            final int choice=j;
            int y=293-pitch*n/2+j*pitch+(pitch-height)/2;
            boolean selected=(sent&&pressed==j)||(locked&&j==1);
            tablet(c,37,y,726,height,selected,j==1?436:434);
            String answer=hint[2+j*2],effect=hint[3+j*2];
            if(hint[0].equals("q11.1301.1545")&&j==1)effect=money<500?"无变化":"紫萱 +10";
            int mid=y+height/2;
            label(c,timed?(j==0?"应":"候"):digits[j],88,mid,n>4?25:32,GOLD,true);
            rect(c,127,y+13,1,height-26,0x9976b5a3);
            label(c,answer,155,effects?mid-22:mid,Math.min(26,545f/Math.max(1,answer.length())),locked&&j==0?QUIET:INK,false);
            if(effects)label(c,effect,155,mid+24,25,effect.equals("无变化")?QUIET:JADE,false);
            if(touch&&!sent&&(!locked||j==1)){
                label(c,selected?"✓":"›",722,mid,34,GOLD,true);
                hit(37,y,726,height,()->answer(token,choice));
            }
        }
        String foot=!touch?"在上屏选择  ·  下屏仅提示":sent?"正在回应…":
            locked?"等待计时结束  ·  再点「等到超时」可解除锁定":
            timed?"轻触及时回应  ·  选择等待可锁定下屏回应":"轻触整行即可确认";
        if(failedTicket==token)foot="未能提交，请用手柄或在上屏选择";
        label(c,foot,400,558,22,failedTicket==token?RED:INK,true);
    }
    void header(Canvas c,String title,String sub){
        label(c,title,57,35,29,GOLD,false);label(c,sub,562,35,22,INK,true);
    }
    boolean showImprint(){
        return confirm==null&&!extra.selecting&&SystemClock.uptimeMillis()>=until;
    }
    void idle(Canvas c){
        String msg=state<0?waiting:state==0?"主菜单  ·  等待读档或开始游戏":state==1?"正在读取场景":"剧情播放中";
        c.save();frame.rewind();frame.addCircle(390,301,214,Path.Direction.CW);c.clipPath(frame);
        sprite(c,245,175,85,430,432,255);
        sprite(c,277,214,138,350,130,255);c.restore();
        tablet(c,137,396,526,75,false,434);
        if(dialogue.special!=null&&(prefsBits&4)!=0)msg="本段剧情  ·  "+dialogue.special;
        label(c,msg,400,433,25,GOLD,true);
        if(state==0&&showImprint())imprint.draw(c,false);
    }
    float sx(float a){return cx+(a+.5f)*unit;}
    float sy(float a){return cy+(a+.5f)*unit;}
    String action(String[] point){
        if(!point[5].isEmpty())return "支线 · "+point[5]+"    "+point[4];
        if(area.equals("q01")){
            switch(i(point,1)){
                case 1901:return "调查架上的紫砂壶";
                case 1002:return "调查床铺";
                case 1003:return "与赵文昌交谈";
                case 1006:return "拾起木剑";
                case 1015:return "与龙葵交谈";
            }
        }
        return point[4].equals("交谈")?"与任务人物交谈":point[4].equals("走近")?"走近触发剧情":"调查任务物品";
    }
    void drawTask(Canvas c,String[] p){
        markerXY[0]=sx(i(p,2));markerXY[1]=sy(i(p,3));
        mapTurn.mapPoints(markerXY);
        float a=markerXY[0],b=markerXY[1];
        if(a<28||a>772||b<76||b>507)return;
        float u=Math.max(50,Math.min(750,a));
        float v=Math.max(98,Math.min(485,b-26));
        if(Math.hypot(u-playerXY[0],v-playerXY[1])<39)v=b<431?b+34:b-44;
        boolean side=!p[5].isEmpty();
        int rim=side?JADE:GOLD;
        paint.setColor(0xff603407);paint.setStrokeWidth(5);c.drawLine(u,v,a,b,paint);
        paint.setColor(rim);paint.setStrokeWidth(2.5f);c.drawLine(u,v,a,b,paint);
        paint.setStyle(Paint.Style.FILL);c.drawCircle(a,b,4,paint);
        paint.setColor(side?0xff006454:0xff853619);c.drawCircle(u,v,18,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(rim);c.drawCircle(u,v,18,paint);
        label(c,side?"支":"!",u,v-1,side?22:30,INK,true);
        hit((int)u-24,(int)v-24,48,48,()->alert(action(p)));
    }
    boolean visible(String[] m){return (prefsBits&(m[5].isEmpty()?1:2))!=0;}
    void map(Canvas c){
        if(place.isEmpty()){idle(c);return;}
        int main=0,side=0;
        for(String[] m:markers)if(visible(m)){if(m[5].isEmpty())main++;else side++;}
        label(c,clip(place,12),24,35,Math.min(27,272f/Math.max(1,place.length())),GOLD,false);
        String summary=(prefsBits&3)==0?"任务标记已关":main+side==0?"本层暂无任务标记":
            (main>0?"主线 "+main:"")+(main*side>0?"   ":"")+(side>0?"支线 "+side:"");
        if(extra.mask!=0&&canAct)extra.leaderButton(c);
        else label(c,summary,405,35,20,main>0?GOLD:side>0?JADE:QUIET,true);
        button(c,cameraUp?"跟随镜头":"固定朝向",530,8,145,55,cameraUp,this::changeMapDirection);
        button(c,"归位",684,8,101,55,false,()->{dx=dy=0;zoom=1;});
        sprite(c,372,-12,67,824,455,255);
        c.save();c.clipRect(28,76,772,507);
        rect(c,28,76,744,431,0x46fff0bd);
        float target=cameraUp&&heading>=0?180-heading*.1f:0;
        long now=SystemClock.uptimeMillis();
        float delta=(target-rotation+540)%360-180;
        if(!cameraUp||mapTime==0||now-mapTime>300||Math.abs(delta)<.3f)rotation=target;
        else{
            rotation+=delta*Math.min(1,(now-mapTime)/44f);
            if(rotation>180)rotation-=360;
            if(rotation<-180)rotation+=360;
            postInvalidateOnAnimation();
        }
        mapTime=now;
        mapTurn.setRotate(rotation,400+dx,291+dy);
        float cos=(float)Math.abs(Math.cos(Math.toRadians(rotation))),sin=(float)Math.abs(Math.sin(Math.toRadians(rotation)));
        float fit=Math.min(736f/(cos*mw+sin*mh),408f/(sin*mw+cos*mh));
        // Blend into a constant zoom scale so turning does not pump the close-up.
        float blend=Math.min(1,zoom-1);
        unit=zoom*(fit+blend*(Math.min(736f/mw,408f/mh)-fit));
        cx=400-(zoom>1&&((prefsBits&16)!=0)?x+.5f:mw*.5f)*unit+dx;
        cy=291-(zoom>1&&((prefsBits&16)!=0)?y+.5f:mh*.5f)*unit+dy;
        playerXY[0]=sx(x);playerXY[1]=sy(y);mapTurn.mapPoints(playerXY);
        if(showImprint()&&Imprint.fitsMap(cameraUp,zoom,dx,dy,cx+mw*unit,cy+mh*unit))
            imprint.draw(c,true);
        c.save();c.concat(mapTurn);
        if(terrain!=null)c.drawBitmap(terrain,null,new RectF(cx,cy,cx+mw*unit,cy+mh*unit),null);
        if((prefsBits&8)!=0){
            paint.setColor(0xffffcf7a);paint.setStrokeWidth(3.4f);paint.setStrokeCap(Paint.Cap.ROUND);
            Point last=null;
            for(Point p:trail){if(last!=null&&Math.abs(p.x-last.x)+Math.abs(p.y-last.y)<9)c.drawLine(sx(last.x),sy(last.y),sx(p.x),sy(p.y),paint);last=p;}
            paint.setStrokeCap(Paint.Cap.BUTT);
        }
        c.restore();
        exploration.drawLoot(c);
        extra.pins(c);
        for(String[] p:markers)if(visible(p))drawTask(c,p);
        c.save();c.translate(playerXY[0],playerXY[1]);c.rotate(180+yaw+rotation);
        Path arrow=new Path();arrow.moveTo(0,-17);arrow.lineTo(12,13);arrow.lineTo(0,8);arrow.lineTo(-12,13);arrow.close();
        paint.setColor(0xfffff0c5);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4);c.drawPath(arrow,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xffc43822);c.drawPath(arrow,paint);c.restore();c.restore();
    }
    int group(int type){return type==1?1:type>=7&&type<=11?2:3;}
    int slotFor(int type){return type==11?0:type==8?1:type==7?2:type==9?3:type==10?4:-1;}
    void bag(Canvas c){
        if(state!=1){idle(c);return;}
        String[] item=null;ArrayList<String[]> list=new ArrayList<>();
        for(String[] t:items){if(category==0||group(i(t,3))==category)list.add(t);if(i(t,1)==selected)item=t;}
        if(item!=null){detail(c,item);return;}
        header(c,page()==4?"增添物品":"行囊",page()==4?"先备份，每次最多 3 件":money+" 文");
        for(int j=0;j<4;j++){final int k=j;button(c,categories[j],16+j*194,70,186,56,category==j,()->{category=k;offset=selected=0;});}
        list.sort((a,b)->Integer.compare(i(a,1),i(b,1)));
        int pages=Math.max(1,(list.size()+9)/10);offset=Math.min(offset,pages-1);
        if(list.isEmpty())label(c,"暂无物品",400,293,24,QUIET,true);
        for(int n=0;n<10&&n+offset*10<list.size();n++){
            String[] t=list.get(n+offset*10);int a=16+388*(n%2),b=136+n/2*61;
            if(n%4<2)rect(c,a+3,b,374,55,0x33187877);
            rect(c,a+10,b+54,360,1,0x88579790);
            int kind=group(i(t,3));
            sprite(c,kind==1?526:kind==2?521:522,a-10,b+10,76,35,245);
            label(c,clip(t[4],10),a+59,b+27,22,INK,false);
            label(c,page()==4&&i(t,2)==0?"已满":"× "+t[2],a+328,b+27,21,GOLD,true);
            hit(a,b,380,55,()->{
                if(page()==4){
                    if(i(t,2)==0){alert("物品数量已达上限");return;}
                    question("备份后添加 "+clip(t[4],12)+" ×"+t[2]+"？",()->cmd(8,i(t,1),0,0));return;
                }
                selected=i(t,1);slot=slotFor(i(t,3));preview();
            });
        }
        button(c,"上一页",16,452,190,60,false,()->offset=Math.max(0,offset-1));
        label(c,(offset+1)+" / "+pages,400,479,22,QUIET,true);
        button(c,"下一页",594,452,190,60,false,()->offset=Math.min(pages-1,offset+1));
    }
    void preview(){delta="";if(slot>=0)cmd(-2,selected,actor,slot);}
    void detail(Canvas c,String[] item){
        label(c,item[4]+"  × "+item[2],26,34,28,GOLD,false);
        button(c,"返回",655,8,126,56,false,()->selected=0);
        String d=item[5].replaceAll("<[^>]*>","").replace("\\n"," ");
        for(int k=0;k<4&&k*30<d.length();k++)label(c,d.substring(k*30,Math.min(d.length(),k*30+30)),28,102+34*k,22,INK,false);
        int j=0;
        for(String[] a:party){int id=i(a,1);person(c,id,18+126*j++,252,120,62,()->{actor=id;preview();});}
        if(slot<0)button(c,"全队",650,252,128,62,actor==-1,()->actor=-1);
        if(slot>=4)button(c,gear[slot],18,338,160,60,false,()->{slot=9-slot;preview();});
        label(c,slot<0?"仅支持可在场景使用的物品":delta.isEmpty()?"请确认角色与装备部位":delta,440,368,22,QUIET,true);
        button(c,slot>=0?"换上"+gear[slot]:"使用物品",150,427,500,78,true,()->{
            if(!canAct){alert("当前不可操作");return;}
            final int chosen=selected,target=actor,s=slot;
            question((target<0?"全队":names[target])+"  ·  "+(s>=0?"装备":"使用")+" "+item[4]+"？",()->{
                cmd(s>=0?2:1,chosen,target,s);selected=0;
            });
        });
    }
    void bar(Canvas c,String s,int x,int y,int w,int a,int b,int color){
        label(c,s,x,y,21,INK,false);rect(c,x+35,y-6,w-35,12,0xff244549);
        if(b>0)rect(c,x+35,y-6,(w-35)*Math.min(1,Math.max(0,a/(float)b)),12,color);
        label(c,a+" / "+b,x+w+87,y,21,INK,true);
    }
    void stats(Canvas c){
        String[] a=member();if(state!=1||a==null){idle(c);return;}
        int j=0;for(String[] p:party){int id=i(p,1);person(c,id,10+j++*124,6,119,57,()->actor=id);}
        button(c,extra.spells?"人物":"仙术",639,6,148,57,extra.spells,()->{extra.spells=!extra.spells;extra.offset=0;extra.version++;});
        if(extra.spells){extra.spells(c);return;}
        if(actor<portraits.length)sprite(c,portraits[actor],28,91,178,401,255);
        label(c,a[2]+"   等级 "+a[3],235,118,28,GOLD,false);label(c,"经验  "+a[14],661,118,22,QUIET,true);
        bar(c,"精",235,170,204,i(a,4),i(a,5),RED);bar(c,"气",235,217,204,i(a,6),i(a,7),GOLD);
        bar(c,"神",235,264,204,i(a,8),i(a,9),JADE);
        label(c,"武 "+a[10]+"   防 "+a[11],677,186,22,INK,true);
        label(c,"速 "+a[12]+"   运 "+a[13],677,242,22,INK,true);
        for(j=0;j<6;j++){
            int x=224+j%2*277,y=304+j/2*64;
            rect(c,x,y,270,58,0x990e4249);rect(c,x,y,270,1,0x9962a7a0);
            label(c,gear[j],x+10,y+29,20,QUIET,false);
            String e=equipment[actor][j];
            label(c,e==null?"—":clip(e,8),x+87,y+29,22,INK,false);
        }
    }
    void toggle(Canvas c,int n,String text,boolean on,Runnable job){
        button(c,text+(on?"   开":"   关"),16+388*(n%2),84+n/2*83,377,72,on,job);
    }
    void flag(int bit){flags^=bit;game.flags=flags;prefs.edit().putInt("optional",flags&1920).apply();}
    void openBook(){
        menu=8;chapter=-1;catalogPage=0;localOnly=false;
    }
    void readChapter(int n){
        chapter=n;prefs.edit().putInt("chapter",n).apply();
    }
    void guide(Canvas c){
        int total=chapters.size(),last=prefs.getInt("chapter",-1);
        if(chapter>=0&&chapter<total){
            String[] rows=chapters.get(chapter);
            label(c,(chapter+1)+"  "+rows[1],45,36,27,GOLD,false);
            button(c,"目录",517,7,127,56,false,()->{if(!localOnly)catalogPage=chapter/8;chapter=-1;});
            button(c,"返回",651,7,130,56,false,()->menu=0);
            for(int j=0;j<4;j++){
                int y=132+81*j;
                sprite(c,522,19,y-19,83,38,245);
                String line=rows[2+j];
                label(c,line,100,y,Math.min(25,654f/line.length()),INK,false);
                if(j<3)rect(c,58,y+40,683,1,0x66599e92);
            }
            button(c,"上一节",23,444,189,62,false,()->readChapter(Math.max(0,chapter-1)));
            label(c,(chapter+1)+" / "+total+"    已记页",400,475,21,QUIET,true);
            button(c,"下一节",588,444,189,62,false,()->readChapter(Math.min(total-1,chapter+1)));
            return;
        }
        label(c,"攻略卷宗",48,35,28,GOLD,false);
        button(c,localOnly?"全部章节":"当前地点",220,7,177,56,localOnly,()->{
            if(!localOnly&&area.isEmpty()){alert("进入自由探索后，可按地点筛选");return;}
            localOnly=!localOnly;catalogPage=0;
        });
        button(c,last<0?"从头阅读":"续读 "+(last+1),416,7,186,56,false,()->{
            if(total>0)readChapter(last>=0&&last<total?last:0);
        });
        button(c,"返回",639,7,142,56,false,()->menu=0);
        ArrayList<Integer> entries=new ArrayList<>();
        for(int j=0;j<total;j++)if(!localOnly||(!area.isEmpty()&&Arrays.asList(chapters.get(j)[0].split(",")).contains(area)))entries.add(j);
        int pages=Math.max(1,(entries.size()+7)/8);
        catalogPage=Math.min(pages-1,catalogPage);
        if(entries.isEmpty())label(c,"此处暂无对应章节，可切回全部章节",400,235,23,QUIET,true);
        for(int j=0;j<8&&catalogPage*8+j<entries.size();j++){
            final int idx=entries.get(catalogPage*8+j);
            button(c,(idx+1)+"  "+chapters.get(idx)[1],23+j%2*383,95+j/2*83,371,74,idx==last,()->readChapter(idx));
        }
        button(c,"上页",23,441,159,63,false,()->catalogPage=Math.max(0,catalogPage-1));
        label(c,(localOnly?"地点索引":"主线与结局")+"   "+(catalogPage+1)+" / "+pages,400,473,22,QUIET,true);
        button(c,"下页",618,441,159,63,false,()->catalogPage=Math.min(pages-1,catalogPage+1));
    }
    void more(Canvas c){
        if(menu==Exploration.HISTORY){exploration.history(c);return;}
        if(menu==8){guide(c);return;}
        if(menu==0){
            label(c,"更多",55,36,29,GOLD,false);
            label(c,money+" 文",229,36,20,INK,true);extra.historyButton(c);
            button(c,"攻略卷宗",531,7,248,56,true,this::openBook);
            String[] labels={"探索辅助","逆天改命","快捷存档","上屏菜单","好感度","操作说明"};
            int[] icons={549,551,522,550,527,523};
            for(int k=0;k<6;k++){final int j=k;int x=23+384*(k%2),y=88+108*(k/2);
                tablet(c,x,y,370,96,false,new int[]{434,438,436}[k%3]);
                sprite(c,icons[k],x+24,y+20,123,56,255);
                label(c,labels[k],x+221,y+48,29,INK,true);
                hit(x,y,370,96,()->{
                if(j==2)question("在空白槽中保存当前进度？",()->cmd(3,0,0,0));
                else if(j==3)cmd(6,0,0,0);
                else if(j==4){flag(128);if((flags&128)!=0)menu=5;}
                else menu=j+1;
            });}
            if((flags&128)!=0)label(c,favorText(),400,496,20,QUIET,true);
            button(c,"自动存档历史",199,411,402,62,false,exploration::open);
            if((flags&128)==0&&showImprint())imprint.draw(c,false);
            return;
        }
        button(c,"返回",650,8,134,58,false,()->menu=0);
        if(menu==1){
            label(c,"探索辅助",24,36,28,GOLD,false);
            String[] t={"主线触发点","支线触发点","对话好感提示","放大后跟随","行走足迹","下屏对话选择"};
            for(int j=0;j<t.length;j++){final int bit=new int[]{1,2,4,16,8,32}[j];
                boolean on=(prefsBits&bit)!=0;
                button(c,t[j]+(on?"   开":"   关"),16+j%3*258,78+j/3*78,250,70,on,()->{
                    prefsBits^=bit;prefs.edit().putInt("storyView4",prefsBits&31).putBoolean("touchChoices",touchChoices()).apply();
                });
            }
            button(c,"迷宫随时存档   "+(mazeSaving?"开":"关"),16,234,377,70,mazeSaving,()->cmd(13,mazeSaving?0:1,0,0));
            button(c,"检查并脱困",407,234,377,70,false,()->cmd(14,0,0,0));
            button(c,"清除本层足迹",16,312,377,70,false,trail::clear);
            button(c,cameraUp?"地图 · 跟随镜头":"地图 · 固定朝向",407,312,377,70,cameraUp,this::changeMapDirection);
            exploration.option(c,16,Exploration.ITEMS,"地图 · 可拾取物");
            exploration.option(c,407,Exploration.CHESTS,"地图 · 宝箱");
            button(c,exploreHelp?"收起说明":"展开说明",16,458,210,54,exploreHelp,()->exploreHelp=!exploreHelp);
            label(c,"青色菱形为物品，金色箱子为宝箱",500,484,21,QUIET,true);
            if(exploreHelp){
                hits.clear();tasks.clear();c.drawColor(0xb0001012);
                tablet(c,55,91,690,370,false,EXPLORATION_SKIN);
                String[] lines={"上屏与手柄始终可用，关闭好感提示仍能下屏作答。",
                    "开启迷宫随时存档后，可在迷宫自由行动时保存。",
                    "检查并脱困仅在角色被困时移到附近可通行位置。",
                    "物品与宝箱只标记当前层，拾取或开箱后自动更新。"};
                for(int j=0;j<lines.length;j++)label(c,lines[j],400,153+j*53,22,INK,true);
                label(c,"最近提示  "+dialogue.status,400,344,18,JADE,true);
                button(c,"收起说明",254,365,292,66,true,()->exploreHelp=false);
            }
        }else if(menu==2){
            label(c,"逆天改命",24,36,26,GOLD,false);
            button(c,"增添物品",208,8,200,58,false,()->{category=offset=0;page(4);});
            String[] t={"战斗补精","战斗补气","战斗补神","敌方剩 1 精","驱敌与闪避","经验增益","下屏用药不减"};
            for(int j=0;j<t.length;j++){final int bit=1<<j;
                toggle(c,j,t[j],(flags&bit)!=0,()->flag(bit));}
            button(c,"移动速度   "+new String[]{"原速","1.5×","2×","3×"}[(flags>>12)&3],404,333,377,72,(flags&12288)!=0,
                ()->{flags=(flags&~12288)|((flags+4096)&12288);game.flags=flags;});
            button(c,"增加一万文",16,418,377,67,false,()->question("先存入空白槽，再增加一万文？",()->cmd(4,0,0,0)));
            button(c,"恢复全队",404,418,377,67,false,()->question("先存入空白槽，再恢复精气神？",()->cmd(5,0,0,0)));
            button(c,"倍率设置",425,8,200,58,false,()->menu=7);
            label(c,"标题画面轻点游戏标志 13 次可编辑存档",400,496,18,QUIET,true);
        }else if(menu==7){
            label(c,"战斗倍率",24,36,28,GOLD,false);
            for(int j=0;j<3;j++){
                int shift=16+2*j,n=j==2?3:4;
                label(c,new String[]{"经验奖励","金钱奖励","战斗速度"}[j],30,126+j*88,24,INK,false);
                for(int k=0;k<n;k++){
                    final int v=k;
                    button(c,j==2&&k==0?"跟随全局":(j==2?k+1:new int[]{1,2,5,10}[k])+"×",185+k*150,90+j*88,140,70,((flags>>shift)&3)==k,
                        ()->{flags=(flags&~(3<<shift))|(v<<shift);game.flags=flags;});
                }
            }
            toggle(c,6,"仙术熟练度 5×",(flags&0x400000)!=0,()->flag(0x400000));
            button(c,"恢复默认倍率",404,333,377,72,false,()->{flags&=0xffff;game.flags=flags;});
            label(c,"战斗速度不叠加，战斗结束后恢复全局速度。",400,462,22,QUIET,true);
        }else if(menu==5){
            label(c,"好感度",24,36,28,GOLD,false);
            label(c,favorText(),400,235,25,JADE,true);
            button(c,"隐藏好感度",202,365,396,78,false,()->{flag(128);menu=0;});
        }else{
            label(c,"操作说明",24,36,28,GOLD,false);
            String[] tips={"双指缩放，单指拖动，长按地图标记，轻点标记删除。","长按底栏保存下屏截图。","金色叹号为主线，青色「支」为支线。","自动过场、其他场景和未识别的任务不会标出。","更多中的攻略卷宗可按地点查阅，自动记住上次章节。","按 R3 切换上屏小地图，按 Select 打开菜单。","修改器可能影响体验，建议先保留独立存档。"};
            for(int j=0;j<tips.length;j++)label(c,tips[j],30,103+j*45,23,INK,false);
            rect(c,32,404,736,1,0x66ffde91);
            label(c,"仙剑三 · 双屏 v"+Start.VERSION+"    "+Imprint.NOTICE,400,435,21,GOLD,true);
            label(c,Imprint.ADDRESS,400,478,21,QUIET,true);
            if(showImprint())imprint.draw(c,false);
        }
    }
    String favorText(){String s="";for(String[] t:favors)s+=names[i(t,1)]+" "+t[2]+"   ";return s.isEmpty()?"进入自由探索后显示":s;}
    void fight(Canvas c){
        if(extra.fight(c))return;
        int j=0;for(String[] t:enemies){
            int y=86+j++*79;tablet(c,16,y,768,70,false,436);
            int id=i(t,1);
            if(id<faces.length)sprite(c,faces[id],28,y+10,48,50,255);
            label(c,names[id],84,y+35,23,GOLD,false);
            for(int k=0;k<3;k++){
                int a=i(t,2+k*2),b=i(t,3+k*2);int x=157+k*207;
                label(c,"精气神".substring(k,k+1)+" "+a+" / "+b,x+83,y+23,19,INK,true);
                rect(c,x,y+47,165,8,BG);
                if(b>0)rect(c,x,y+47,165*Math.min(1,a/(float)b),8,new int[]{RED,GOLD,JADE}[k]);
            }
        }
        button(c,automatic?"停止自动战斗":"开启自动战斗",18,502,370,78,automatic,()->cmd(7,automatic?0:1,0,0));
        button(c,"关闭战斗辅助",402,502,380,78,false,()->{flags&=~15;game.flags=flags;alert("已停止补给与敌方降精");});
    }
    void capture(){
        Bitmap b=Bitmap.createBitmap(1280,960,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        c.scale(1.6f/scale,1.6f/scale);c.translate(-ox,-oy);draw(c);
        new Thread(()->{
            try{
                java.io.File root=game.getExternalFilesDir(null);
                if(root==null)throw new java.io.IOException();
                java.io.File dir=new java.io.File(root,"DuoScreens");dir.mkdirs();
                try(java.io.OutputStream out=new java.io.FileOutputStream(new java.io.File(dir,"Duo-"+System.currentTimeMillis()+".png"))){
                    if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException();
                }
                post(()->alert("下屏截图已保存至 DuoScreens"));
            }catch(Exception ex){post(()->alert("截图保存失败，请检查空间"));}
            finally{b.recycle();}
        },"DuoScreen").start();
    }
    public boolean onTouchEvent(MotionEvent e){
        if(scale<=0)return true;
        if(mini.kind!=0)return mini.touch(e,(e.getX()-ox)/scale,(e.getY()-oy)/scale);
        pinch.onTouchEvent(e);float a=(e.getX()-ox)/scale,b=(e.getY()-oy)/scale;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                extra.down(a,b);
                downTicket=(ticket!=shownTicket||SystemClock.uptimeMillis()<ignoreUntil)?-1:ticket;
                pinching=dragging=false;downX=a;downY=b;rx=dx;ry=dy;downAt=e.getEventTime();break;
            case MotionEvent.ACTION_POINTER_DOWN:pinching=true;break;
            case MotionEvent.ACTION_MOVE:
                if(Math.hypot(a-downX,b-downY)>12)dragging=true;
                if(extra.mapReady()&&!pinching&&dragging&&downY>70&&downY<515){
                    dx=rx+a-downX;dy=ry+b-downY;invalidate();
                }break;
            case MotionEvent.ACTION_UP:
                if(pinching||dragging||downTicket!=ticket||shownTicket!=ticket)break;
                if(extra.pressed!=extra.version||extra.hold(e.getEventTime()-downAt))break;
                if(!combat&&confirm==null&&downY>=526&&b>=526&&e.getEventTime()-downAt>650){
                    capture();return true;
                }
                for(int j=hits.size()-1;j>=0;j--)if(hits.get(j).contains(a,b)&&hits.get(j).contains(downX,downY)){
                    tasks.get(j).run();invalidate();return true;
                }
                break;
        }return true;
    }
}
