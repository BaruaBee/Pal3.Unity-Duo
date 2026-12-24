package duo;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.ArrayList;
import java.util.Locale;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.ZoneOffset;

// Shared between both editions. Map icons stay upright in camera-follow mode.
final class Exploration {
    static final int ITEMS=0x4000, CHESTS=0x8000, HISTORY=9;
    final Panel p;
    final ArrayList<String[]> loot=new ArrayList<>(),cards=new ArrayList<>();
    final float[] xy=new float[2];
    final Path diamond=new Path();
    boolean loaded;

    Exploration(Panel panel){p=panel;}
    void record(String[] r){
        switch(r[0]){
            case "LO":loot.add(r);break;
            case "AL":loaded=true;cards.clear();break;
            case "AC":
                int pos=0;
                while(pos<cards.size()&&Long.parseLong(cards.get(pos)[4])>=Long.parseLong(r[4]))pos++;
                cards.add(pos,r);break;
            case "AR":cards.clear();loot.clear();p.page(0);p.alert("正在恢复自动存档");break;
        }
    }
    void option(Canvas c,int x,int bit,String name){
        boolean on=(p.flags&bit)!=0;
        p.button(c,name+(on?"   开":"   关"),x,390,377,59,on,()->{
            p.flags^=bit;
            p.game.flags=p.flags;
            p.prefs.edit().putInt("mapLoot",p.flags&(ITEMS|CHESTS)).apply();
            loot.clear();
        });
    }
    void drawLoot(Canvas c){
        if((p.flags&(ITEMS|CHESTS))==0)return;
        Paint ink=p.paint;
        // Draw the chests last. Player, tasks and custom pins retain priority.
        for(int kind=1;kind<=2;kind++){
            if((p.flags&(kind==1?ITEMS:CHESTS))==0)continue;
            for(String[] r:loot){
                if(Panel.i(r,1)!=kind)continue;
                xy[0]=p.sx(Panel.i(r,2));xy[1]=p.sy(Panel.i(r,3));p.mapTurn.mapPoints(xy);
                float x=xy[0],y=xy[1];
                if(x<28||x>772||y<76||y>507)continue;
                float s=Math.min(1.25f,0.9f+p.zoom*.1f);
                c.save();c.translate(x,y);c.scale(s,s);
                ink.setStyle(Paint.Style.FILL);
                if(kind==1){
                    diamond.rewind();diamond.moveTo(0,-10);diamond.lineTo(8,0);
                    diamond.lineTo(0,10);diamond.lineTo(-8,0);diamond.close();
                    ink.setColor(0xff003b43);c.drawPath(diamond,ink);
                    c.scale(.65f,.7f);ink.setColor(0xff78ffea);c.drawPath(diamond,ink);
                    ink.setColor(0xffecffef);c.drawCircle(0,-1,2.5f,ink);
                }else{
                    ink.setColor(0xff512309);c.drawRoundRect(-12,-10,12,10,4,4,ink);
                    p.rect(c,-10,-8,20,6,0xffffce68);p.rect(c,-10,0,20,8,0xffef9034);
                    p.rect(c,-3,-4,6,8,0xff673513);p.rect(c,-1,-2,2,4,0xffffed97);
                }
                c.restore();
            }
        }
    }
    void open(){
        p.menu=HISTORY;
        loaded=false;cards.clear();
        p.cmd(15,0,0,0);
    }
    static String date(String[] card){
        long ms=Long.parseLong(card[4]);
        if(ms<=0)return "时间未知";
        return LocalDateTime.ofEpochSecond(ms/1000-62135596800L,0,ZoneOffset.UTC)
            .format(DateTimeFormatter.ofPattern("MM/dd HH:mm:ss",Locale.ROOT));
    }
    void history(Canvas c){
        p.label(c,"自动存档历史",25,36,27,Panel.GOLD,false);
        p.button(c,"刷新",501,8,135,58,false,this::open);
        p.button(c,"返回",650,8,134,58,false,()->p.menu=0);
        if(cards.isEmpty()){
            p.label(c,loaded?"暂无自动存档":"正在读取，可点刷新重试",400,249,30,Panel.INK,true);
            p.label(c,"游戏自动保存后，这里会显示最近五份记录",400,304,21,Panel.QUIET,true);
            return;
        }
        int y=84;
        for(String[] r:cards){
            int slot=Panel.i(r,1),ticket=Panel.i(r,2);
            boolean valid=ticket!=0,backup=Panel.i(r,5)!=0;
            String place=valid?(r[3].isEmpty()?"未知地点":p.clip(r[3],10)):"存档不可用";
            p.tablet(c,22,y,756,72,false,Panel.EXPLORATION_SKIN);
            p.label(c,date(r),42,y+36,22,Panel.QUIET,false);
            p.label(c,place,350,y+36,23,valid?Panel.INK:Panel.QUIET,true);
            if(valid){
                p.label(c,backup?"备份":r[6]+" 文",567,y+36,19,Panel.QUIET,true);
                p.label(c,"读取",707,y+36,24,Panel.GOLD,true);
                p.hit(22,y,756,72,()->{
                    if(!p.canAct&&p.state!=0){p.alert("请在主菜单或自由行动时读取");return;}
                    p.question("读取 "+date(r)+"？未保存进度将丢失",()->p.cmd(16,slot,ticket,0));
                });
            }
            y+=80;
        }
        p.label(c,"按时间从新到旧排列，读取前请先保存当前进度",400,499,19,Panel.QUIET,true);
    }
}
