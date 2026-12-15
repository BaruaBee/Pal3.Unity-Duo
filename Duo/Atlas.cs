using System;
using System.IO;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using System.Collections.Generic;

public static class DuoSprites {
    static int Color565(int c) => ((c>>11)*255/31<<16) | (((c>>5)&63)*255/63<<8) | ((c&31)*255/31);
    static int Blend(int x,int y) {
        int c=0;
        for(int i=0;i<=16;i+=8)c|=(2*((x>>i)&255)+((y>>i)&255))/3<<i;
        return c;
    }
    // GameBox menu atlases use uncompressed BGRA or DXT3, top-left TLI coordinates.
    static int[] Decode(string dir,int number) {
        var p=Path.Combine(dir,number.ToString());
        var pix=new int[1024*1024];
        if(File.Exists(p+".dds")){
            byte[] b=File.ReadAllBytes(p+".dds");
            if(BitConverter.ToUInt32(b,84)!=0x33545844)throw new InvalidDataException(p);
            var colors=new int[4];
            for(int y=0,k=128;y<1024;y+=4)for(int x=0;x<1024;x+=4,k+=16){
                colors[0]=Color565(BitConverter.ToUInt16(b,k+8));colors[1]=Color565(BitConverter.ToUInt16(b,k+10));
                colors[2]=Blend(colors[0],colors[1]);colors[3]=Blend(colors[1],colors[0]);
                for(int j=0;j<16;j++){
                    int a=(b[k+(j>>1)]>>((j&1)*4))&15;
                    int palette=(b[k+12+(j>>2)]>>((j&3)*2))&3;
                    pix[(1023-y-(j>>2))*1024+x+(j&3)]=a*17<<24|colors[palette];
                }
            }
        }else{
            byte[] b=File.ReadAllBytes(p+".tga");
            if(b[2]!=2||b[16]!=32)throw new InvalidDataException(p);
            for(int y=0;y<1024;y++)Buffer.BlockCopy(b,18+4096*((b[17]&32)==0?1023-y:y),pix,y*4096,4096);
        }
        return pix;
    }
    public static void Export(string dir,string destination,string[] requests) {
        Directory.CreateDirectory(destination);
        var tables=new Dictionary<int,int[]>();
        int id=0;
        var fields=new Dictionary<string,string>();
        foreach(string line in File.ReadLines(Path.Combine(dir,"ui_opt.tli"))){
            if(line.Trim()!="#End"){
                var kv=line.Split(new char[]{'\t',' '},2,StringSplitOptions.RemoveEmptyEntries);
                if(kv.Length==2)fields[kv[0]]=kv[1].Trim();continue;
            }
            int idx=id++;
            if(requests.Length>0 && Array.IndexOf(requests,idx.ToString())<0)continue;
            int lib=int.Parse(Path.GetFileNameWithoutExtension(fields["t_lib"]));
            if(!tables.ContainsKey(lib))tables[lib]=Decode(dir,lib);
            int x=int.Parse(fields["t_orix"]),y=int.Parse(fields["t_oriy"]),w=int.Parse(fields["t_w"]),h=int.Parse(fields["t_h"]);
            if(w<1||h<1||x<0||y<0||x+w>1024||y+h>1024)throw new InvalidDataException();
            using var img=new Bitmap(w,h,PixelFormat.Format32bppArgb);
            var a=img.LockBits(new Rectangle(0,0,w,h),ImageLockMode.WriteOnly,PixelFormat.Format32bppArgb);
            for(int j=0;j<h;j++)Marshal.Copy(tables[lib],(y+j)*1024+x,a.Scan0+a.Stride*j,w);
            img.UnlockBits(a);
            img.Save(Path.Combine(destination,idx+".png"),ImageFormat.Png);
        }
    }
}
