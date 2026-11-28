"""Development contact metrics against an independently marked board in the same raw frame."""

from math import atan2, ceil, dist, floor, hypot, isfinite, pi
from statistics import median

import numpy as np

from board_replay import LANDMARKS, SPACE, fields, number, require, token
from dartscribe_contact_reference import fit_homography, project
from dartscribe_geometry import SECTORS


RINGS = ('bull_inner', 'bull_outer', 'treble_inner', 'treble_outer', 'double_inner', 'double_outer')
OUTER_POINTS = ((0, -1), (1, 0), (0, 1), (-1, 0))


def scoring_field(point, radii):
    x, y = point
    radius = hypot(x, y)
    inner_bull, outer_bull, treble_inner, treble_outer, double_inner, double_outer = radii
    if radius > double_outer + 1e-9:
        return 'MISS'
    if radius <= inner_bull:
        return 'BULL50'
    if radius <= outer_bull:
        return 'BULL25'
    sector = SECTORS[floor(atan2(x, -y) / (pi / 10) + 0.5) % 20]
    if radius >= double_inner:
        return f'D{sector}'
    if treble_inner <= radius <= treble_outer:
        return f'T{sector}'
    return f'S{sector}'


def compare_projected_contacts(report, plan, labels, predictions, reference, reference_sha256):
    fields(reference, 'schema kind plan_sha256 capture_id image_sha256 coordinate_space '
                     'annotation_origin reviewer_id double_outer_radius_mm normalized_radii points')
    require(type(reference['schema']) is int and reference['schema'] == 1 and
            reference['kind'] == 'contact-board-reference', 'Unsupported board reference')
    require(reference['plan_sha256'] == report['plan_sha256'], 'Board reference plan checksum mismatch')
    original = plan['frames'][0]
    require(reference['capture_id'] == original['capture_id'] and reference['image_sha256'] == original['image_sha256']
            and reference['coordinate_space'] == plan['coordinate_space'] == SPACE,
            'Board reference must mark the first original frame in buffer coordinates')
    expected_origin = 'synthetic-fixture' if plan['source_kind'] == 'synthetic-test' else 'human-observation'
    require(reference['annotation_origin'] == expected_origin and token(reference['reviewer_id']),
            'Board reference needs a declared reviewer')
    outer_radius = reference['double_outer_radius_mm']
    require(number(outer_radius) and outer_radius > 0, 'Positive outer double radius required')
    fields(reference['normalized_radii'], ' '.join(RINGS))
    radii = tuple(reference['normalized_radii'][ring] for ring in RINGS)
    require(all(number(radius) for radius in radii) and 0 < radii[0] and radii[-1] == 1 and
            all(a < b for a, b in zip(radii, radii[1:])), 'Invalid normalized scoring rings')
    fields(reference['points'], ' '.join(LANDMARKS))
    crop = plan['view']['crop']
    landmarks = [reference['points'][name] for name in LANDMARKS]
    for point in landmarks:
        require(type(point) is list and len(point) == 2 and all(number(value) for value in point) and
                crop['left'] <= point[0] < crop['right'] and crop['top'] <= point[1] < crop['bottom'],
                'A board landmark is outside the raw analysis crop')
    require(len({tuple(point) for point in landmarks}) == len(landmarks), 'Duplicate board landmark')
    matrix = fit_homography(OUTER_POINTS, landmarks[:4])
    require(float(np.linalg.det(matrix)) > 1e-9, 'Degenerate or mirrored board mapping')
    inverse = np.linalg.inv(matrix)
    projected_landmarks = project(inverse, landmarks)
    require(all(dist(point, target) < 0.02 for point, target in zip(projected_landmarks[:4], OUTER_POINTS)) and
            hypot(*projected_landmarks[4]) <= 0.12, 'Landmarks and bull center disagree with the board transform')

    truth = {row['id']: row['points_xy'] for row in labels['labels']}
    predicted = {row['id']: row['points_xy'] for row in predictions['predictions']}
    distances = []
    agreed_fields = 0
    unprojectable = 0
    for row in report['events']:
        for match in row.get('matches', []):
            actual = truth[row['id']][match['truth_index']]
            guess = predicted[row['id']][match['prediction_index']]
            try:
                reference_point, predicted_point = project(inverse, (actual, guess))
            except ValueError:
                match['board_distance_mm'] = None
                unprojectable += 1
                continue
            distance = dist(reference_point, predicted_point) * outer_radius
            require(isfinite(distance), 'Projected millimeter error is non-finite')
            reference_field = scoring_field(reference_point, radii)
            predicted_field = scoring_field(predicted_point, radii)
            distances.append(distance)
            agreed_fields += reference_field == predicted_field
            match.update(board_distance_mm=distance, reference_field=reference_field, predicted_field=predicted_field)
    report['projected_board_metrics'] = dict(
        reference_sha256=reference_sha256,
        reference_first_image_sha256=original['image_sha256'],
        annotation_origin=expected_origin,
        declared_double_outer_radius_mm=outer_radius,
        projected_matches=len(distances),
        unprojectable_matches=unprojectable,
        agreeing_scoring_fields=agreed_fields,
        differing_scoring_fields=len(distances) - agreed_fields,
        median_error_mm=median(distances) if distances else None,
        p95_error_mm=sorted(distances)[ceil(0.95 * len(distances)) - 1] if distances else None,
    )
