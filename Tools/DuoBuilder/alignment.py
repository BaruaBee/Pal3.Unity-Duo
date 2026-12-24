"""Shared ZIP entry alignment for the desktop builder and developer APKs."""
import shutil
import struct
import sys
import zipfile

def entry(z,name,method=zipfile.ZIP_STORED):
    info=zipfile.ZipInfo(name)
    info.compress_type=method
    if method==zipfile.ZIP_STORED:
        # Android native libraries must be mapped on a 16 KiB page boundary.
        unit=16384 if name.endswith('.so') else 4
        pos=z.fp.tell()+30+len(name.encode('utf-8'))
        if pos%unit:
            pad=(-(pos+6))%unit
            info.extra=struct.pack('<HHH',0xd935,pad+2,unit)+bytes(pad)
    return info

if __name__ == '__main__':
    with zipfile.ZipFile(sys.argv[1]) as src, zipfile.ZipFile(sys.argv[2],'w',allowZip64=False) as dst:
        for old in src.infolist():
            new=entry(dst,old.filename,old.compress_type)
            new.file_size=old.file_size
            with src.open(old) as data, dst.open(new,'w') as out:
                shutil.copyfileobj(data,out,1024*1024)
