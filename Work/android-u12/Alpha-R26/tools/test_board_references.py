"""Synthetic contract fixtures only; these tests are not licensed real photographs."""
import copy
import hashlib
import json
import os
from pathlib import Path
import struct
import subprocess
import tempfile
import unittest

import board_references as refs


class BoardReferenceTest(unittest.TestCase):
    def setUp(self):
        base = refs.ROOT / '.local-tools/reference-contract-tests'
        base.mkdir(parents=True, exist_ok=True)
        self.temp = tempfile.TemporaryDirectory(dir=base)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        # A JPEG header fixture, deliberately not a decoded photograph.
        def segment(marker, payload):
            return b'\xff' + bytes([marker]) + struct.pack('>H', len(payload)+2) + payload
        self.image = (b'\xff\xd8' + segment(0xc0, b'\x08\x00\x02\x00\x03\x01\x01\x11\x00')
                      + segment(0xda, b'\x01\x01\x00\x00\x3f\x00') + b'\x00\xff\xd9')
        self.input = self.root/'input.jpg'
        self.input.write_bytes(self.image)
        self.source = dict(id='synthetic-contract-only', title='File:Contract fixture.jpg',
            page_url='https://commons.wikimedia.org/wiki/File:Contract_fixture.jpg',
            page_revision_id=1, author='Owned synthetic contract fixture',
            license_id='CC-BY-SA-4.0', license_url='https://creativecommons.org/licenses/by-sa/4.0/',
            download_url='https://upload.wikimedia.org/wikipedia/commons/a/aa/Contract_fixture.jpg',
            published_sha1=hashlib.sha1(self.image).hexdigest(), sha256=hashlib.sha256(self.image).hexdigest(),
            bytes=len(self.image), width=3, height=2, visual_review='AGENT_PERSON_FREE_OBSERVED')
        self.evidence = dict(query=dict(pages=[dict(title=self.source['title'], revisions=[dict(revid=1)],
            imageinfo=[dict(url=self.source['download_url'], descriptionurl=self.source['page_url'],
                sha1=self.source['published_sha1'], size=len(self.image), width=3, height=2,
                extmetadata={k:dict(value=v) for k,v in dict(Artist=self.source['author'],
                    LicenseShortName='CC BY-SA 4.0', LicenseUrl=self.source['license_url'],
                    Credit='Own work', Restrictions='').items()})])]))
        self.evidence_path=self.root/'source-evidence.json'
        self.evidence_path.write_text(json.dumps(self.evidence),encoding='utf-8')
        self.catalog = dict(schema=1,kind='board-reference-catalog',
            source_evidence_file='source-evidence.json',source_evidence_sha256=refs.sha(self.evidence_path),
            sources=[self.source])
        self.catalog_path = self.root/'catalog.json'
        self.save_catalog()

    def save_catalog(self):
        self.catalog_path.write_text(json.dumps(self.catalog),encoding='utf-8')

    def imported(self):
        return refs.import_reference(self.catalog_path,self.source['id'],self.input,self.root/'imported')

    def test_import_is_separate_from_camera_and_cannot_authorize_training(self):
        result=self.imported()
        report=refs.validate_reference(Path(result['directory']))
        self.assertEqual('PASS',report['header_integrity'])
        self.assertEqual('external-reference-photo',report['source_kind'])
        self.assertFalse(report['physical_validation_proof'])
        self.assertFalse(report['training_permitted'])
        self.assertFalse(report['image_decode_verified'])
        self.assertEqual(self.image,(Path(result['directory'])/'original.jpg').read_bytes())

    def test_changed_image_fails_before_publication(self):
        self.input.write_bytes(self.image+b'changed')
        with self.assertRaisesRegex(ValueError,'SHA256|byte count'):
            self.imported()
        self.assertFalse((self.root/'imported').exists())

    def test_existing_destination_is_preserved(self):
        destination=self.root/'imported';destination.mkdir()
        sentinel=destination/'keep';sentinel.write_bytes(b'preserve')
        with self.assertRaisesRegex(ValueError,'exists'):self.imported()
        self.assertEqual(b'preserve',sentinel.read_bytes())

    def test_license_and_credit_must_match_source_evidence(self):
        for key,value in [('author','Someone else'),('license_id','CC-BY-2.5'),('page_revision_id',2)]:
            original=copy.deepcopy(self.source);self.source[key]=value;self.save_catalog()
            with self.subTest(key=key),self.assertRaises(ValueError):self.imported()
            self.source.clear();self.source.update(original)

    def test_unknown_hosts_query_credentials_and_fragments_are_rejected(self):
        for url in ['https://example.com/picture.jpg',
                    'https://upload.wikimedia.org@evil.example/image.jpg',
                    'https://user:secret@upload.wikimedia.org/image.jpg',
                    self.source['download_url']+'?arbitrary=1',self.source['download_url']+'#other']:
            self.source['download_url']=url;self.save_catalog()
            with self.subTest(url=url),self.assertRaises(ValueError):self.imported()

    def test_pending_or_human_review_cannot_be_invented(self):
        for value in ('PENDING','HUMAN_VALIDATED',True):
            self.source['visual_review']=value;self.save_catalog()
            with self.subTest(value=value),self.assertRaises(ValueError):self.imported()

    def test_source_metadata_tampering_and_duplicate_keys_are_rejected(self):
        self.evidence_path.write_text('{}',encoding='utf-8')
        with self.assertRaisesRegex(ValueError,'Source evidence integrity'):self.imported()
        self.catalog_path.write_text('{"schema":1,"schema":1}',encoding='utf-8')
        with self.assertRaisesRegex(ValueError,'Duplicate'):self.imported()

    def test_relative_source_evidence_cannot_escape(self):
        self.catalog['source_evidence_file']='../outside.json';self.save_catalog()
        with self.assertRaisesRegex(ValueError,'path'):self.imported()

    def test_nonfinite_boolean_dimensions_and_unknown_fields_are_rejected(self):
        for key,value in [('width',True),('height',float('nan')),('camera_id','pretend-camera')]:
            original=copy.deepcopy(self.source);self.source[key]=value;self.save_catalog()
            with self.subTest(key=key),self.assertRaises(ValueError):self.imported()
            self.source.clear();self.source.update(original)

    def test_header_rejects_truncation_wrong_length_and_missing_scan(self):
        for image in (b'not jpeg',self.image[:8],b'\xff\xd8\xff\xc0\x00\x01\xff\xd9',
                      self.image.split(b'\xff\xda')[0]+b'\xff\xd9'):
            with self.subTest(image=image),self.assertRaises(ValueError):refs.jpeg_dimensions(image)

    def test_manifest_escalation_and_capture_impersonation_are_rejected(self):
        directory=Path(self.imported()['directory']);path=directory/'manifest.json'
        original=json.loads(path.read_text(encoding='utf-8'))
        for key,value in [('physical_validation_proof',True),('training_permitted',True),
                          ('source_kind','android-device-unverified'),('camera_id','fake'),
                          ('coordinate_space','buffer-edge-unrotated')]:
            altered=copy.deepcopy(original);altered[key]=value
            path.write_text(json.dumps(altered),encoding='utf-8')
            with self.subTest(key=key),self.assertRaises(ValueError):refs.validate_reference(directory)

    def test_attribution_and_source_evidence_are_hash_bound(self):
        directory=Path(self.imported()['directory'])
        (directory/'ATTRIBUTION.md').write_text('credit removed',encoding='utf-8')
        with self.assertRaisesRegex(ValueError,'Attribution'):refs.validate_reference(directory)

    def test_extra_files_and_incomplete_publication_are_rejected(self):
        directory=Path(self.imported()['directory'])
        extra=directory/'unexpected.txt';extra.write_text('preserve',encoding='utf-8')
        with self.assertRaisesRegex(ValueError,'exactly'):refs.validate_reference(directory)
        extra.unlink();(directory/'manifest.json').unlink()
        with self.assertRaisesRegex(ValueError,'exactly'):refs.validate_reference(directory)

    def test_attribution_license_alternative_is_explicit(self):
        self.source['license_id']='CC-BY-2.5'
        self.source['license_url']='https://creativecommons.org/licenses/by/2.5/'
        metadata=self.evidence['query']['pages'][0]['imageinfo'][0]['extmetadata']
        metadata['LicenseShortName']['value']='CC BY 2.5'
        metadata['LicenseUrl']['value']=self.source['license_url']
        self.evidence_path.write_text(json.dumps(self.evidence),encoding='utf-8')
        self.catalog['source_evidence_sha256']=refs.sha(self.evidence_path);self.save_catalog()
        directory=Path(self.imported()['directory'])
        self.assertIn('CC-BY-2.5',(directory/'ATTRIBUTION.md').read_text(encoding='utf-8'))

    def test_external_reference_cannot_pass_diagnostic_camera_validator(self):
        import board_replay
        directory=Path(self.imported()['directory'])
        with self.assertRaises(ValueError):board_replay.captures.validate_capture(directory)

    def test_outside_project_input_is_rejected_before_publication(self):
        with self.assertRaisesRegex(ValueError,'inside this project'):
            refs.import_reference(self.catalog_path,self.source['id'],refs.ROOT.parent/'forbidden.jpg',self.root/'imported')
        self.assertFalse((self.root/'imported').exists())

    def test_duplicate_source_ids_cannot_ambiguously_resolve(self):
        self.catalog['sources'].append(copy.deepcopy(self.source));self.save_catalog()
        with self.assertRaisesRegex(ValueError,'Duplicate reference'):self.imported()

    @unittest.skipUnless(os.name=='nt','Actual NTFS junction regression requires Windows')
    def test_actual_project_junction_is_rejected_without_touching_target(self):
        target=self.root/'junction-target';target.mkdir()
        sentinel=target/'keep.txt';sentinel.write_bytes(b'preserve')
        link=self.root/'junction-link'
        result=subprocess.run(['cmd.exe','/d','/c','mklink','/J',str(link),str(target)],
                              capture_output=True,text=True)
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
        try:
            with self.assertRaisesRegex(ValueError,'Linked'):refs.project_path(link/'keep.txt')
            self.assertEqual(b'preserve',sentinel.read_bytes())
        finally:
            # Remove only our junction entry, never recurse into its destination.
            self.assertEqual(target.resolve(),link.resolve())
            self.assertTrue(target.resolve().is_relative_to(self.root.resolve()))
            os.rmdir(link)
        self.assertEqual(b'preserve',sentinel.read_bytes())


if __name__=='__main__':unittest.main(verbosity=2)
