package duo;

import java.io.*;
import java.util.*;
import java.util.zip.*;

// Run against the generated APKs. No game assets are checked into the test.
public final class TestDialogueHints {
    static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
    }
    static List<String[]> read(ZipFile z,String file)throws Exception{
        List<String[]> rows=new ArrayList<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(
            z.getInputStream(z.getEntry("assets/duoskin/"+file+".tsv")),"UTF-8"))){
            for(String s;(s=in.readLine())!=null;)rows.add(s.split("\t",-1));
        }
        return rows;
    }
    static void test(ZipFile z)throws Exception{
        DialogueHints db=new DialogueHints();
        List<String[]> rows=read(z,"choices");
        Map<String,String> timed=new HashMap<>();
        Set<String> scripts=new HashSet<>();
        int preview=0,recovered=0,events=0;
        for(String[] h:rows)db.add(h);
        for(String[] h:read(z,"dialogue")){
            db.add(h);
            if(h[1].equals("timer")){timed.put(h[0],h[2]);continue;}
            String[] r=("DH."+h[0]).split("\\.");
            scripts.add(r[1]+"."+r[2]);events++;
            db.event(r,true);check(h[2].equals(db.special),h[0]);
            db.event(r,false);check(db.special==null,"disabled event");
            r[3]="0";db.event(r,true);check(db.special==null,"unknown event");
        }
        boolean original=rows.size()==108;
        check(scripts.size()==5 && events==(original?51:146),"branch coverage");
        for(String[] h:rows){
            String[] id=h[0].split("\\.");
            String kind="TW".contains(h[1])?"T":"FE".contains(h[1])?"F":"C";
            boolean timer=kind.equals("T"),effect="CTF".contains(h[1]);
            int count=timer?0:(h.length-2)/2;
            String[] r=Arrays.copyOf(new String[]{"H",id[0].toUpperCase(Locale.ROOT),id[1],id[2],
                String.valueOf(count),"12","3000",kind},8+(timer?1:count));
            if(timer)r[8]=timed.get(h[0]);
            else for(int i=0;i<count;i++)r[8+i]=h[2+i*2];
            check(db.resolve(r,36)==h,h[0]);
            check((db.resolve(r,4)==h)==effect,"preview only "+h[0]);
            check(db.resolve(r,32)==h&&db.resolve(r,0)==null,"switches "+h[0]);
            check(db.resolve(Arrays.copyOf(r,8),36)==h,"exact without labels "+h[0]);
            if(!effect)continue;
            preview++;
            String[] broken=r.clone();broken[8]="different";
            check(db.resolve(broken,36)==null,"contradicting labels "+h[0]);
            if(!timer){
                broken=r.clone();broken[8]=r[9];broken[9]=r[8];
                check(db.resolve(broken,36)!=h,"reordered "+h[0]);
            }
            r[3]=String.valueOf(Integer.parseInt(id[2])+1);
            check(db.resolve(r,36)==h,"moved "+h[0]);
            recovered++;
            check(db.resolve(Arrays.copyOf(r,8),36)==null,"absent live data "+h[0]);
            r[4]=String.valueOf(count+1);
            check(db.resolve(r,36)==null,"wrong count "+h[0]);
        }
        check(preview==(original?58:11),"preview coverage");
        for(String key:new String[]{"a01.123.5","a01.123.6"})
            db.add(new String[]{key,"C","A","X","B","Y"});
        check(db.resolve(new String[]{"H","a01","123","7","2","8","0","C","A","B"},36)==null,"ambiguous");
        System.out.println(rows.size()+" exact, "+recovered+"/"+preview+" moved previews, "+events+" story lines OK");
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=2)throw new IllegalArgumentException("PAL3.apk PAL3A.apk");
        for(String path:args)try(ZipFile z=new ZipFile(path)){test(z);}
    }
}
