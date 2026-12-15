"""APK v2 (RSA/SHA-256) for the two ARM64 players, minSdk >= 26.

https://source.android.com/docs/security/features/apksigning/v2
Only signs our own short, single-disk, non-ZIP64 output with no ZIP comment.
"""
from datetime import datetime, timezone, timedelta
import base64
import hashlib
import os
from struct import pack, unpack_from
import tempfile
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa, padding
from cryptography.hazmat.primitives.serialization import pkcs12

MB = 1 << 20
RSA_SHA256 = 0x0103
MAGIC = b'APK Sig Block 42'

def signing_key(folder):
    store, secret = folder/'local.p12', folder/'key.pass'
    if not folder.exists():
        folder.parent.mkdir(parents=True,exist_ok=True)
        key = rsa.generate_private_key(public_exponent=65537,key_size=3072)
        name = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, 'RP Duo local build')])
        now = datetime.now(timezone.utc)
        cert = (x509.CertificateBuilder().subject_name(name).issuer_name(name)
                .public_key(key.public_key()).serial_number(x509.random_serial_number())
                .not_valid_before(now-timedelta(days=1)).not_valid_after(now+timedelta(days=10000))
                .sign(key, hashes.SHA256()))
        password = base64.b64encode(os.urandom(32))
        data = pkcs12.serialize_key_and_certificates(b'duo',key,cert,None,
                  serialization.BestAvailableEncryption(password))
        # Publish both files together. Never replace a previous signing identity.
        with tempfile.TemporaryDirectory(dir=folder.parent) as tmp:
            from pathlib import Path
            new = Path(tmp)/'keys'
            new.mkdir()
            (new/store.name).write_bytes(data)
            (new/secret.name).write_bytes(password)
            new.rename(folder)
    if not (store.is_file() and secret.is_file()):
        raise ValueError(f'签名文件不完整，请恢复 local.p12 和 key.pass。目录为 {folder}')
    try:
        key,cert,_ = pkcs12.load_key_and_certificates(store.read_bytes(),secret.read_bytes().strip())
        if not isinstance(key,rsa.RSAPrivateKey) or key.key_size < 2048 or not cert:
            raise ValueError()
        if cert.public_key().public_numbers()!=key.public_key().public_numbers():
            raise ValueError()
    except ValueError as exc:
        raise ValueError(f'签名文件无法读取，请检查密钥和密码是否匹配。目录为 {folder}') from exc
    return key,cert

def u32(n):
    return pack('<I',n)

def lp(data):
    return u32(len(data))+data

def content_sha(fp,end,cd,eocd,check):
    pieces=bytearray()
    def chunk(b):
        h=hashlib.sha256(b'\xa5'+u32(len(b)))
        h.update(b)
        pieces.extend(h.digest())
    fp.seek(0)
    while end:
        check()
        data=fp.read(min(end,MB))
        if not data:
            raise EOFError('APK 数据不完整')
        chunk(data)
        end-=len(data)
    for section in (cd,eocd):
        for i in range(0,len(section),MB):
            chunk(section[i:i+MB])
    return hashlib.sha256(b'\x5a'+u32(len(pieces)//32)+pieces).digest()

def sign(path,identity,check):
    key,cert=identity
    with path.open('r+b') as fp:
        fp.seek(-22,os.SEEK_END)
        eocd=fp.read()
        size,offset,comment=unpack_from('<IIH',eocd,12)
        if eocd[:4]!=b'PK\x05\x06' or comment or offset+size+22!=fp.tell():
            raise ValueError('APK 中央目录异常')
        fp.seek(offset)
        cd=fp.read(size)
        digest=content_sha(fp,offset,cd,eocd,check)
        algo=u32(RSA_SHA256)
        signed=(lp(lp(algo+lp(digest)))+lp(lp(cert.public_bytes(serialization.Encoding.DER)))+lp(b''))
        signature=key.sign(signed,padding.PKCS1v15(),hashes.SHA256())
        pub=cert.public_key()
        pub.verify(signature,signed,padding.PKCS1v15(),hashes.SHA256())
        spki=pub.public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
        signer=lp(signed)+lp(lp(algo+lp(signature)))+lp(spki)
        pair=u32(0x7109871a)+lp(lp(signer))
        block=pack('<Q',len(pair))+pair
        size64=pack('<Q',len(block)+24)
        block=size64+block+size64+MAGIC
        trailer=block+cd+eocd[:16]+u32(offset+len(block))+eocd[20:]
        fp.seek(offset)
        fp.write(trailer)
        fp.flush()
        os.fsync(fp.fileno())
        fp.seek(offset)
        if fp.read()!=trailer:
            raise IOError('签名写入失败')
    return cert.fingerprint(hashes.SHA256()).hex()
