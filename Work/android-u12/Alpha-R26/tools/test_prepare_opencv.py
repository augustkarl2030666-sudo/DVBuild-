"""Tampered cache/source cases in isolated synthetic roots; never touch the real AAR."""
import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import prepare_opencv as opencv


class OpenCvTrustBoundaryTest(unittest.TestCase):
    def setUp(self):
        base=opencv.ROOT/'.local-tools/opencv-preflight-tests';base.mkdir(parents=True,exist_ok=True)
        self.temp=tempfile.TemporaryDirectory(dir=base);self.addCleanup(self.temp.cleanup);self.root=Path(self.temp.name)
        (self.root/'tools').mkdir();self.cache=self.root/'.local-tools/opencv';self.cache.mkdir(parents=True)
        self.lock={}
        for line in (opencv.ROOT/'tools/opencv.lock.properties').read_text().splitlines():
            if line and not line.startswith('#'):k,v=line.split('=',1);self.lock[k]=v
        self.pom=self.cache/('opencv-'+self.lock['version']+'.pom')
        self.pom.write_bytes(('<project xmlns="http://maven.apache.org/POM/4.0.0"><groupId>org.opencv</groupId><artifactId>opencv</artifactId><version>'+self.lock['version']+'</version><licenses><license><name>Apache-2.0</name></license></licenses></project>').encode())
        license=self.cache/('opencv-'+self.lock['version']+'-LICENSE.txt');license.write_bytes(b'Apache License, synthetic preflight fixture')
        self.lock['pom.sha256']=opencv.sha(self.pom);self.lock['license.sha256']=opencv.sha(license)
        self.aar=self.cache/('opencv-'+self.lock['version']+'.aar');self.aar.write_bytes(b'tampered, not executable')

    def prepare(self):
        (self.root/'tools/opencv.lock.properties').write_text('\n'.join(k+'='+v for k,v in self.lock.items()))
        with patch.object(opencv,'ROOT',self.root),patch.object(opencv.urllib.request,'urlopen',side_effect=AssertionError('Unexpected network')),patch.object(opencv.zipfile,'ZipFile',side_effect=AssertionError('Unverified AAR used')):
            return opencv.prepare(cache_only=True)

    def test_bad_aar_checksum_is_rejected_before_archive_use_and_preserved(self):
        before=self.aar.read_bytes();pom=self.pom.read_bytes()
        with self.assertRaisesRegex(ValueError,'cache checksum mismatch'):self.prepare()
        self.assertEqual(before,self.aar.read_bytes());self.assertEqual(pom,self.pom.read_bytes());self.assertFalse((self.root/'app').exists())

    def test_matching_pom_digest_cannot_hide_wrong_publisher_identity(self):
        self.pom.write_bytes(self.pom.read_bytes().replace(b'org.opencv',b'org.foreign'));self.lock['pom.sha256']=opencv.sha(self.pom)
        with self.assertRaisesRegex(ValueError,'identity/license'):self.prepare()

    def test_nonofficial_source_is_rejected_without_network(self):
        self.lock['aar.url']='https://example.invalid/untrusted.aar'
        with self.assertRaisesRegex(ValueError,'Unexpected OpenCV source'):self.prepare()

    def test_incomplete_download_is_retained_without_blind_retry(self):
        self.aar.unlink();pending=self.aar.with_suffix('.aar.download');pending.write_bytes(b'incomplete')
        with self.assertRaisesRegex(ValueError,'Incomplete download retained'):self.prepare()
        self.assertEqual(b'incomplete',pending.read_bytes());self.assertFalse(self.aar.exists())


if __name__=='__main__':unittest.main(verbosity=2)
