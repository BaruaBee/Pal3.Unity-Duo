"""Offline tests. Use small synthetic archives, no game files or private keys."""
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
import struct
import unittest
import wave

from resources import COMPAT, CUBE, FILTERS, cpk_index, detect, encode, identify, rows

def digest(path,check):
    return sha256(path.read_bytes()).hexdigest()

def archive(key=1):
    header=[441733970,1,128,156,1,1,0,128,1,1,0,158]+[0]*20
    return struct.pack('<39I',*header,key,65541,0,156,1,1,1)+b'x\0'

class ResourceTest(unittest.TestCase):
    def setUp(self):
        temp=TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.src=Path(temp.name)
        self.game=self.src/'1000000'
        for d in FILTERS:
            (self.game/d).mkdir(parents=True)
        self.files=['basedata/basedata.cpk','scene/sce.cpk','scene/SCN.CPK',
                    'movie/movie.cpk','music/music.cpk','snd/wa001.wav']
        self.music=self.game/self.files[-2]
        self.sound=self.game/self.files[-1]
        for name in self.files[:-1]:
            (self.game/name).write_bytes(archive())
        with wave.open(str(self.sound),'wb') as w:
            w.setparams((1,2,22050,2,'NONE','not compressed'))
            w.writeframes(bytes(4))
        self.steam=self.snapshot()
        (self.src/'steam.tsv').write_bytes(self.steam)
        (self.src/'layout.tsv').write_text('\n'.join(
            n+'\t'+cpk_index(self.game/n) for n in self.files[:-1]),encoding='utf8')

    def snapshot(self):
        return encode([(n,(self.game/n).stat().st_size,digest(self.game/n,None)) for n in self.files])

    def identify(self):
        return identify(self.game,'PAL3A',self.src,digest,lambda *args:None,lambda:None)

    def test_profiles_and_same_length(self):
        self.assertEqual(detect(self.game),'PAL3A')
        self.assertEqual(self.identify()[0],'Steam')
        self.music.write_bytes(archive()[:-2]+b'y\0')
        with self.assertRaises(ValueError):
            self.identify()
        (self.src/'cube.tsv').write_bytes(self.snapshot())
        source,manifest,items=self.identify()
        self.assertEqual(source,CUBE)
        self.assertEqual(manifest,self.snapshot())
        self.assertEqual(items,rows(manifest))
        (self.game/'libcube_32.dll').touch()
        self.music.write_bytes(archive()[:-2]+b'z\0')
        with self.assertRaises(ValueError):
            self.identify()

    def test_compatibility(self):
        (self.game/'libcube_32.dll').touch()
        self.music.write_bytes(archive()[:-2]+b'y\0')
        self.assertEqual(self.identify()[0],COMPAT)
        self.music.write_bytes(archive(2))
        with self.assertRaisesRegex(ValueError,'索引'):
            self.identify()
        self.music.write_bytes(archive()[:-1])
        with self.assertRaisesRegex(ValueError,'CPK'):
            self.identify()

    def test_missing_wrong_game_and_corruption(self):
        with self.assertRaisesRegex(ValueError,'作品'):
            identify(self.game,'PAL3',self.src,digest,lambda *a:None,lambda:None)
        (self.game/'libcube_32.dll').touch()
        self.sound.write_bytes(self.sound.read_bytes()[:-1])
        with self.assertRaisesRegex(ValueError,'音效'):
            self.identify()
        self.sound.unlink()
        with self.assertRaisesRegex(ValueError,'缺失'):
            self.identify()

if __name__=='__main__':
    unittest.main()
