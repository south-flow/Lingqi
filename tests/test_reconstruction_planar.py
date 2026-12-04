import base64
import cv2
import numpy as np
from PIL import Image

from techroute_backend.services.reconstruction_planar import fit_planar_shell, add_planar_textures
from techroute_backend.services.recon_assets import render_asset_preview_png


def test_box_fills_observed_plane_interiors_without_inventing_bottom():
    rng = np.random.default_rng(42)
    points = []
    for axis, value in [(0, -1), (0, 1), (1, -1), (1, 1), (2, 1)]:
        face = rng.uniform(-1, 1, (500, 3))
        face[:, axis] = value
        # Missing depth in the middle is common on printed, low-texture faces.
        other = [i for i in range(3) if i != axis]
        face = face[np.max(np.abs(face[:, other]), axis=1) > .3]
        points.extend(face)
    planes = fit_planar_shell(points)
    assert len(planes) == 5
    assert not any(p['n'][2] < -.97 for p in planes)
    for plane in planes:
        assert len(plane['polygon']) >= 3
        assert np.max(np.abs(plane['polygon'] @ plane['n'] + plane['d'])) < 1e-6
        assert len(plane['support']) > 100


def test_curved_and_insufficient_geometry_do_not_trigger_box_repair():
    rng = np.random.default_rng(9)
    sphere = rng.normal(size=(1600, 3))
    sphere /= np.linalg.norm(sphere, axis=1)[:, None]
    assert fit_planar_shell(sphere) == []
    assert fit_planar_shell(sphere[:50]) == []
    asset = {'faces': []}
    assert add_planar_textures(asset, None, None, None, None) is asset


def test_preview_renders_source_texture_instead_of_flat_face_color(tmp_path):
    photo = np.zeros((32, 32, 3), np.uint8)
    photo[:, :16] = (0, 0, 255)
    photo[:, 16:] = (0, 255, 0)
    payload = base64.b64encode(cv2.imencode('.png', photo)[1]).decode()
    polygon = [[-.4, -.4, 0], [.4, -.4, 0], [.4, .4, 0], [-.4, .4, 0]]
    asset = {'faces': [{'verts': polygon, 'color': [0, 0, 255],
                       'label': 'photo_planar_surface', 'texture_index': 0,
                       'texture_anchors': polygon,
                       'texture_anchor_uv': [[0, 0], [31, 0], [31, 31], [0, 31]]}],
             'textures': [{'data_url': 'data:image/png;base64,' + payload}]}
    target = tmp_path / 'preview.png'
    render_asset_preview_png(asset, target, yaw_deg=0, pitch_deg=0, width=200, height=200)
    pixels = np.asarray(Image.open(target))
    assert np.count_nonzero((pixels[:, :, 0] > 240) & (pixels[:, :, 1] < 10)) > 1000
    assert np.count_nonzero((pixels[:, :, 1] > 240) & (pixels[:, :, 0] < 10)) > 1000
