"""Synthetic publisher-contract fixtures; not a real photo or recognition benchmark."""
import copy
import json
from pathlib import Path
import unittest

import board_references as refs
import test_board_references as fixtures


class FlickrReferenceTest(unittest.TestCase):
    def setUp(self):
        fixture=fixtures.BoardReferenceTest();fixture.setUp();self.addCleanup(fixture.doCleanups)
        self.root=fixture.root;self.input=fixture.input
        self.source=dict(id='flickr-contract-only',title='Owned header fixture',
            page_url='https://www.flickr.com/photos/fixture/123/',author='Owned fixture',
            license_id='CC-BY-2.0',license_url='https://creativecommons.org/licenses/by/2.0/',
            download_url='https://live.staticflickr.com/1/123_abcdef_b.jpg',
            sha256=fixture.source['sha256'],bytes=len(fixture.image),width=3,height=2,
            visual_review='AGENT_PERSON_FREE_OBSERVED',publisher='flickr-oembed',photo_id='123',
            rendition='provider-published-jpeg')
        self.evidence=dict(type='photo',version='1.0',provider_name='Flickr',
            provider_url='https://www.flickr.com/',title=self.source['title'],
            author_name=self.source['author'],web_page=self.source['page_url'],
            url=self.source['download_url'],license='CC BY 2.0',
            license_url=self.source['license_url'],width=3,height=2,
            html='<script>Never execute provider HTML</script>')
        self.catalog=dict(schema=2,kind='board-reference-catalog',source_evidence_file='source-evidence.json',
            source_evidence_sha256='',sources=[self.source])
        self.path=self.root/'flickr-catalog.json';self.save()

    def save(self):
        proof=self.root/'source-evidence.json'
        proof.write_text(json.dumps(self.evidence),encoding='utf-8')
        self.catalog['source_evidence_sha256']=refs.sha(proof)
        self.path.write_text(json.dumps(self.catalog),encoding='utf-8')

    def imported(self):
        return refs.import_reference(self.path,self.source['id'],self.input,self.root/'flickr-imported')

    def test_published_rendition_is_explicit_and_never_a_camera_original(self):
        directory=Path(self.imported()['directory']);report=refs.validate_reference(directory)
        manifest=json.loads((directory/'manifest.json').read_text(encoding='utf-8'))
        self.assertEqual(2,manifest['schema'])
        self.assertEqual('none-published-rendition-jpeg',manifest['pixel_transform'])
        self.assertEqual('external-reference-photo',report['source_kind'])
        self.assertFalse(report['image_decode_verified']);self.assertFalse(report['physical_validation_proof'])
        self.assertEqual(self.input.read_bytes(),(directory/'original.jpg').read_bytes())

    def test_license_or_author_mismatch_cannot_be_approved(self):
        for key,value in [('license','All Rights Reserved'),('author_name','Someone else')]:
            original=copy.deepcopy(self.evidence);self.evidence[key]=value;self.save()
            with self.subTest(key=key),self.assertRaises(ValueError):self.imported()
            self.evidence=original

    def test_identity_in_cdn_path_must_match_photo_id(self):
        self.source['download_url']='https://live.staticflickr.com/1/999_abcdef_b.jpg'
        self.evidence['url']=self.source['download_url'];self.save()
        with self.assertRaises(ValueError):self.imported()

    def test_schema_one_cannot_silently_accept_a_new_publisher(self):
        self.catalog['schema']=1;self.save()
        with self.assertRaises(ValueError):self.imported()

    def test_untrusted_provider_or_download_host_is_rejected(self):
        for key,value in [('provider_name','Other'),('provider_url','https://evil.example/')]:
            original=copy.deepcopy(self.evidence);self.evidence[key]=value;self.save()
            with self.subTest(key=key),self.assertRaises(ValueError):self.imported()
            self.evidence=original
        self.source['download_url']='https://example.com/123.jpg';self.evidence['url']=self.source['download_url'];self.save()
        with self.assertRaises(ValueError):self.imported()

    def test_unsupported_rendition_and_invented_camera_metadata_are_rejected(self):
        for key,value in [('rendition','camera-original'),('camera_id','fake'),('published_sha1','0'*40)]:
            original=copy.deepcopy(self.source);self.source[key]=value;self.save()
            with self.subTest(key=key),self.assertRaises(ValueError):self.imported()
            self.source.clear();self.source.update(original)

    def test_attribution_names_publisher_rendition_and_retains_license(self):
        directory=Path(self.imported()['directory'])
        credit=(directory/'ATTRIBUTION.md').read_text(encoding='utf-8')
        self.assertIn('CC-BY-2.0',credit);self.assertIn(self.source['title'],credit)
        self.assertIn('published rendition',credit)

    def test_boolean_dimensions_and_duplicate_metadata_keys_fail_closed(self):
        self.source['width']=True;self.evidence['width']=True;self.save()
        with self.assertRaises(ValueError):self.imported()
        self.source['width']=3;self.evidence['width']=3;self.save()
        proof=self.root/'source-evidence.json';proof.write_text('{"license":"CC BY 2.0","license":"All Rights Reserved"}',encoding='utf-8')
        self.catalog['source_evidence_sha256']=refs.sha(proof)
        self.path.write_text(json.dumps(self.catalog),encoding='utf-8')
        with self.assertRaisesRegex(ValueError,'Duplicate'):self.imported()


if __name__=='__main__':unittest.main(verbosity=2)
