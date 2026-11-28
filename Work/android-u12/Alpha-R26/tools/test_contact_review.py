"""Tests of contact-review interchange and scoring-independent replay metrics."""
import copy
import unittest


class ContactReviewTest(unittest.TestCase):
    def setUp(self):
        import contact_review as review
        self.review = review
        self.plan = dict(source_kind="synthetic-test",
                         view=dict(width=128, height=96, crop=dict(left=0, top=0, right=128, bottom=96)),
                         transitions=[dict(id=n) for n in range(1, 8)], max_error_px=3)
        self.plan_hash = "a" * 64
        self.labels = review.label_template(self.plan, self.plan_hash)
        self.labels.update(reviewer_id="synthetic-reviewer", annotation_origin="synthetic-fixture")
        truth = (
            ("VISIBLE_CONTACT", [40.5, 50.5]), ("VISIBLE_CONTACT", [45.5, 55.5]),
            ("NO_NEW_CONTACT", None), ("OCCLUDED_CONTACT", None), ("OUTSIDE_FRAME", None),
            ("UNASSESSABLE", None), ("NO_NEW_CONTACT", None),
        )
        for row, (state, pixel) in zip(self.labels["labels"], truth, strict=True):
            row.update(state=state, point_xy=pixel)
        self.predictions = dict(schema=1, kind="dart-contact-review-predictions", plan_sha256=self.plan_hash,
                                predictor_id="synthetic-contract-test", predictions=[
                                    dict(id=1, state="FOUND", point_xy=[41.5, 50.5]),
                                    dict(id=2, state="FOUND", point_xy=[60.5, 55.5]),
                                    dict(id=3, state="FOUND", point_xy=[40.5, 50.5]),
                                    dict(id=4, state="FOUND", point_xy=[40.5, 50.5]),
                                    dict(id=5, state="UNCERTAIN", point_xy=None),
                                    dict(id=7, state="NO_CONTACT", point_xy=None),
                                ])

    def test_error_missing_phantom_and_occlusion_are_counted_separately(self):
        result = self.review.evaluate_documents(self.plan, self.plan_hash, self.labels, self.predictions)
        counts = result["counts"]
        self.assertEqual(7, counts["total"])
        self.assertEqual(2, counts["visible_contacts"])
        self.assertEqual(1, counts["visible_localized"])
        self.assertEqual(1, counts["visible_wrong_location"])
        self.assertEqual(1, counts["false_alarm_on_no_contact"])
        self.assertEqual(1, counts["found_on_occluded"])
        self.assertEqual(1, counts["missing_predictions"])
        self.assertEqual(1, counts["correct_no_contact"])
        self.assertFalse(result["physical_validation_proof"])
        self.assertFalse(result["scoring_validated"])

    def test_review_labels_have_to_cover_the_whole_plan(self):
        self.labels["labels"].pop()
        with self.assertRaisesRegex(ValueError, "Every transition"):
            self.review.evaluate_documents(self.plan, self.plan_hash, self.labels, self.predictions)

    def test_invisible_contact_has_no_guessed_pixel_and_visible_point_must_be_in_crop(self):
        for case, replacement in ((4, [40.5, 50.5]), (1, [129, 50.5]), (1, [True, 50.5])):
            labels = copy.deepcopy(self.labels)
            labels["labels"][case - 1]["point_xy"] = replacement
            with self.subTest(id=case, value=replacement), self.assertRaisesRegex(ValueError, "pixel|coordinates"):
                self.review.evaluate_documents(self.plan, self.plan_hash, labels, self.predictions)

    def test_changing_plan_cannot_reuse_predictions_or_review(self):
        self.predictions["plan_sha256"] = "b" * 64
        with self.assertRaisesRegex(ValueError, "Plan checksum"):
            self.review.evaluate_documents(self.plan, self.plan_hash, self.labels, self.predictions)

    def test_synthetic_review_cannot_claim_independent_human_provenance(self):
        self.labels["annotation_origin"] = "human-observation"
        with self.assertRaisesRegex(ValueError, "origin"):
            self.review.evaluate_documents(self.plan, self.plan_hash, self.labels, self.predictions)
