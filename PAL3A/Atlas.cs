using System;
using System.IO;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using System.Collections.Generic;

public static class DuoSprites {
    // Steam PAL3A stores top-left rectangles in UIArtist and BGRA TGA libraries.
    static Bitmap Extract(string file,int x,int y,int width,int height) {
        var raw=File.ReadAllBytes(file);
        int w=BitConverter.ToUInt16(raw,12),h=BitConverter.ToUInt16(raw,14);
        if(raw[2]!=2 || raw[16]!=32 || x<0 || y<0 || x+width>w || y+height>h)
            throw new InvalidDataException(file);
        var img=new Bitmap(width,height,PixelFormat.Format32bppArgb);
        var dst=img.LockBits(new Rectangle(0,0,width,height),ImageLockMode.WriteOnly,img.PixelFormat);
        for(int j=0;j<height;j++){
            int row=(raw[17]&32)==0?h-1-y-j:y+j;
            Marshal.Copy(raw,18+raw[0]+4*(row*w+x),dst.Scan0+j*dst.Stride,width*4);
        }
        img.UnlockBits(dst);
        return img;
    }
    public static void Export(string dir,string destination,string[] requests) {
        Directory.CreateDirectory(destination);
        var rows=File.ReadAllLines(Path.Combine(dir,"uiartist.plug"));
        string[] symbols={"de","jing","nai","wei","xie","you","yue"};
        foreach(var id in requests){
            int key=int.Parse(id),p=12*key;
            int Num(int i)=>int.Parse(rows[p+i]);
            using var img=key>=700?Extract(Path.Combine(dir,"xz_"+symbols[key-700]+"0.tga"),0,0,128,128):
                Extract(Path.Combine(dir,Path.GetFileName(rows[p+9].Trim())),Num(3),Num(4),Num(5),Num(6));
            img.Save(Path.Combine(destination,id+".png"),ImageFormat.Png);
        }
    }
}
