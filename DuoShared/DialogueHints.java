package duo;

import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

// One immutable index per panel. Only a full ordered match may recover a moved prompt.
final class DialogueHints {
    private final Map<String,String[]> choices=new HashMap<>();
    private final Map<String,String> timed=new HashMap<>(), story=new HashMap<>();
    String status="暂无对话记录";
    String special;

    void add(String[] row){
        if(row.length==3 && row[1].equals("story"))story.put(row[0],row[2]);
        else if(row.length==3 && row[1].equals("timer"))timed.put(row[0],row[2]);
        else if(row.length>=6 && row.length%2==0)choices.put(row[0],row);
    }
    static boolean effects(String[] h){
        return h[1].equals("C")||h[1].equals("T")||h[1].equals("F");
    }
    private static String key(String[] r){
        return r[1].toLowerCase(Locale.ROOT)+"."+r[2]+"."+r[3];
    }
    void event(String[] r,boolean enabled){
        String k=key(r);
        special=enabled?story.get(k):null;
        if(special!=null)status=k+" 剧情提示";
    }
    private static String clean(String text){
        return text.replace('　',' ').trim();
    }
    private static String kind(String[] h){
        switch(h[1]){
            case "T":case "W":return "T";
            case "E":case "F":return "F";
            default:return "C";
        }
    }
    private boolean same(String[] h,String[] r){
        if(r[7].equals("T"))return clean(r[8]).equals(timed.get(h[0]));
        for(int i=8;i<r.length;i++){
            String label=clean(r[i]),expected=clean(h[2+2*(i-8)]);
            if(!label.equals(expected)){
                // Some PAL3A originals have a digit without a period.
                if(!r[7].equals("C")||!label.equals((i-7)+expected))return false;
            }
        }
        return true;
    }
    // H, region, script, position, visible count, ticket, ms, kind, [live labels...]
    String[] resolve(String[] r,int bits){
        String k=key(r),type=r[7];
        int count=Integer.parseInt(r[4]);
        if(!(type.equals("T")?count==0:type.equals("F")?count==2:type.equals("C")&&count>=2&&count<=10)){
            status=k+" 数量不符";
            return null;
        }
        int n=type.equals("T")?1:count;
        if(r.length!=8&&r.length!=8+n){status=k+" 内容不全";return null;}
        boolean live=r.length==8+n;
        if(live)for(int i=8;i<r.length;i++)if(clean(r[i]).isEmpty())live=false;
        String[] h=choices.get(k);
        String reason="精确";
        if(h!=null && (!type.equals(kind(h)) || (!type.equals("T")&&h.length!=2+2*count))){
            h=null;reason="类型或数量不符";
        }
        if(h!=null && live && !same(h,r)){h=null;reason="内容不符";}
        if(h==null && live){
            String prefix=k.substring(0,k.lastIndexOf('.')+1);
            for(String[] candidate:choices.values()){
                if(!type.equals(kind(candidate)))continue;
                if(!type.equals("T") && candidate.length!=2+2*count)continue;
                // Short timed lines and symbol pairs recur across scripts.
                if(!type.equals("C")&&!candidate[0].startsWith(prefix))continue;
                if(!same(candidate,r))continue;
                if(h!=null){status=k+" 多组匹配";return null;}
                h=candidate;
            }
            if(h!=null)reason=type.equals("F")?"表情匹配":"文字匹配";
        }
        if(h==null){
            status=k+" "+(reason.equals("精确")?(live?"未匹配":"缺少内容"):reason);
            return null;
        }
        boolean preview=effects(h)&&(bits&4)!=0;
        status=k+" "+reason+(preview?" · 好感":effects(h)?" · 提示关":" · 无预览");
        return preview||(bits&32)!=0?h:null;
    }
}
