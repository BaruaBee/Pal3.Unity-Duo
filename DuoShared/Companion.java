package duo;

import android.graphics.*;
import java.util.*;
import static duo.Panel.*;

// One page at a time. Match coordinates to the map actually drawn, including
// its zoom, pan and camera matrix. Only pins and display choices go to disk.
final class Companion {
    final Panel p;
    final ArrayList<String[]> skills=new ArrayList<>(),drops=new ArrayList<>(),combos=new ArrayList<>(),gearRows=new ArrayList<>();
    final ArrayList<String> history;
    final ArrayList<Point> pins=new ArrayList<>();
    String lastLine="",line="",pinRoom="",downRoom="";
    String[] shop;
    int tradeSlot,shopId,leader,mask,scene,tab,offset,skillActor=-1,version,pressed=-1;
    boolean selecting,spells,historyOpen;
    final Matrix inverse=new Matrix();
    final float[] pen=new float[2];
    int pinX=-1,pinY=-1;
    Companion(Panel panel){p=panel;history=p.game.dialogueHistory;}
    void reset(){
        tab=offset=0;spells=historyOpen=selecting=false;version++;
    }
    void begin(){
        line="";shop=null;mask=0;
        skills.clear();drops.clear();combos.clear();gearRows.clear();
    }
    void record(String[] a){
        switch(a[0]){
            case "XL":leader=i(a,1);mask=i(a,2);scene=i(a,3);break;
            case "XS":skills.add(a);break;
            case "XC":drops.add(a);break;
            case "XJ":combos.add(a);break;
            case "XH":line=a[1];break;
            case "XT":shop=a;break;
            case "XD":gearRows.add(a);break;
        }
    }
    boolean inFight;
    void finish(){
        if(!line.equals(lastLine)){
            if(!lastLine.isEmpty()){
                String clean=lastLine.replaceAll("<[^>]{1,90}>","").replaceAll("\\s+"," ").trim();
                if(!clean.isEmpty()){
                    history.add(0,clean);
                    if(history.size()>60)history.remove(60);

                }
            }
            lastLine=line;
        }
        int next=shop==null?0:i(shop,3);
        if(inFight!=p.combat||next!=shopId){
            inFight=p.combat;shopId=next;tradeSlot=4;p.confirm=null;reset();
        }
        if(selecting&&(mask==0||p.page()!=0||p.hint!=null||p.place.isEmpty()||!p.canAct))reset();
        if(p.state!=1||p.page()!=2)spells=false;
        if(p.hint!=null)historyOpen=false;
        if(!pinRoom.equals(p.room)){
            version++;selecting=false;
            pins.clear();pinRoom=p.room;
            String raw=p.prefs.getString("marks:"+pinRoom,"");
            for(String pair:raw.split(";")){
                String[] a=pair.split(",");
                if(a.length==2)try{pins.add(new Point(i(a,0),i(a,1)));}catch(NumberFormatException ignored){}
            }
        }
        if(p.combat){
            Collections.sort(combos,(a,b)->Integer.compare(rank(a),rank(b)));
        }
    }
    int rank(String[] a){return i(a,7)>0?0:i(a,6)<0?1:2;}
    void savePins(){
        StringBuilder b=new StringBuilder();
        for(Point pin:pins)b.append(pin.x).append(',').append(pin.y).append(';');
        p.prefs.edit().putString("marks:"+pinRoom,b.toString()).apply();
    }
    boolean mapReady(){return !selecting&&!historyOpen&&!p.combat&&shop==null&&p.canAct&&p.page()==0&&
        p.hint==null&&p.confirm==null&&!p.place.isEmpty()&&p.unit>0;}
    void down(float x,float y){
        pressed=version;pinX=pinY=-1;
        if(!mapReady()||x<28||x>=772||y<76||y>=507||!p.mapTurn.invert(inverse))return;
        pen[0]=x;pen[1]=y;inverse.mapPoints(pen);
        pinX=(int)Math.floor((pen[0]-p.cx)/p.unit);
        pinY=(int)Math.floor((pen[1]-p.cy)/p.unit);
        downRoom=pinRoom;
    }
    boolean hold(long ms){
        if(ms<600||!mapReady()||!pinRoom.equals(downRoom)||pinX<0||pinY<0||pinX>=p.mw||pinY>=p.mh)return false;
        Point pt=new Point(pinX,pinY);
        if(pins.contains(pt)){p.alert("此处已有标记");return true;}
        if(pins.size()>=24){p.alert("本层已有 24 处标记，点旧标记可删除");return true;}
        pins.add(pt);savePins();p.alert("已标记 · 点击标记可移除");return true;
    }
    void pins(Canvas c){
        for(Point pt:pins){
            pen[0]=p.sx(pt.x);pen[1]=p.sy(pt.y);p.mapTurn.mapPoints(pen);
            int x=Math.round(pen[0]),y=Math.round(pen[1]);
            if(x<30||x>770||y<80||y>502)continue;
            p.paint.setStyle(Paint.Style.FILL);
            p.paint.setColor(0xff481e51);c.drawCircle(x,y,13,p.paint);
            p.label(c,"◆",x,y,18,0xffffceee,true);
            final String room=pinRoom;
            p.hit(x-18,y-18,36,36,()->p.question("移除此处标记？",()->{
                if(room.equals(pinRoom)){pins.remove(pt);savePins();}
            }));
        }
    }
    void leaderButton(Canvas c){
        p.button(c,"换领队 · "+names[leader],306,8,213,55,false,()->{selecting=true;version++;});
    }
    void leaders(Canvas c){
        p.hits.clear();p.tasks.clear();c.drawColor(0xbe001728);
        p.rect(c,75,116,650,365,0xf0073040);
        p.label(c,"更换领队",400,164,30,GOLD,true);
        int count=Integer.bitCount(mask),j=0;
        for(int id=0;id<5;id++)if((mask&(1<<id))!=0){
            int x=400-count*62+j++*124;
            final int chosen=id,old=leader,key=scene;
            p.sprite(c,faces[id],x+22,222,80,82,255);
            p.label(c,names[id],x+62,334,23,old==id?GOLD:INK,true);
            if(old==id)p.label(c,"领队",x+62,371,18,GOLD,true);
            p.hit(x+3,200,118,185,()->{
                if(chosen!=old)p.cmd(12,chosen,old,key);
                selecting=false;version++;
            });
        }
        p.button(c,"取消",295,400,210,59,false,()->{selecting=false;version++;});
    }
    void paging(Canvas c,int size,int per,int y){
        int count=Math.max(1,(size+per-1)/per);
        if(count<=1)return;
        p.button(c,"上一页",30,y,182,57,false,()->offset=Math.max(0,offset-per));
        p.label(c,(offset/per+1)+" / "+count,400,y+28,22,QUIET,true);
        p.button(c,"下一页",588,y,182,57,false,()->offset=Math.min((count-1)*per,offset+per));
    }
    void limit(int n,int per){offset=Math.min(offset,Math.max(0,(n-1)/per*per));}
    void historyButton(Canvas c){
        p.button(c,"对白回顾",339,8,178,55,false,()->{reset();historyOpen=true;});
    }
    void memories(Canvas c){
        p.rect(c,14,7,772,506,0xf0052738);
        p.label(c,"对白回顾",34,36,28,GOLD,false);
        p.label(c,"本次游戏 · 最近 60 段",405,36,20,QUIET,true);
        p.button(c,"返回",650,8,135,54,false,this::reset);
        if(history.isEmpty()){p.label(c,"已结束的对白会留在这里",400,267,24,QUIET,true);return;}
        ArrayList<String> lines=new ArrayList<>();
        p.paint.setTextSize(23);
        for(String s:history){
            int j=0;
            while(j<s.length()){
                int m=Math.max(1,p.paint.breakText(s,j,s.length(),true,675,null));
                lines.add((j==0?"◆ ":"   ")+s.substring(j,j+m));j+=m;
            }
        }
        limit(lines.size(),8);
        for(int j=0;j<8&&offset+j<lines.size();j++){
            String s=lines.get(offset+j);
            if(s.startsWith("◆"))p.label(c,"◆",46,107+j*42,13,GOLD,true);
            p.label(c,s.substring(s.startsWith("◆")?2:3),67,107+j*42,23,INK,false);
        }
        paging(c,lines.size(),8,442);
    }
    void spells(Canvas c){
        if(skillActor!=p.actor){skillActor=p.actor;offset=0;}
        ArrayList<String[]> mine=new ArrayList<>();
        for(String[] a:skills)if(i(a,1)==p.actor)mine.add(a);
        limit(mine.size(),5);
        p.label(c,"仙术",106,115,23,GOLD,true);
        p.label(c,"熟练等级",299,115,22,QUIET,true);
        p.label(c,"使用次数",473,115,22,QUIET,true);
        p.label(c,"下一等级",668,115,22,QUIET,true);
        if(mine.isEmpty())p.label(c,"当前角色尚无已习得的仙术",400,284,24,QUIET,true);
        for(int j=0;j<5&&j+offset<mine.size();j++){
            String[] a=mine.get(j+offset);int y=169+j*57;
            p.rect(c,28,y-27,744,1,0x66599e92);
            p.label(c,p.clip(a[2],7),106,y,23,INK,true);
            p.label(c,"Lv. "+a[3],299,y,23,GOLD,true);
            p.label(c,a[4]+" 次",473,y,22,INK,true);
            String hint=i(a,7)==0?"固定":i(a,5)==0?"已满级":"升至 "+a[5]+" 级差 "+a[6]+" 次";
            p.label(c,hint,668,y,20,JADE,true);
        }
        paging(c,mine.size(),5,444);
    }
    void comparison(Canvas c){
        int slot=i(shop,2)==4?tradeSlot:i(shop,2);
        p.rect(c,14,7,772,578,0xf0052738);
        p.label(c,"商店 · "+p.clip(shop[1],10),32,40,27,GOLD,false);
        p.label(c,"持有 "+shop[4]+" 件",647,40,22,QUIET,true);
        if(slot>=4)for(int j=4;j<6;j++){
            final int k=j;p.button(c,gear[j],215+(j-4)*195,82,179,51,slot==j,()->tradeSlot=k);
        }
        else p.label(c,"替换部位  ·  "+gear[slot],400,105,22,QUIET,true);
        String[] labels={"武","防","速","运"};
        p.label(c,"当前装备",193,167,22,QUIET,true);
        for(int j=0;j<4;j++)p.label(c,labels[j],395+j*103,167,23,QUIET,true);
        int n=0;
        for(String[] a:gearRows)if(i(a,2)==slot){
            int y=220+61*n++,id=i(a,1);
            p.rect(c,30,y-30,740,1,0x65599e92);
            p.label(c,names[id],43,y,21,GOLD,false);
            p.label(c,p.clip(a[3],9),143,y,21,INK,false);
            for(int j=0;j<4;j++){
                int v=i(a,4+j);
                p.label(c,v==0?"—":p.signed(v),395+j*103,y,23,v>0?JADE:v<0?RED:QUIET,true);
            }
        }
        if(n==0)p.label(c,"当前队伍无人可装备",400,321,24,QUIET,true);
        p.label(c,"仅显示可装备角色  ·  购买请在上屏确认",400,543,21,QUIET,true);
    }
    static final String[] states={"风毒","雷毒","水毒","火毒","土毒","武增","武降","防增","防降","运增","运降","速增","速降","麻痹","封","禁","眠","乱","狂","反","避","壁","隐","濒死","死亡","抗毒"};
    static final String[] stateKeys={"PoisonWind","PoisonThunder","PoisonWater","PoisonFire","PoisonEarth","AttackIncrease","AttackDecrease","DefenseIncrease","DefenseDecrease","LuckIncrease","LuckDecrease","SpeedIncrease","SpeedDecrease","Paralysis","Seal","Forbidden","Sleep","Chaos","Madness","Reflection","Evade","Barrier","Invisible","Dying","Death","PoisonResist"};
    String check(String[] a){
        if(i(a,6)>=0)return names[i(a,6)]+" 尚未出场";
        if(i(a,7)==1)return "成员、阵型和起手招式已满足";
        String why=a[4].replace("合击成员","").replace("。","");
        if(names[2].equals("龙葵"))why=why.replace("需要资源角色105发起合击","需由蓝衣龙葵发起").replace("需要资源角色106发起合击","需由红衣龙葵发起");
        String[] positions={"水","火","风","雷","土","中央"};
        String[] weapon={"无武器","长矛","剑","杖","刀","弓","刺","镰刀"};
        for(int j=0;j<positions.length;j++)why=why.replace("原版阵位"+(j+1),positions[j]+"位");
        for(int j=0;j<weapon.length;j++)why=why.replace("武器类型"+j,weapon[j]);
        for(int j=0;j<states.length;j++)why=why.replace(stateKeys[j],states[j]);
        int actor=i(a,5);
        return (actor>=0&&actor<5?names[actor]+" · ":"")+(why.isEmpty()?"条件待确认":why);
    }
    boolean fight(Canvas c){
        int ready=0;for(String[] a:combos)if(rank(a)==0)ready++;
        String[] t={"队伍","尸块"+(drops.isEmpty()?"":" · "+drops.size()),"合击"+(ready==0?"":" · "+ready)};
        for(int k=0;k<3;k++){
            final int page=k;
            p.button(c,t[k],23+255*k,7,242,55,tab==k,()->{tab=page;offset=0;version++;});
        }
        if(tab==0)return false;
        boolean loot=tab==1;
        ArrayList<String[]> rows=loot?drops:combos;
        limit(rows.size(),4);
        if(rows.isEmpty())p.label(c,loot?"本场没有可提示的尸块":"本场没有可读取的合击条件",400,270,24,QUIET,true);
        for(int j=0;j<4&&j+offset<rows.size();j++){
            String[] a=rows.get(j+offset);int y=107+j*100;
            p.rect(c,25,y-26,750,93,0x99052635);
            if(loot){
                int state=i(a,5);
                p.label(c,p.clip(a[1],10)+"  ·  "+p.clip(a[2],10),43,y,24,GOLD,false);
                p.label(c,"掉落率 "+a[4]+"%",670,y,21,QUIET,true);
                String hint=state==3?"已触发掉落":state==2?"已退场":state==1?"中央需留空":"中央已留空";
                p.label(c,"收尾 · "+a[3],44,y+40,22,INK,false);
                p.label(c,hint,644,y+40,21,state==1?RED:JADE,true);
            }else{
                p.label(c,p.clip(a[1],12),43,y,24,GOLD,false);
                p.label(c,names[i(a,2)]+" · "+a[3],548,y,21,INK,true);
                p.label(c,p.clip(check(a),30),44,y+40,21,rank(a)==0?JADE:QUIET,false);
            }
        }
        p.label(c,loot?"用指定招式击败敌人，阵型中央须留空":"实际发动还需满足行动与消耗条件",400,493,19,QUIET,true);
        paging(c,rows.size(),4,527);
        return true;
    }
}
