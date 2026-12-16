package duo;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

// One receipt per installation. The same APK id can switch between Steam and Cube.
final class InstalledData {
    interface Source { InputStream open(String name) throws IOException; }
    interface Progress { void show(int percent); }

    private static String copyDigest(InputStream in, OutputStream out, byte[] buffer,
                                     long done, long total, Progress progress) throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        int last=-1;
        for(int n;(n=in.read(buffer))!=-1;){
            hash.update(buffer,0,n);
            if(out!=null){
                out.write(buffer,0,n);
                done+=n;
                int pct=(int)(done*100/Math.max(1L,total));
                if(pct!=last){last=pct;progress.show(pct);}
            }
        }
        return String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,hash.digest()));
    }

    static void prepare(File root, File receipt, Source source, Progress progress) throws Exception {
        byte[] buffer=new byte[512*1024];
        ArrayList<String[]> todo=new ArrayList<>();
        long total=0;
        String id;
        try(InputStream in=source.open("files.tsv")){
            id=copyDigest(in,null,buffer,0,0,null);
        }
        boolean same=receipt.isFile() && receipt.length()==64 &&
            id.equals(new String(Files.readAllBytes(receipt.toPath()),"UTF-8"));
        String prefix=root.getCanonicalPath()+File.separator;
        try(BufferedReader in=new BufferedReader(new InputStreamReader(source.open("files.tsv"),"UTF-8"))){
            for(String s;(s=in.readLine())!=null;){
                String[] p=s.split("\t");
                File f=new File(root,p[0]);
                if(!f.getCanonicalPath().startsWith(prefix))throw new IOException("资源路径错误");
                long size=Long.parseLong(p[1]);
                if(f.isFile()&&f.length()==size){
                    if(same)continue;
                    try(InputStream local=new FileInputStream(f)){
                        if(copyDigest(local,null,buffer,0,0,null).equals(p[2]))continue;
                    }
                }
                todo.add(p);
                total+=size;
            }
        }
        if(same&&todo.isEmpty())return;
        if(root.getParentFile().getUsableSpace()<total+134217728L)
            throw new IOException("请为解包预留 "+(total/1048576+129)+" MB 空间");
        // An interrupted update must not leave a valid receipt for either edition.
        Files.deleteIfExists(receipt.toPath());
        long done=0;
        for(String[] p:todo){
            File f=new File(root,p[0]);
            Files.createDirectories(f.getParentFile().toPath());
            Path tmp=new File(f.getPath()+".part").toPath();
            try{
                Files.deleteIfExists(tmp);
                String digest;
                try(InputStream src=source.open("duodata/"+p[0]);
                    OutputStream out=Files.newOutputStream(tmp,StandardOpenOption.CREATE_NEW)){
                    digest=copyDigest(src,out,buffer,done,total,progress);
                }
                if(!digest.equals(p[2])||Files.size(tmp)!=Long.parseLong(p[1]))
                    throw new IOException("校验失败 "+p[0]);
                Files.move(tmp,f.toPath(),StandardCopyOption.REPLACE_EXISTING);
                done+=Long.parseLong(p[1]);
            }finally{Files.deleteIfExists(tmp);}
        }
        Files.write(receipt.toPath(),id.getBytes("UTF-8"));
    }
}
