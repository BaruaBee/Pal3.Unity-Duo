param([string]$GameFiles,[string]$Build)
$ErrorActionPreference='Stop'
$Build=[IO.Path]::GetFullPath($Build)
$dir=Join-Path $Build "atlas"
New-Item -Path $dir -ItemType Directory -Force | Out-Null
$src=Get-Content "$PSScriptRoot/../Assets/Scripts/Pal3.Core/DataReader/Cpk/Lzo/MiniLzo.cs" -Raw
if (!("DuoAtlas" -as [type])) {
Add-Type -CompilerOptions '/unsafe' -TypeDefinition ($src + @'
public static class DuoAtlas {
    public static void Read(string file,string folder,bool scene=false) {
        using var r=new System.IO.BinaryReader(System.IO.File.OpenRead(file));
        var f=r.BaseStream;
        if(r.ReadUInt32()!=441733970)throw new System.IO.InvalidDataException();
        f.Position=32;uint count=r.ReadUInt32();
        for(int i=0;i<count;i++){
            f.Position=128+28*i;
            uint crc=r.ReadUInt32(),flag=r.ReadUInt32(),parent=r.ReadUInt32(),start=r.ReadUInt32();
            int packed=r.ReadInt32(),length=r.ReadInt32(),extra=r.ReadInt32();
            if((flag & 19)!=1 || length>8388608)continue;
            f.Position=start+packed;
            string name=System.Text.Encoding.ASCII.GetString(r.ReadBytes(extra)).Split('\0')[0].ToLowerInvariant();
            if(scene){
                if(!System.Text.RegularExpressions.Regex.IsMatch(name,@"^[a-z0-9_-]+\.sce$"))continue;
            }else{
                if(!System.Text.RegularExpressions.Regex.IsMatch(name,@"^([1-9]|1[012])\.(tga|dds)$|^xz_(de|jing|nai|wei|xie|you|yue)0\.tga$|^uiartist\.plug$"))continue;
                if(char.IsDigit(name[0]) && parent!=0x16c8fce4)continue;
                if(length!=65580 && length!=2097196 && length!=4194348 && length!=1048704 && name!="uiartist.plug")continue;
            }
            f.Position=start;
            byte[] raw=r.ReadBytes(packed);
            if((flag&65536)==0){byte[] data=new byte[length];Pal3.Core.DataReader.Cpk.Lzo.MiniLzo.Decompress(raw,data);raw=data;}
            System.IO.File.WriteAllBytes(System.IO.Path.Combine(folder,name),raw);
        }
    }
}
'@)
}
[DuoAtlas]::Read((Join-Path $GameFiles "basedata/basedata.cpk"),$dir,$false)
$scenes=Join-Path $Build 'scenes/sce'
New-Item -Path $scenes -ItemType Directory -Force | Out-Null
[DuoAtlas]::Read((Join-Path $GameFiles 'scene/sce.cpk'),$scenes,$true)
if (!("DuoSprites" -as [type])) {
    $ref=@("System.Drawing.Common","System.Drawing.Primitives","System.Runtime.InteropServices","System.Collections","System.Drawing","System.Private.Windows.Core","System.Private.Windows.GdiPlus")
    Add-Type -Path "$PSScriptRoot/Atlas.cs" -ReferencedAssemblies $ref -ErrorAction Stop
}
$skin=Join-Path $Build "skin"
$ids=[string[]]@(11,12,13,16,21,109,110,111,112,113,182,194,195,196,197,198,226,227,228,229,230,235,238,241,244,247,250,253,520,527,530,545,700,701,702,703,704,705,706)
[DuoSprites]::Export($dir,$skin,$ids)
foreach ($id in $ids) { if (!(Test-Path "$skin/$id.png")) { throw "Missing sprite $id" } }
