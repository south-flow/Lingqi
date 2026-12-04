"""CPU multi-view stereo. Mesh only measured surfaces; never fill unseen sides."""
from pathlib import Path
import json

import cv2
import numpy as np


def read_image(path, max_size=640):
    # imread on Windows does not reliably accept non-ASCII paths.
    image = cv2.imdecode(np.fromfile(path, dtype=np.uint8), cv2.IMREAD_COLOR)
    if image is None:
        raise ValueError(f"无法读取拍摄图片：{Path(path).name}")
    scale = min(1.0, max_size / max(image.shape[:2]))
    return cv2.resize(image, (round(image.shape[1]*scale), round(image.shape[0]*scale)))


def segment(image, box):
    h, w = image.shape[:2]
    x0, y0, x1, y1 = box
    x0, y0 = max(1, int(x0*w)), max(1, int(y0*h))
    x1, y1 = min(w-1, int(x1*w)), min(h-1, int(y1*h))
    if x1-x0 < 8 or y1-y0 < 8:
        raise ValueError("目标区域太小，请让物体完整出现在画面中央。")
    mask = np.zeros((h, w), np.uint8)
    mask[y0:y1,x0:x1] = cv2.GC_PR_FGD
    # The capture guide explicitly asks for a centered target. Seed its center
    # to avoid dropping dark/white surfaces merely because they resemble background.
    dx,dy=x1-x0,y1-y0
    mask[y0+int(dy*.30):y0+int(dy*.70),x0+int(dx*.30):x0+int(dx*.70)] = cv2.GC_FGD
    cv2.grabCut(image, mask, None, np.zeros((1,65)), np.zeros((1,65)), 4, cv2.GC_INIT_WITH_MASK)
    mask = np.isin(mask, [cv2.GC_FGD, cv2.GC_PR_FGD]).astype(np.uint8)
    count, labels, stats, centers = cv2.connectedComponentsWithStats(mask)
    if count <= 1:
        raise ValueError("没有分离出目标，请改善光线并让背景与目标颜色有明显区别。")
    # Largest foreground component inside the supplied target rectangle.
    mask = (labels == 1+np.argmax(stats[1:,cv2.CC_STAT_AREA])).astype(np.uint8)
    return mask


def inspect_capture(path, target_box, out_dir):
    """Reject weak foreground texture before expensive background matching."""
    image=read_image(path)
    mask=segment(image,target_box)
    gray=cv2.cvtColor(image,cv2.COLOR_BGR2GRAY)
    features=cv2.SIFT_create(nfeatures=4096).detect(gray,mask*255)
    quality={'first_view_texture_features':len(features),'minimum_texture_features':24,
             'foreground_fraction':round(float(mask.mean()),4),'inspection_size':[image.shape[1],image.shape[0]]}
    (out_dir/'capture_check.json').write_text(json.dumps(quality,indent=2),encoding='utf-8')
    cv2.imencode('.png',mask*255)[1].tofile(out_dir/'first_target_mask.png')
    if len(features)<24:
        raise ValueError(f'目标纹理不足（首帧检测到 {len(features)} 个纹理特征，预检要求至少 24 个）。'
                         '光滑、反光或纯色物体难以可靠重建；请添加可移除的纹理标记，或先使用有文字/图案的哑光物体。')
    return quality


def project(points, rotation, translation, intrinsic):
    cam = points @ rotation.T + translation
    uvw = cam @ intrinsic.T
    uv = uvw[:,:2] / np.maximum(uvw[:,2:], 1e-9)
    return uv, cam[:,2]


def mask_hits(points, view):
    uv, z = project(points, view['R'], view['t'], view['K'])
    h,w = view['mask'].shape
    valid = (z>0)&np.isfinite(uv).all(axis=1)&(uv[:,0]>=0)&(uv[:,0]<w)&(uv[:,1]>=0)&(uv[:,1]<h)
    hits = np.zeros(len(points), dtype=bool)
    xy = uv[valid].astype(int)
    hits[valid] = view['mask'][xy[:,1],xy[:,0]] > 0
    return hits


def silhouette_consistency(points, views, minimum_fraction=.85):
    """Reject stereo floaters outside independently segmented object silhouettes.

    Tolerate small calibration/segmentation errors, and a minority of bad masks.
    This removes measurements; it does not manufacture missing surface geometry.
    """
    support=np.zeros(len(points),np.int32)
    for view in views:
        radius=max(2,round(max(view['mask'].shape)*.01))
        kernel=cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(2*radius+1,2*radius+1))
        padded=dict(view,mask=cv2.dilate(view['mask'],kernel))
        support+=mask_hits(points,padded)
    return support >= max(1,int(np.ceil(len(views)*minimum_fraction)))


def coverage_report(centers, target, selected, total, clipped, blurry):
    offsets = np.asarray(centers) - target
    directions = offsets / np.maximum(np.linalg.norm(offsets, axis=1, keepdims=True),1e-9)
    _,_,basis = np.linalg.svd(offsets-offsets.mean(axis=0),full_matrices=False)
    plane = directions @ basis[:2].T
    angles = np.mod(np.arctan2(plane[:,1],plane[:,0]),2*np.pi)
    angles.sort()
    gap = float(np.max(np.diff(np.r_[angles,angles[0]+2*np.pi]))*180/np.pi)
    occupied = len(np.unique((angles/(2*np.pi)*12).astype(int)))
    warnings = []
    if gap > 65 or occupied < 9:
        warnings.append("环绕视角有缺口，请补拍缺失方向；相机注册成功不等于拍满一圈。")
    if clipped:
        warnings.append(f"{clipped} 个视角的目标接近画面边界，请退后并保持整个物体入镜。")
    if blurry:
        warnings.append(f"{blurry} 个视角较模糊，建议稳定手机、改善照明后补拍。")
    warnings.append("角度覆盖来自相机位姿估计，不是逐面完整性检测；请旋转模型检查是否仍有缺口。")
    return dict(registered_views=len(centers), selected_views=selected, captured_frames=total,
                orbit_bins=occupied, orbit_total_bins=12, largest_angular_gap_degrees=round(gap,1),
                clipped_views=clipped, blurry_views=blurry, warnings=warnings)


def build_views(model, images_dir, frame_indices, target_box, out_dir, foreground_masks=None):
    registered = sorted((im for im in model.images.values() if im.has_pose and im.name in frame_indices),
                        key=lambda im: frame_indices[im.name])
    if len(registered)<4:
        raise ValueError("有效相机位姿不足，无法进行稠密重建。")
    views=[]
    for im in registered:
        image=read_image(images_dir/im.name)
        camera=model.cameras[im.camera_id]
        if camera.model_name != 'PINHOLE':
            raise ValueError("CPU 稠密重建目前只支持 PINHOLE 相机模型。")
        K=camera.calibration_matrix().copy()
        K[0]*=image.shape[1]/camera.width
        K[1]*=image.shape[0]/camera.height
        transform=im.cam_from_world().matrix()
        views.append(dict(name=im.name,image=image,K=K,R=transform[:,:3],t=transform[:,3],
                          center=im.projection_center(),mask=None,
                          point_ids={p.point3D_id for p in im.points2D if p.has_point3D()}))
    first=views[0]
    if foreground_masks is not None:
        for view in views:
            mask=cv2.imdecode(np.fromfile(foreground_masks/(view['name']+'.png'),np.uint8),cv2.IMREAD_GRAYSCALE)
            view['mask']=(cv2.resize(mask,(view['image'].shape[1],view['image'].shape[0]),interpolation=cv2.INTER_NEAREST)>0).astype(np.uint8)
    else:
        first['mask']=segment(first['image'],target_box)
    ids=list(set().union(*(v['point_ids'] for v in views))) if foreground_masks is not None else list(first['point_ids'])
    points=np.asarray([model.points3D[i].xyz for i in ids])
    if foreground_masks is not None:
        # Include newly exposed sides; requiring first-view visibility discards
        # the very geometry a supplementary capture is meant to recover.
        support=np.sum([mask_hits(points,v) for v in views],axis=0)
        seeds=points[support>=3]
    else:
        seeds=points[mask_hits(points,first)]
    if len(seeds)<24:
        raise ValueError("首帧目标内的特征太少，无法可靠去背景。请对准有纹理的物体并重新采集。")
    low,high=np.percentile(seeds,[3,97],axis=0)
    extent=float(np.max(high-low))
    seeds=seeds[np.all((seeds>=low-.15*extent)&(seeds<=high+.15*extent),axis=1)]
    masks_dir=out_dir/'masks'; masks_dir.mkdir(exist_ok=True)
    clipped=blurry=0
    for index,v in enumerate(views):
        h,w=v['image'].shape[:2]
        if index and foreground_masks is None:
            uv,z=project(seeds,v['R'],v['t'],v['K'])
            uv=uv[(z>0)&np.isfinite(uv).all(axis=1)]
            if len(uv)<16:
                raise ValueError("目标无法跟踪到所有视角，请增加相邻照片重叠。")
            lo,hi=np.percentile(uv,[1,99],axis=0)
            padding=np.maximum((hi-lo)*.3,12)
            lo=np.maximum(lo-padding,[1,1]); hi=np.minimum(hi+padding,[w-1,h-1])
            v['mask']=segment(v['image'],[lo[0]/w,lo[1]/h,hi[0]/w,hi[1]/h])
        ys,xs=np.nonzero(v['mask'])
        if len(xs)<100:
            raise ValueError("某个视角目标分割失败，请补拍完整、清晰的目标。")
        clipped+=int(xs.min()<w*.04 or xs.max()>w*.96 or ys.min()<h*.04 or ys.max()>h*.96)
        gray=cv2.cvtColor(v['image'],cv2.COLOR_BGR2GRAY)
        blurry+=int(cv2.Laplacian(gray,cv2.CV_64F)[v['mask']>0].var()<35)
        cv2.imencode('.png',v['mask']*255)[1].tofile(masks_dir/(v['name']+'.png'))
        preview=v['image'].copy(); preview[v['mask']==0]//=5
        cv2.imencode('.jpg',preview)[1].tofile(masks_dir/(v['name']+'.jpg'))
    return views,seeds,clipped,blurry


def triangulate_depth_grid(xyz, colors, valid, max_edge, step=4):
    """Connect measured neighbors only; reject depth discontinuities and holes."""
    xyz=xyz[::step,::step]; colors=colors[::step,::step]; valid=valid[::step,::step]
    h,w=valid.shape
    grid=np.arange(h*w).reshape(h,w)
    a,b,c,d=grid[:-1,:-1],grid[:-1,1:],grid[1:,:-1],grid[1:,1:]
    triangles=np.concatenate([np.stack([a,b,c],axis=-1).reshape(-1,3),np.stack([b,d,c],axis=-1).reshape(-1,3)])
    flat=xyz.reshape(-1,3)
    triangles=triangles[valid.ravel()[triangles].all(axis=1)]
    tri=flat[triangles]
    edge=np.maximum.reduce([np.linalg.norm(tri[:,0]-tri[:,1],axis=1),np.linalg.norm(tri[:,1]-tri[:,2],axis=1),np.linalg.norm(tri[:,0]-tri[:,2],axis=1)])
    area=np.linalg.norm(np.cross(tri[:,1]-tri[:,0],tri[:,2]-tri[:,0]),axis=1)
    triangles=triangles[(edge<max_edge)&(area>max_edge**2*1e-6)]
    used,inv=np.unique(triangles,return_inverse=True)
    return flat[used],colors.reshape(-1,3)[used],inv.reshape(-1,3)


def stereo_pair(left,right,seeds):
    image1,image2=left['image'],right['image']
    h,w=image1.shape[:2]
    if image2.shape!=image1.shape:
        return None
    R=right['R']@left['R'].T
    t=right['t']-R@left['t']
    if np.linalg.norm(t)<1e-6:
        return None
    R1,R2,P1,P2,Q,_,_=cv2.stereoRectify(left['K'],None,right['K'],None,(w,h),R,t.reshape(3,1),flags=cv2.CALIB_ZERO_DISPARITY,alpha=.5)
    vertical=abs(P2[1,3])>abs(P2[0,3])
    maps=[cv2.initUndistortRectifyMap(v['K'],None,rr,pp,(w,h),cv2.CV_32FC1) for v,rr,pp in [(left,R1,P1),(right,R2,P2)]]
    rect=[cv2.remap(v['image'],*m,cv2.INTER_LINEAR) for v,m in zip((left,right),maps)]
    masks=[cv2.remap(v['mask'],*m,cv2.INTER_NEAREST) for v,m in zip((left,right),maps)]
    # SGBM scans horizontally; transpose vertical stereo images before matching.
    grays=[cv2.cvtColor(im,cv2.COLOR_BGR2GRAY) for im in rect]
    if vertical:
        grays=[g.T.copy() for g in grays]
    # Leave overlapping valid search windows for forward and reverse matching,
    # including portrait images rectified along their shorter dimension.
    seed_depth=((seeds@left['R'].T+left['t'])@R1.T)[:,2]
    seed_depth=seed_depth[seed_depth>1e-6]
    if not len(seed_depth): return None
    expected=-P2[1 if vertical else 0,3]/seed_depth
    low,high=np.percentile(expected,[2,98])
    minimum=int(np.floor((low-16)/16)*16)
    maximum=int(np.ceil((high+16)/16)*16)
    n=min(128,max(16,(grays[0].shape[1]//3//16)*16),max(16,maximum-minimum))
    scan_width=grays[0].shape[1]
    reverse_minimum=-minimum-n+1
    # Impossible rectified geometry can imply disparities wider than the image.
    # OpenCV otherwise attempts a negative-size allocation for such search ROIs.
    if any(m < -scan_width+n+16 or m+n > scan_width-16 for m in (minimum,reverse_minimum)):
        return None
    def matcher(mind):
        return cv2.StereoSGBM_create(minDisparity=mind,numDisparities=n,blockSize=5,P1=8*25,P2=32*25,
            disp12MaxDiff=1,uniquenessRatio=10,speckleWindowSize=80,speckleRange=2,mode=cv2.STEREO_SGBM_MODE_SGBM_3WAY)
    disp=matcher(minimum).compute(*grays).astype(np.float32)/16
    reverse=matcher(reverse_minimum).compute(grays[1],grays[0]).astype(np.float32)/16
    if vertical:
        disp=disp.T.copy(); reverse=reverse.T.copy()
    yy,xx=np.indices(disp.shape)
    rx=xx if vertical else np.rint(xx-disp).astype(int)
    ry=np.rint(yy-disp).astype(int) if vertical else yy
    inside=(rx>=0)&(rx<w)&(ry>=0)&(ry<h)
    rx=np.clip(rx,0,w-1); ry=np.clip(ry,0,h-1)
    valid=(disp>minimum)&(np.abs(disp)>1)&inside&(masks[0]>0)&(masks[1][ry,rx]>0)&(np.abs(disp+reverse[ry,rx])<1.5)
    with np.errstate(invalid='ignore'):
        camera=cv2.reprojectImageTo3D(disp,Q)@R1
        world=(camera-left['t'])@left['R']
    depths=(seeds@left['R'].T+left['t'])[:,2]
    lo,hi=np.percentile(depths,[1,99]); margin=max((hi-lo)*.6,abs(np.median(depths))*.12)
    valid &= np.isfinite(world).all(axis=2)&(camera[:,:,2]>max(.001,lo-margin))&(camera[:,:,2]<hi+margin)
    extent=float(np.max(np.ptp(seeds,axis=0)))
    return world,rect[0][:,:,::-1],valid,extent


def sample_face_colors(vertices,triangles,view,texture):
    uv,_=project(vertices[triangles].mean(axis=1),view['R'],view['t'],view['K'])
    uv*=np.array([texture.shape[1]/view['image'].shape[1],texture.shape[0]/view['image'].shape[0]])
    # OpenCV remap limits an output dimension to SHRT_MAX. Large surfaces must
    # be sampled in chunks, keeping face order identical to triangle order.
    samples=[]
    for start in range(0,len(uv),16000):
        chunk=uv[start:start+16000].astype(np.float32)
        samples.append(cv2.remap(texture,chunk[:,0:1],chunk[:,1:2],cv2.INTER_LINEAR,
                                borderMode=cv2.BORDER_REPLICATE)[:,0,::-1])
    return np.concatenate(samples) if samples else np.empty((0,3),np.uint8)


def build_surface(model,images_dir,frame_indices,out_dir,target_box,progress=None,total_frames=None,foreground_masks=None):
    emit=progress or (lambda *args:None)
    emit('segmentation',65,'正在分离目标并检查拍摄覆盖')
    views,seeds,clipped,blurry=build_views(model,images_dir,frame_indices,target_box,out_dir,foreground_masks)
    center=np.median(seeds,axis=0)
    coverage=coverage_report([v['center'] for v in views],center,len(frame_indices),total_frames or len(frame_indices),clipped,blurry)
    pairs=[]
    # Use at most 24 reference views, spread over the entire capture.
    for i in np.linspace(0,len(views)-1,min(24,len(views)),dtype=int):
        a=views[i]; candidates=[]
        da=a['center']-center
        for j,b in enumerate(views):
            if i==j: continue
            db=b['center']-center
            angle=np.degrees(np.arccos(np.clip(np.dot(da,db)/(np.linalg.norm(da)*np.linalg.norm(db)), -1,1)))
            shared=len(a['point_ids']&b['point_ids'])
            if 3<angle<30 and shared>=30:
                candidates.append((shared/(1+abs(angle-10)),j))
        if candidates:
            j=max(candidates)[1]
            if (j,i) not in pairs: pairs.append((i,j))
    if len(pairs)<2:
        raise ValueError('没有足够的有效立体视角对。请平移环绕拍摄，避免只在原地旋转手机。')
    vertices=[]; colors=[]; faces=[]; surface_colors=[]; offset=0; dense_count=0; successful=0; rejected=0
    for k,(i,j) in enumerate(pairs):
        emit('dense_stereo',70+int(20*k/len(pairs)),f'正在计算深度 {k+1}/{len(pairs)}')
        try:
            result=stereo_pair(views[i],views[j],seeds)
        except cv2.error:
            rejected+=1
            continue
        if result is None:
            rejected+=1
            continue
        xyz,rgb,valid,extent=result
        dense_count+=int(valid.sum())
        v,c,f=triangulate_depth_grid(xyz,rgb,valid,extent*.08)
        if len(f)<16: continue
        # Sample the measured face center from the source photo. Averaging its
        # corner colors washes out narrow printed strokes and crosses color edges.
        texture=read_image(images_dir/views[i]['name'],max_size=1600)
        surface_colors.append(sample_face_colors(v,f,views[i],texture))
        successful+=1; vertices.append(v); colors.append(c); faces.append(f+offset); offset+=len(v)
    if successful<2 or offset<100:
        raise ValueError('稠密匹配有效表面不足。请增加纹理与照明，减少反光、模糊，并补拍相邻视角。')
    if successful < len(pairs)*.6:
        coverage['warnings'].append(f'仅 {successful}/{len(pairs)} 对视角生成有效表面，当前模型可能有明显缺面，请补拍。')
    xyz=np.concatenate(vertices); rgb=np.concatenate(colors); triangles=np.concatenate(faces)
    face_rgb=np.concatenate(surface_colors)
    emit('surface_mesh',93,'正在融合观测表面并导出网格')
    # Weld very close vertices; remove duplicate and degenerate triangles.
    cell=max(float(np.max(np.ptp(seeds,axis=0)))*.002,1e-8)
    _,unique,inverse=np.unique(np.round(xyz/cell).astype(np.int64),axis=0,return_index=True,return_inverse=True)
    xyz=xyz[unique]; rgb=rgb[unique]; triangles=inverse[triangles]
    nondegenerate=(triangles[:,0]!=triangles[:,1])&(triangles[:,1]!=triangles[:,2])&(triangles[:,0]!=triangles[:,2])
    triangles=triangles[nondegenerate]; face_rgb=face_rgb[nondegenerate]
    _,keep=np.unique(np.sort(triangles,axis=1),axis=0,return_index=True); triangles=triangles[keep]; face_rgb=face_rgb[keep]
    silhouette_rejected=0
    if foreground_masks is not None:
        supported=silhouette_consistency(xyz,views)
        silhouette_rejected=int(np.count_nonzero(~supported))
        keep=supported[triangles].all(axis=1)
        triangles=triangles[keep]; face_rgb=face_rgb[keep]
        used,inverse=np.unique(triangles,return_inverse=True)
        xyz=xyz[used]; rgb=rgb[used]; triangles=inverse.reshape(-1,3)
    if len(triangles)<32: raise ValueError('没有生成有效表面网格，请重新采集。')
    return xyz,rgb,triangles,dict(coverage=coverage,stereo_pairs=len(pairs),successful_pairs=successful,rejected_pairs=rejected,
        dense_measurements=dense_count,segmentation_method='sam2_per_view_before_sfm' if foreground_masks is not None else 'grabcut_projected_target',target_box=list(target_box),
        silhouette_rejected_vertices=silhouette_rejected,
        stereo_max_image_size=640,color_max_image_size=1600,surface_color_method='photo_face_center',
        watertight=False,unseen_surfaces_filled=False),face_rgb
