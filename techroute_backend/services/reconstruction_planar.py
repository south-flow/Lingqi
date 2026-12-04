"""Photo-textured planar reconstruction, gated by measured multi-view support.

This is a box-like surface fit, not a generic hole closer. Curved/poorly supported
objects retain the measured stereo mesh. A plane without observations is never
created (in particular the underside of an object on a table).
"""
import base64
import cv2
import numpy as np
from .reconstruction_surface import read_image, project


def clip_polygon(polygon, normal, offset):
    result=[]
    for a,b in zip(polygon,np.roll(polygon,-1,axis=0)):
        da,db=a@normal+offset,b@normal+offset
        if da<=1e-8: result.append(a)
        if (da<0)!=(db<0): result.append(a+(b-a)*da/(da-db))
    return np.asarray(result).reshape(-1,3)


def fit_planar_shell(points):
    points=np.asarray(points,dtype=float)
    if len(points)<200:return []
    low,high=np.percentile(points,[1,99],axis=0)
    extent=float(np.max(high-low))
    if extent<=1e-8:return []
    center=np.median(points,axis=0);remaining=points.copy();planes=[]
    rng=np.random.default_rng(12)
    minimum=max(40,int(len(points)*.015))
    for _ in range(6):
        if len(remaining)<minimum:break
        best=None;count=0
        for attempt in range(1200):
            a,b,c=remaining[rng.choice(len(remaining),3,replace=False)]
            n=np.cross(b-a,c-a);length=np.linalg.norm(n)
            if length<extent**2*1e-6:continue
            n/=length;hit=np.abs((remaining-a)@n)<extent*.008
            if hit.sum()>count:best=hit;count=int(hit.sum())
        if count<minimum:break
        support=remaining[best];origin=np.mean(support,axis=0)
        _,sv,basis=np.linalg.svd(support-origin,full_matrices=False)
        n=basis[-1];d=-n@origin
        if n@center+d>0:n=-n;d=-d
        # Reject lines, curved patches and duplicate fragments of the same plane.
        if sv[1]<sv[0]*.08 or sv[2]/np.sqrt(count)>extent*.006:return []
        if any(abs(n@p['n'])>.97 and abs(d-np.sign(n@p['n'])*p['d'])<extent*.04 for p in planes):return []
        planes.append(dict(n=n,d=d,origin=origin,basis=basis[:2],support=support,
                           rms=float(sv[2]/np.sqrt(count))))
        remaining=remaining[~best]
    if len(planes)<4 or len(remaining)>len(points)*.18:return []
    # Only a strongly supported rectilinear shell qualifies for this repair.
    if any(.15<abs(a['n']@b['n'])<.97 for i,a in enumerate(planes) for b in planes[i+1:]):return []
    axes=[planes[0]['n']]
    second=next((p['n'] for p in planes[1:] if abs(p['n']@axes[0])<.15),None)
    if second is None:return []
    second=second-axes[0]*(second@axes[0]);second/=np.linalg.norm(second)
    axes=np.array([axes[0],second,np.cross(axes[0],second)])
    bounds=np.percentile(points@axes.T,[.2,99.8],axis=0)
    bounds[0]-=extent*.008;bounds[1]+=extent*.008
    # Bounds limit extrapolation at open edges; they do not add new faces.
    constraints=[(p['n'],p['d']) for p in planes]
    constraints += [(axis,-bounds[1,i]) for i,axis in enumerate(axes)]
    constraints += [(-axis,bounds[0,i]) for i,axis in enumerate(axes)]
    for plane in planes:
        o=plane['origin'];u,v=plane['basis']
        polygon=o+extent*3*np.array([-u-v,u-v,u+v,-u+v])
        for n,d in constraints:
            polygon=clip_polygon(polygon,n,d)
            if len(polygon)<3:return []
        plane['polygon']=polygon
        plane['anchors']=o+extent*np.array([-u-v,u-v,u+v,-u+v])
    return planes


def add_planar_textures(asset,model,geometry,images_dir,foreground_masks):
    if foreground_masks is None:return asset
    good=[p.xyz for p in model.points3D.values() if p.track.length()>=4 and p.error<2]
    planes=fit_planar_shell(good)
    if not planes:return asset
    lo,hi=np.percentile(geometry[0],[2,98],axis=0);center=(lo+hi)/2;scale=.85/max(hi-lo)
    images={im.name:read_image(images_dir/im.name,max_size=1600)
            for im in model.images.values() if im.has_pose}
    masks={name:cv2.imdecode(np.fromfile(foreground_masks/(name+'.png'),np.uint8),cv2.IMREAD_GRAYSCALE)
           for name in images}
    faces=[];textures=[];reports=[];triangles=[];cloud=list(asset['point_cloud'])
    for plane in planes:
        polygon=plane['polygon'];candidates=[];best_mask_support=0.
        # Sample interior as well as corners: reject patches crossing silhouette
        # gaps in the photographs, rather than indiscriminately filling holes.
        samples=np.vstack([polygon,polygon.mean(0),*[polygon.mean(0)*a+polygon*(1-a) for a in (.25,.5,.75)]])
        for im in model.images.values():
            if not im.has_pose:continue
            direction=im.projection_center()-polygon.mean(0)
            cosine=float(direction@plane['n']/np.linalg.norm(direction))
            if cosine<.25:continue
            camera=model.cameras[im.camera_id];transform=im.cam_from_world().matrix()
            photo=images[im.name];h,w=photo.shape[:2]
            K=camera.calibration_matrix().copy();K[0]*=w/camera.width;K[1]*=h/camera.height
            uv,z=project(samples,transform[:,:3],transform[:,3],K)
            if np.any(z<=0) or np.any(uv<0) or np.any(uv[:,0]>=w-1) or np.any(uv[:,1]>=h-1):continue
            mask=cv2.resize(masks[im.name],(w,h),interpolation=cv2.INTER_NEAREST)
            radius=max(4,round(max(h,w)*.012))
            mask=cv2.dilate(mask,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(2*radius+1,2*radius+1)))
            xy=np.rint(uv).astype(int)
            hits=mask[xy[:,1],xy[:,0]]>0
            mask_support=float(np.mean(hits))
            best_mask_support=max(best_mask_support,mask_support)
            if mask_support<.90 or np.mean(hits[len(polygon):])<.98:continue
            poly_uv=uv[:len(polygon)]
            area=abs(cv2.contourArea(poly_uv.astype(np.float32)))
            candidates.append((area*cosine,im.name,poly_uv,K,transform))
        if len(candidates)<3:
            return dict(asset,quality=dict(asset['quality'],planar_skip_reason='insufficient_silhouette_support',
                        planar_rejected_plane=len(reports),planar_supported_views=len(candidates),
                        planar_best_mask_support=best_mask_support))
        _,name,uv,K,T=max(candidates,key=lambda c:c[0])
        photo=images[name];h,w=photo.shape[:2]
        low=np.maximum(np.floor(uv.min(0)).astype(int)-3,0)
        high=np.minimum(np.ceil(uv.max(0)).astype(int)+4,[w,h])
        crop=photo[low[1]:high[1],low[0]:high[0]]
        anchor_uv,_=project(plane['anchors'],T[:,:3],T[:,3],K)
        jpeg=cv2.imencode('.jpg',crop,[cv2.IMWRITE_JPEG_QUALITY,95])[1].tobytes()
        texture_id=len(textures)
        textures.append(dict(data_url='data:image/jpeg;base64,'+base64.b64encode(jpeg).decode(),
                             width=crop.shape[1],height=crop.shape[0],source_image=name))
        color=np.median(crop.reshape(-1,3),axis=0)[::-1].astype(int).tolist()
        verts=(polygon-center)*scale
        faces.append(dict(verts=verts.tolist(),color=color,label='photo_planar_surface',
                          texture_index=texture_id,texture_uv=(uv-low).tolist(),
                          texture_anchors=((plane['anchors']-center)*scale).tolist(),
                          texture_anchor_uv=(anchor_uv-low).tolist()))
        start=len(cloud)
        cloud.extend(dict(x=float(p[0]),y=float(p[1]),z=float(p[2]),r=color[0],g=color[1],b=color[2]) for p in verts)
        triangles.extend([[start,start+i,start+i+1] for i in range(1,len(verts)-1)])
        reports.append(dict(support_points=len(plane['support']),support_views=len(candidates),
                            plane_rms=plane['rms'],source_image=name))
    quality=dict(asset['quality'],representation='photo_textured_planar_mesh',triangle_count=len(triangles),
                 exported_points=len(cloud),planar_interpolation=True,texture_source='captured_photos',
                 observed_planes=reports,watertight=False,unseen_surfaces_filled=False)
    return dict(asset,faces=faces,triangles=triangles,point_cloud=cloud,textures=textures,quality=quality)
