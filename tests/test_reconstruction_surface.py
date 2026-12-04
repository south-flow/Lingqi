import numpy as np
import cv2
import pytest
from pydantic import ValidationError
from techroute_backend.schemas import ReconstructionCreateRequest
from techroute_backend.services.reconstruction_surface import (
    segment, coverage_report, stereo_pair, triangulate_depth_grid, inspect_capture, silhouette_consistency, sample_face_colors,
)
from techroute_backend.services.recon_assets import write_ply_asset


@pytest.mark.parametrize('box', [(0,0,0,1),(-1,0,1,1),(0,0,float('nan'),1),(0,0,2,1)])
def test_reject_invalid_target_box(box):
    with pytest.raises(ValidationError):
        ReconstructionCreateRequest(device_id='x',target_box=box)


def test_foreground_preserves_contrasting_target_and_removes_background():
    image=np.full((200,200,3),180,dtype=np.uint8)
    image[65:135,70:130]=[20,160,20]
    mask=segment(image,(.25,.25,.75,.75))
    assert mask[80:120,80:120].mean()>.95
    assert mask[:45].sum()==0


def test_texture_preflight_rejects_plain_target_but_accepts_pattern(tmp_path):
    image=np.full((240,240,3),130,np.uint8)
    image[60:180,60:180]=230
    path=tmp_path/'target.png'
    cv2.imencode('.png',image)[1].tofile(path)
    with pytest.raises(ValueError,match='纹理不足'):
        inspect_capture(path,(.2,.2,.8,.8),tmp_path)
    rng=np.random.default_rng(44)
    image[70:170,70:170]=rng.integers(0,255,(100,100,3),dtype=np.uint8)
    cv2.imencode('.png',image)[1].tofile(path)
    report=inspect_capture(path,(.2,.2,.8,.8),tmp_path)
    assert report['first_view_texture_features']>=24


def test_coverage_distinguishes_orbit_from_one_sided_capture():
    def run(angles):
        centers=np.c_[np.cos(angles),np.sin(angles),np.ones(len(angles))*.3]
        return coverage_report(centers,np.zeros(3),len(angles),len(angles),0,0)
    full=run(np.linspace(0,2*np.pi,36,endpoint=False))
    partial=run(np.linspace(0,np.pi/3,36))
    assert full['orbit_bins']>=11 and full['largest_angular_gap_degrees']<15
    assert partial['largest_angular_gap_degrees']>200


@pytest.mark.parametrize('axis,sign',[(0,1),(1,1),(0,-1)])
def test_stereo_recovers_measured_depth_with_left_right_consistency(axis,sign):
    rng=np.random.default_rng(41)
    image=rng.integers(0,255,(240,320,3),dtype=np.uint8)
    image=cv2.GaussianBlur(image,(3,3),0)
    shift=np.zeros((2,3),np.float32); shift[:2,:2]=np.eye(2); shift[axis,2]=-16*sign
    other=cv2.warpAffine(image,shift,(320,240))
    K=np.array([[500.,0,160],[0,500,120],[0,0,1]])
    def view(img,t):
        return dict(image=img,mask=np.ones((240,320),np.uint8),K=K,R=np.eye(3),t=t)
    translation=np.zeros(3); translation[axis]=-.2*sign
    seeds=np.array([[-1,-1,6.25],[1,-1,6.25],[-1,1,6.25],[1,1,6.25]])
    xyz,_,valid,_=stereo_pair(view(image,np.zeros(3)),view(other,translation),seeds)
    assert valid.sum()>1000
    assert np.median(xyz[valid,2])==pytest.approx(6.25,rel=.02)


def test_mesh_does_not_bridge_missing_pixels_or_depth_jump():
    y,x=np.indices((12,12)); xyz=np.stack([x*.01,y*.01,np.ones_like(x)],axis=-1).astype(float)
    xyz[:,6:,2]=3
    valid=np.ones((12,12),bool); valid[5,:]=False
    vertices,colors,triangles=triangulate_depth_grid(xyz,np.zeros_like(xyz),valid,.04,step=1)
    tri=vertices[triangles]
    assert len(triangles)>20
    assert np.all(np.ptp(tri[:,:,2],axis=1)==0)
    assert not np.any((tri[:,:,1].min(axis=1)<.05)&(tri[:,:,1].max(axis=1)>.05))


def test_impossible_disparity_is_rejected_before_native_allocation():
    K=np.array([[500.,0,160],[0,500,120],[0,0,1]])
    base=dict(image=np.zeros((240,320,3),np.uint8),mask=np.ones((240,320),np.uint8),K=K,R=np.eye(3))
    seeds=np.array([[0,0,.01],[.001,0,.01],[0,.001,.01],[.001,.001,.01]])
    assert stereo_pair(dict(base,t=np.zeros(3)),dict(base,t=np.array([-.2,0,0])),seeds) is None


def test_ply_contains_surface_faces(tmp_path):
    asset={'point_cloud':[dict(x=x,y=y,z=0,r=20,g=100,b=30) for x,y in [(0,0),(1,0),(0,1)]], 'triangles':[[0,1,2]]}
    path=tmp_path/'surface.ply'; write_ply_asset(path,asset)
    text=path.read_text()
    assert 'element face 1' in text and text.endswith('3 0 1 2\n')


def test_silhouette_consistency_rejects_floaters_but_tolerates_one_bad_view():
    K=np.array([[100.,0,50],[0,100,50],[0,0,1]])
    mask=np.zeros((100,100),np.uint8);mask[30:70,30:70]=1
    views=[dict(K=K,R=np.eye(3),t=np.zeros(3),mask=mask.copy()) for _ in range(8)]
    views[-1]['mask'][:]=0
    # Center and near-boundary points belong to the object; side floaters and
    # points behind the camera must not survive even when stereo reported them.
    points=np.array([[0,0,1],[.205,0,1],[.4,0,1],[0,0,-1]])
    assert silhouette_consistency(points,views).tolist()==[True,True,False,False]


def test_face_color_preserves_center_detail_and_large_mesh_order():
    view=dict(image=np.zeros((10,10,3),np.uint8),R=np.eye(3),t=np.zeros(3),K=np.eye(3))
    vertices=np.array([[1.,1.,1.],[7.,1.,1.],[4.,7.,1.]])
    texture=np.full((20,20,3),255,np.uint8)
    texture[6,8]=[10,30,200]  # Center in high-resolution texture; corners are white.
    triangles=np.tile([0,1,2],(33000,1))
    colors=sample_face_colors(vertices,triangles,view,texture)
    assert colors.shape==(33000,3)
    assert np.all(colors==[200,30,10])
