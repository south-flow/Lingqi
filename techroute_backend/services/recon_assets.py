"""程序化 3D 设备资产生成、多视角相机投影矩阵与预览图渲染服务（Phase 3）。"""

from __future__ import annotations

import math
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

from PIL import Image, ImageDraw

from . import storage as storage_service


def _rot_y(x: float, y: float, z: float, yaw_deg: float) -> Tuple[float, float, float]:
    rad = math.radians(yaw_deg)
    c, s = math.cos(rad), math.sin(rad)
    return (c * x + s * z, y, -s * x + c * z)


def _rot_x(x: float, y: float, z: float, pitch_deg: float) -> Tuple[float, float, float]:
    rad = math.radians(pitch_deg)
    c, s = math.cos(rad), math.sin(rad)
    return (x, c * y - s * z, s * y + c * z)


def _normalize(v: Tuple[float, float, float]) -> Tuple[float, float, float]:
    n = math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    if n < 1e-8:
        return (0.0, 0.0, 1.0)
    return (v[0] / n, v[1] / n, v[2] / n)


def _cross(a: Tuple[float, float, float], b: Tuple[float, float, float]) -> Tuple[float, float, float]:
    return (
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )


def _sub(a: Tuple[float, float, float], b: Tuple[float, float, float]) -> Tuple[float, float, float]:
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def _dot(a: Tuple[float, float, float], b: Tuple[float, float, float]) -> float:
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def detect_device_archetype(device_id: str) -> str:
    low = (device_id or "").lower()
    if any(k in low for k in ("rice", "cooker", "joyoung", "电饭煲", "九阳", "40fs69")):
        return "rice_cooker"
    if any(k in low for k in ("oven", "robam", "r070a", "烤箱", "微波炉", "老板")):
        return "oven"
    if any(k in low for k in ("keyboard", "k87", "rgb", "键盘", "机械")):
        return "keyboard"
    if any(k in low for k in ("coffee", "espresso", "cf-500", "咖啡机")):
        return "espresso_machine"
    return "generic_appliance"


def _add_box(
    faces: List[Dict[str, Any]],
    edges: List[Dict[str, Any]],
    cx: float,
    cy: float,
    cz: float,
    sx: float,
    sy: float,
    sz: float,
    color: Tuple[int, int, int],
    label: str = "body",
) -> None:
    hx, hy, hz = sx * 0.5, sy * 0.5, sz * 0.5
    v = [
        [cx - hx, cy - hy, cz + hz],  # 0: front-bottom-left
        [cx + hx, cy - hy, cz + hz],  # 1: front-bottom-right
        [cx + hx, cy + hy, cz + hz],  # 2: front-top-right
        [cx - hx, cy + hy, cz + hz],  # 3: front-top-left
        [cx - hx, cy - hy, cz - hz],  # 4: back-bottom-left
        [cx + hx, cy - hy, cz - hz],  # 5: back-bottom-right
        [cx + hx, cy + hy, cz - hz],  # 6: back-top-right
        [cx - hx, cy + hy, cz - hz],  # 7: back-top-left
    ]
    quads = [
        ([0, 1, 2, 3], 1.0),    # front
        ([5, 4, 7, 6], 0.72),   # back
        ([4, 0, 3, 7], 0.84),   # left
        ([1, 5, 6, 2], 0.88),   # right
        ([3, 2, 6, 7], 1.06),   # top
        ([4, 5, 1, 0], 0.65),   # bottom
    ]
    for idx_list, shade in quads:
        shaded = [
            max(0, min(255, int(color[0] * shade))),
            max(0, min(255, int(color[1] * shade))),
            max(0, min(255, int(color[2] * shade))),
        ]
        faces.append({"verts": [v[i] for i in idx_list], "color": shaded, "label": label})

    edge_pairs = [
        (0, 1), (1, 2), (2, 3), (3, 0),
        (4, 5), (5, 6), (6, 7), (7, 4),
        (0, 4), (1, 5), (2, 6), (3, 7),
    ]
    edge_col = [max(0, c - 38) for c in color]
    for a, b in edge_pairs:
        edges.append({"a": v[a], "b": v[b], "color": edge_col})


def _add_prism_cylinder(
    faces: List[Dict[str, Any]],
    edges: List[Dict[str, Any]],
    cx: float,
    cy: float,
    cz: float,
    rx: float,
    rz: float,
    height: float,
    segments: int,
    color: Tuple[int, int, int],
    label: str = "body",
) -> None:
    hy = height * 0.5
    top_ring = []
    bot_ring = []
    for i in range(segments):
        ang = 2.0 * math.pi * i / segments
        px = cx + rx * math.cos(ang)
        pz = cz + rz * math.sin(ang)
        top_ring.append([round(px, 4), round(cy + hy, 4), round(pz, 4)])
        bot_ring.append([round(px, 4), round(cy - hy, 4), round(pz, 4)])

    edge_col = [max(0, c - 35) for c in color]
    for i in range(segments):
        j = (i + 1) % segments
        ang = 2.0 * math.pi * (i + 0.5) / segments
        shade = 0.78 + 0.25 * max(0.0, math.sin(ang))
        shaded = [max(0, min(255, int(c * shade))) for c in color]
        faces.append(
            {
                "verts": [bot_ring[i], bot_ring[j], top_ring[j], top_ring[i]],
                "color": shaded,
                "label": label,
            }
        )
        edges.append({"a": top_ring[i], "b": top_ring[j], "color": edge_col})
        edges.append({"a": bot_ring[i], "b": bot_ring[j], "color": edge_col})

    # 顶盖与底盖按扇形三角面/四边形近似输出
    top_center = [round(cx, 4), round(cy + hy, 4), round(cz, 4)]
    bot_center = [round(cx, 4), round(cy - hy, 4), round(cz, 4)]
    top_col = [max(0, min(255, int(c * 1.05))) for c in color]
    bot_col = [max(0, min(255, int(c * 0.65))) for c in color]
    for i in range(segments):
        j = (i + 1) % segments
        faces.append({"verts": [top_center, top_ring[i], top_ring[j]], "color": top_col, "label": label})
        faces.append({"verts": [bot_center, bot_ring[j], bot_ring[i]], "color": bot_col, "label": label})


def _sample_point_cloud_from_faces(
    faces: List[Dict[str, Any]],
    target_points: int = 720,
    tint_rgb: Optional[Tuple[int, int, int]] = None,
) -> List[Dict[str, Any]]:
    if not faces:
        return []
    pts: List[Dict[str, Any]] = []
    per_face = max(3, target_points // max(1, len(faces)))
    for f_idx, face in enumerate(faces):
        verts = face.get("verts", [])
        col = face.get("color", [180, 190, 205])
        if len(verts) < 3:
            continue
        r, g, b = int(col[0]), int(col[1]), int(col[2])
        if tint_rgb is not None:
            r = int(0.85 * r + 0.15 * tint_rgb[0])
            g = int(0.85 * g + 0.15 * tint_rgb[1])
            b = int(0.85 * b + 0.15 * tint_rgb[2])
        for k in range(per_face):
            # 确定性准均匀采样，保证无随机抖动
            u = ((k * 37 + f_idx * 13) % 97) / 97.0
            v = ((k * 53 + f_idx * 29) % 89) / 89.0
            if len(verts) == 4:
                p0, p1, p2, p3 = verts[0], verts[1], verts[2], verts[3]
                x = (1 - u) * (1 - v) * p0[0] + u * (1 - v) * p1[0] + u * v * p2[0] + (1 - u) * v * p3[0]
                y = (1 - u) * (1 - v) * p0[1] + u * (1 - v) * p1[1] + u * v * p2[1] + (1 - u) * v * p3[1]
                z = (1 - u) * (1 - v) * p0[2] + u * (1 - v) * p1[2] + u * v * p2[2] + (1 - u) * v * p3[2]
            else:
                if u + v > 1.0:
                    u, v = 1.0 - u, 1.0 - v
                w = 1.0 - u - v
                p0, p1, p2 = verts[0], verts[1], verts[2]
                x = w * p0[0] + u * p1[0] + v * p2[0]
                y = w * p0[1] + u * p1[1] + v * p2[1]
                z = w * p0[2] + u * p1[2] + v * p2[2]
            pts.append(
                {
                    "x": round(float(x), 4),
                    "y": round(float(y), 4),
                    "z": round(float(z), 4),
                    "r": max(0, min(255, r)),
                    "g": max(0, min(255, g)),
                    "b": max(0, min(255, b)),
                }
            )
    return pts[:1200]


def _extract_tint_from_frames(frame_paths: List[str]) -> Optional[Tuple[int, int, int]]:
    for fp in frame_paths[:3]:
        p = Path(fp)
        if not p.exists():
            continue
        try:
            img = Image.open(p).convert("RGB").resize((16, 16))
            pixels = list(img.getdata())
            n = max(1, len(pixels))
            r = sum(px[0] for px in pixels) // n
            g = sum(px[1] for px in pixels) // n
            b = sum(px[2] for px in pixels) // n
            return (r, g, b)
        except Exception:
            continue
    return None


def _compute_nbv_from_position(x: float, y: float, z: float, normal: Tuple[float, float, float]) -> Dict[str, float]:
    nx, ny, nz = _normalize(normal)
    # yaw=0 对应正前方(+Z)观察点，正 yaw 向右侧(+X)旋转
    yaw = math.degrees(math.atan2(nx, nz))
    pitch = max(-25.0, min(42.0, math.degrees(math.asin(max(-0.9, min(0.9, ny)))) + 12.0))
    return {
        "yaw": round(yaw, 2),
        "pitch": round(pitch, 2),
        "distance": 1.35,
    }


def _match_anchor_slot(control_name: str, archetype: str, idx: int, total: int) -> Tuple[Tuple[float, float, float], Tuple[float, float, float]]:
    low = (control_name or "").lower()
    if archetype == "rice_cooker":
        if any(k in low for k in ("蒸汽", "排气", "阀", "steam")):
            return (0.0, 0.34, -0.10), (0.0, 0.9, 0.42)
        if any(k in low for k in ("开盖", "盖", "lid")):
            return (0.0, 0.23, 0.29), (0.0, 0.55, 0.84)
        if any(k in low for k in ("开始", "煮饭", "start", "cook")):
            return (-0.11, -0.02, 0.30), (-0.25, 0.25, 0.94)
        if any(k in low for k in ("功能", "菜单", "模式", "menu")):
            return (0.0, -0.02, 0.30), (0.0, 0.25, 0.97)
        if any(k in low for k in ("预约", "定时", "取消", "保温", "timer", "cancel")):
            return (0.11, -0.02, 0.30), (0.25, 0.25, 0.94)
    elif archetype == "oven":
        if any(k in low for k in ("旋钮", "温度", "模式", "knob", "temp")):
            return (-0.18, 0.24, 0.30), (-0.25, 0.15, 0.95)
        if any(k in low for k in ("时间", "定时", "timer")):
            return (0.18, 0.24, 0.30), (0.25, 0.15, 0.95)
        if any(k in low for k in ("门", "把手", "handle", "door")):
            return (0.0, 0.10, 0.34), (0.0, 0.10, 0.99)
        if any(k in low for k in ("照明", "电源", "开始", "power", "start")):
            return (0.0, 0.24, 0.30), (0.0, 0.15, 0.99)
    elif archetype == "keyboard":
        if any(k in low for k in ("旋钮", "音量", "knob")):
            return (0.34, 0.06, -0.11), (0.2, 0.85, 0.48)
        if any(k in low for k in ("无线", "蓝牙", "开关", "mode", "usb")):
            return (-0.26, 0.04, -0.16), (-0.35, 0.72, -0.60)
        if any(k in low for k in ("灯", "rgb", "背光", "fn")):
            return (0.12, 0.04, 0.08), (0.1, 0.88, 0.46)
    elif archetype == "espresso_machine":
        if any(k in low for k in ("蒸汽", "打奶", "steam")):
            return (0.25, 0.02, 0.12), (0.85, 0.20, 0.48)
        if any(k in low for k in ("萃取", "冲煮", "手柄", "brew", "espresso")):
            return (0.0, -0.02, 0.28), (0.0, 0.15, 0.99)
        if any(k in low for k in ("电源", "清洗", "屏幕", "power", "clean")):
            return (0.0, 0.24, 0.24), (0.0, 0.25, 0.97)
        if any(k in low for k in ("水箱", "豆仓", "tank", "bean")):
            return (0.0, 0.38, -0.10), (0.0, 0.80, -0.60)

    # 通用回退：沿正面与顶部弧面均匀分布
    cols = min(4, max(1, total))
    row = idx // cols
    col = idx % cols
    px = -0.22 + (0.44 * col / max(1, cols - 1)) if cols > 1 else 0.0
    py = 0.16 - row * 0.14
    pz = 0.28
    return (round(px, 4), round(py, 4), round(pz, 4)), _normalize((px * 0.6, py * 0.4 + 0.15, 0.92))


def build_procedural_3d_asset(
    device_id: str,
    controls: Optional[List[Dict[str, Any]]] = None,
    target_controls: int = 3,
    frame_paths: Optional[List[str]] = None,
) -> Dict[str, Any]:
    archetype = detect_device_archetype(device_id)
    faces: List[Dict[str, Any]] = []
    edges: List[Dict[str, Any]] = []

    if archetype == "rice_cooker":
        _add_prism_cylinder(faces, edges, 0.0, -0.05, 0.0, 0.30, 0.28, 0.36, 12, (230, 234, 240), "body")
        _add_prism_cylinder(faces, edges, 0.0, 0.17, 0.0, 0.29, 0.27, 0.08, 12, (62, 72, 88), "lid_rim")
        _add_prism_cylinder(faces, edges, 0.0, 0.25, 0.0, 0.24, 0.22, 0.09, 12, (242, 244, 248), "lid_top")
        _add_prism_cylinder(faces, edges, 0.0, 0.32, -0.10, 0.07, 0.07, 0.05, 8, (148, 163, 184), "steam_valve")
        _add_box(faces, edges, 0.0, -0.02, 0.26, 0.30, 0.14, 0.08, (30, 41, 59), "control_panel")
        _add_box(faces, edges, 0.0, 0.01, 0.305, 0.18, 0.05, 0.01, (56, 189, 248), "led_display")
        _add_box(faces, edges, 0.0, 0.21, 0.28, 0.08, 0.035, 0.03, (203, 213, 225), "lid_button")
    elif archetype == "oven":
        _add_box(faces, edges, 0.0, 0.0, 0.0, 0.72, 0.52, 0.50, (51, 65, 85), "chassis")
        _add_box(faces, edges, 0.0, -0.05, 0.26, 0.62, 0.34, 0.03, (15, 23, 42), "glass_door")
        _add_box(faces, edges, 0.0, 0.10, 0.31, 0.50, 0.03, 0.04, (203, 213, 225), "door_handle")
        _add_box(faces, edges, 0.0, 0.22, 0.26, 0.66, 0.10, 0.04, (30, 41, 59), "fascia")
        _add_prism_cylinder(faces, edges, -0.18, 0.22, 0.29, 0.04, 0.04, 0.04, 8, (148, 163, 184), "knob_left")
        _add_prism_cylinder(faces, edges, 0.18, 0.22, 0.29, 0.04, 0.04, 0.04, 8, (148, 163, 184), "knob_right")
    elif archetype == "keyboard":
        _add_box(faces, edges, 0.0, -0.03, 0.0, 0.84, 0.06, 0.36, (71, 85, 105), "aluminum_case")
        _add_box(faces, edges, -0.08, 0.015, 0.02, 0.56, 0.03, 0.26, (30, 41, 59), "main_keycaps")
        _add_box(faces, edges, 0.28, 0.015, 0.04, 0.14, 0.03, 0.22, (56, 189, 248), "nav_keycaps")
        _add_prism_cylinder(faces, edges, 0.34, 0.03, -0.11, 0.035, 0.035, 0.04, 8, (226, 232, 240), "rotary_knob")
    elif archetype == "espresso_machine":
        _add_box(faces, edges, 0.0, 0.02, -0.04, 0.44, 0.62, 0.38, (203, 213, 225), "tower_body")
        _add_box(faces, edges, 0.0, 0.34, -0.08, 0.26, 0.10, 0.22, (30, 41, 59), "bean_hopper")
        _add_box(faces, edges, 0.0, 0.24, 0.18, 0.36, 0.12, 0.06, (15, 23, 42), "display_panel")
        _add_prism_cylinder(faces, edges, 0.0, 0.02, 0.19, 0.08, 0.08, 0.08, 10, (148, 163, 184), "brew_head")
        _add_box(faces, edges, 0.0, -0.02, 0.28, 0.05, 0.03, 0.14, (30, 41, 59), "portafilter_handle")
        _add_box(faces, edges, 0.0, -0.28, 0.10, 0.42, 0.06, 0.28, (71, 85, 105), "drip_tray")
        _add_box(faces, edges, 0.25, 0.0, 0.10, 0.03, 0.22, 0.03, (226, 232, 240), "steam_wand")
    else:
        _add_box(faces, edges, 0.0, 0.0, 0.0, 0.62, 0.46, 0.44, (148, 163, 184), "body")
        _add_box(faces, edges, 0.0, 0.08, 0.23, 0.46, 0.20, 0.04, (30, 41, 59), "front_panel")
        _add_box(faces, edges, 0.0, 0.12, 0.255, 0.24, 0.06, 0.01, (56, 189, 248), "screen")

    control_list = list(controls or [])
    if not control_list:
        control_list = [
            {"control": f"控件 {i + 1}", "anchor_ref": f"anchor_{i + 1}"}
            for i in range(max(1, target_controls))
        ]

    control_anchors: List[Dict[str, Any]] = []
    for idx, c in enumerate(control_list):
        name = str(c.get("control", "")).strip() or f"控件 {idx + 1}"
        anchor_ref = str(c.get("anchor_ref", "")).strip() or f"anchor_{idx + 1}"
        pos, normal = _match_anchor_slot(name, archetype, idx, len(control_list))
        nbv = _compute_nbv_from_position(pos[0], pos[1], pos[2], normal)
        control_anchors.append(
            {
                "anchor_ref": anchor_ref,
                "control": name,
                "x": round(pos[0], 4),
                "y": round(pos[1], 4),
                "z": round(pos[2], 4),
                "normal": [round(normal[0], 4), round(normal[1], 4), round(normal[2], 4)],
                "nbv": nbv,
            }
        )

    tint = _extract_tint_from_frames(frame_paths or [])
    point_cloud = _sample_point_cloud_from_faces(faces, target_points=720, tint_rgb=tint)

    return {
        "archetype": archetype,
        "bounds": {"min": [-0.45, -0.35, -0.35], "max": [0.45, 0.40, 0.35]},
        "faces": faces,
        "edges": edges,
        "point_cloud": point_cloud,
        "control_anchors": control_anchors,
    }


def write_ply_asset(path: Path, asset: Dict[str, Any]) -> None:
    """Export real surface connectivity, retaining point-only legacy support."""
    triangles = asset.get('triangles', [])
    if not triangles:
        return write_ply_point_cloud(path, asset['point_cloud'])
    points = asset['point_cloud']
    with path.open('w', encoding='ascii') as f:
        f.write('ply\nformat ascii 1.0\nelement vertex %d\n' % len(points))
        f.write('property float x\nproperty float y\nproperty float z\nproperty uchar red\nproperty uchar green\nproperty uchar blue\n')
        f.write('element face %d\nproperty list uchar int vertex_indices\nend_header\n' % len(triangles))
        for p in points:
            f.write(' '.join(str(p[k]) for k in ('x','y','z','r','g','b'))+'\n')
        for triangle in triangles:
            f.write('3 '+' '.join(map(str,triangle))+'\n')


def write_ply_point_cloud(path: Path, point_cloud: List[Dict[str, Any]]) -> None:
    lines = [
        "ply",
        "format ascii 1.0",
        f"element vertex {len(point_cloud)}",
        "property float x",
        "property float y",
        "property float z",
        "property uchar red",
        "property uchar green",
        "property uchar blue",
        "end_header",
    ]
    for pt in point_cloud:
        lines.append(
            f"{pt['x']} {pt['y']} {pt['z']} {int(pt['r'])} {int(pt['g'])} {int(pt['b'])}"
        )
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def build_orbit_projection_matrix(
    yaw_deg: float,
    pitch_deg: float,
    radius: float = 1.6,
    width: int = 768,
    height: int = 576,
) -> List[List[float]]:
    """根据轨道角生成真实 3x4 相机投影矩阵 P = K [R | t]。"""
    # 相机位置在轨道球面上（yaw=0 时位于 +Z 方向看向原点）
    yr = math.radians(yaw_deg)
    pr = math.radians(pitch_deg)
    cam_pos = (
        radius * math.cos(pr) * math.sin(yr),
        radius * math.sin(pr),
        radius * math.cos(pr) * math.cos(yr),
    )
    forward = _normalize(_sub((0.0, 0.0, 0.0), cam_pos))
    world_up = (0.0, 1.0, 0.0)
    right = _normalize(_cross(forward, world_up))
    up = _normalize(_cross(right, forward))
    # 相机坐标系：x=right, y=-up (图像向下为正), z=forward
    cam_y = (-up[0], -up[1], -up[2])
    R = [
        [right[0], right[1], right[2]],
        [cam_y[0], cam_y[1], cam_y[2]],
        [forward[0], forward[1], forward[2]],
    ]
    t = [
        -_dot(R[0], cam_pos),
        -_dot(R[1], cam_pos),
        -_dot(R[2], cam_pos),
    ]
    fx = float(width) * 0.72
    fy = float(width) * 0.72
    cx = float(width) * 0.5
    cy = float(height) * 0.5
    K = [
        [fx, 0.0, cx],
        [0.0, fy, cy],
        [0.0, 0.0, 1.0],
    ]
    P = []
    for i in range(3):
        row = []
        for j in range(3):
            val = sum(K[i][k] * R[k][j] for k in range(3))
            row.append(round(val, 5))
        t_val = sum(K[i][k] * t[k] for k in range(3))
        row.append(round(t_val, 5))
        P.append(row)
    return P


def generate_orbit_poses(device_id: str, width: int = 768, height: int = 576) -> Dict[str, Any]:
    view_specs = [
        ("view_0", 0.0, 16.0),
        ("view_1", -30.0, 18.0),
        ("view_2", 30.0, 18.0),
        ("view_3", -60.0, 18.0),
        ("view_4", 60.0, 18.0),
        ("view_5", -30.0, 34.0),
        ("view_6", 30.0, 34.0),
        ("view_7", 180.0, 18.0),
        ("view_8", -135.0, 18.0),
        ("view_9", 135.0, 18.0),
        ("view_10", -135.0, 34.0),
        ("view_11", 135.0, 34.0),
    ]
    views = []
    for vid, yaw, pitch in view_specs:
        views.append(
            {
                "view_id": vid,
                "yaw": yaw,
                "pitch": pitch,
                "radius": 1.6,
                "width": width,
                "height": height,
                "projection_matrix": build_orbit_projection_matrix(yaw, pitch, 1.6, width, height),
            }
        )
    return {"device_id": device_id, "views": views}


def _project_point_screen(
    pt: List[float], yaw_deg: float, pitch_deg: float, width: int, height: int, scale: float
) -> Tuple[float, float, float]:
    rx, ry, rz = _rot_y(pt[0], pt[1], pt[2], -yaw_deg)
    rx, ry, rz = _rot_x(rx, ry, rz, pitch_deg)
    cam_z = 2.4 - rz
    persp = 2.0 / max(0.45, cam_z)
    sx = width * 0.5 + rx * scale * persp
    sy = height * 0.52 - ry * scale * persp
    return sx, sy, rz


def render_asset_preview_png(
    asset: Dict[str, Any],
    out_path: Path,
    yaw_deg: float = 28.0,
    pitch_deg: float = 22.0,
    width: int = 640,
    height: int = 360,
) -> None:
    img = Image.new("RGB", (width, height), color=(15, 23, 42))
    draw = ImageDraw.Draw(img)
    scale = min(width, height) * 0.62

    # 按深度从远到近绘制面片（Painter's algorithm）
    projected_faces = []
    for face in asset.get("faces", []):
        verts = face.get("verts", [])
        if len(verts) < 3:
            continue
        pts_2d = []
        z_sum = 0.0
        for v in verts:
            sx, sy, rz = _project_point_screen(v, yaw_deg, pitch_deg, width, height, scale)
            pts_2d.append((sx, sy))
            z_sum += rz
        avg_z = z_sum / len(verts)
        col = tuple(int(c) for c in face.get("color", [180, 190, 200])[:3])
        projected_faces.append((avg_z, pts_2d, col, face.get('label') in ('observed_surface','photo_planar_surface'),face))

    projected_faces.sort(key=lambda item: item[0])
    for _, pts_2d, col, measured, face in projected_faces:
        if 'texture_index' in face and asset.get('textures'):
            import base64
            import cv2
            import numpy as np
            payload=asset['textures'][face['texture_index']]['data_url'].split(',',1)[1]
            texture=cv2.imdecode(np.frombuffer(base64.b64decode(payload),np.uint8),cv2.IMREAD_COLOR)[:,:,::-1]
            source=np.asarray(face['texture_anchor_uv'],np.float32)
            destination=np.asarray([_project_point_screen(v,yaw_deg,pitch_deg,width,height,scale)[:2]
                                    for v in face['texture_anchors']],np.float32)
            H=cv2.getPerspectiveTransform(source,destination)
            warped=cv2.warpPerspective(texture,H,(width,height),borderMode=cv2.BORDER_REPLICATE)
            mask=np.zeros((height,width),np.uint8)
            cv2.fillConvexPoly(mask,np.rint(pts_2d).astype(np.int32),255)
            canvas=np.asarray(img).copy();canvas[mask>0]=warped[mask>0]
            img=Image.fromarray(canvas);draw=ImageDraw.Draw(img)
        else:
            draw.polygon(pts_2d, fill=col, outline=None if measured else (30, 41, 59))

    if not projected_faces:
        projected_points = []
        for point in asset.get("point_cloud", []):
            sx, sy, depth = _project_point_screen(
                [point["x"], point["y"], point["z"]], yaw_deg, pitch_deg, width, height, scale
            )
            projected_points.append((depth, sx, sy, (point["r"], point["g"], point["b"])))
        for _, sx, sy, color in sorted(projected_points):
            draw.ellipse((sx - 1, sy - 1, sx + 1, sy + 1), fill=color)

    # 绘制锚点高亮
    for anchor in asset.get("control_anchors", []):
        sx, sy, _ = _project_point_screen(
            [anchor["x"], anchor["y"], anchor["z"]],
            yaw_deg,
            pitch_deg,
            width,
            height,
            scale,
        )
        draw.ellipse((sx - 7, sy - 7, sx + 7, sy + 7), fill=(34, 197, 94), outline=(255, 255, 255), width=2)

    img.save(out_path, format="PNG")
