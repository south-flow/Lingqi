import cv2
import numpy as np
import pytest
from pydantic import ValidationError
from techroute_backend.schemas import ReconstructionCreateRequest
from techroute_backend.services.reconstruction_foreground import consistent_turntable_frames


def test_turntable_excludes_old_scene_without_deleting_source(tmp_path):
    paths=[]
    rng=np.random.default_rng(99)
    background=rng.integers(50,150,(128,96,3),dtype=np.uint8)
    for i in range(12):
        im=background.copy() if i else np.full_like(background,240)
        im[40:90,30:70]=rng.integers(0,255,(50,40,3),dtype=np.uint8)
        path=tmp_path/f'{i}.png';cv2.imencode('.png',im)[1].tofile(path);paths.append(path)
    keep,report=consistent_turntable_frames(paths,(.25,.2,.75,.8))
    assert keep==list(range(1,12))
    assert report['excluded_scene_frames']==[0]
    assert paths[0].exists()


def test_capture_mode_defaults_to_existing_orbit_contract():
    assert ReconstructionCreateRequest(device_id='x').capture_mode=='orbit'
    assert ReconstructionCreateRequest(device_id='x',capture_mode='turntable').capture_mode=='turntable'
    with pytest.raises(ValidationError):
        ReconstructionCreateRequest(device_id='x',capture_mode='anything')


@pytest.mark.parametrize('retry_succeeds',[True,False])
def test_bad_segmentation_retries_or_skips_without_discarding_valid_views(tmp_path,monkeypatch,retry_succeeds):
    from types import SimpleNamespace
    from techroute_backend.services import model_runtime
    from techroute_backend.services.reconstruction_foreground import prepare_target_masks
    checkpoint=tmp_path/'checkpoint.pt'; checkpoint.write_bytes(b'test')
    monkeypatch.setenv('TECHROUTE_RECON_SAM2_CKPT',str(checkpoint))
    monkeypatch.setattr(model_runtime,'build_sam2',lambda *a,**kw:SimpleNamespace(image_size=512))
    class Predictor:
        def __init__(self,*args): self.index=-1
        def set_image(self,image): self.index+=1;self.calls=0
        def predict(self,**kwargs):
            self.calls+=1
            valid=self.index!=1 or (retry_succeeds and self.calls==2)
            mask=np.zeros((1,100,100),np.uint8);mask[:,30:70,30:70]=1
            return mask,np.array([.95 if valid else .1]),None
    monkeypatch.setattr(model_runtime,'SAM2ImagePredictor',Predictor)
    names=[f'{i}.jpg' for i in range(5)]
    for name in names:
        cv2.imencode('.jpg',np.full((100,100,3),100,np.uint8))[1].tofile(tmp_path/name)
    masks,accepted,skipped=prepare_target_masks(tmp_path,names,(.2,.2,.8,.8),tmp_path)
    assert accepted==names if retry_succeeds else accepted==['0.jpg','2.jpg','3.jpg','4.jpg']
    assert skipped==([] if retry_succeeds else ['1.jpg'])
    assert (masks/'0.jpg.png').exists()
    assert (masks/'1.jpg.png').exists()==retry_succeeds
