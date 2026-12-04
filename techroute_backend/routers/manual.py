"""说明书路由：多源解析入库、中文 RAG 检索问答、扫码查说明书与兼容对话网关。"""

import math
import os
import re
import uuid
import time
from typing import Any, Dict, List, Optional, Set, Tuple

from fastapi import APIRouter

from ..schemas import (
    AndesVlChatRequest,
    ApiErrorResponse,
    ApiSuccessResponse,
    BarcodeLookupRequest,
    LlmChatRequest,
    ManualIngestRequest,
    ManualRagQueryRequest,
    ManualStructuredAnalyzeRequest,
)
from ..services import llm as llm_service
from ..services import agentarts
from ..services import state as runtime
from ..services import storage as storage_service
from ..services.api_response import error_response, success_response

router = APIRouter(tags=["manual"])
ERROR_RESPONSES = {
    400: {"model": ApiErrorResponse},
    404: {"model": ApiErrorResponse},
    503: {"model": ApiErrorResponse},
}

_ZH_STOP_CHARS = set("的了在是和与或怎么如何请问什么哪个可以需要操作使用说明书设备这个按键功能一下吗呢")

PRESET_MANUAL_LIBRARY: List[Dict[str, Any]] = [
    {
        "key": "joyoung_rice_cooker",
        "barcodes": ["6922266400018", "jyf-40fs69", "40fs69"],
        "aliases": ["九阳", "电饭煲", "joyoung", "rice_cooker", "f-40fs69"],
        "device_name": "九阳智能电饭煲 JYF-40FS69",
        "controls": [
            {
                "module": "烹饪模式区",
                "control": "柴火饭/精煮键",
                "steps": [
                    "内胆淘米加水至对应水位线，擦干内胆底部水渍后放入机身。",
                    "合紧上盖直至听到卡扣锁止声。",
                    "点击“功能选择”切换至“柴火饭”指示灯闪烁，按下“开始/精煮键”启动烹饪。",
                ],
                "description": "高精度分段控温煮饭模式，适合日常白米与香米烹饪。",
                "spatial_description": "位于正面触控面板中央偏右的主启动按键区域，图标为米饭/火焰标识。",
                "anchor_ref": "anchor_rice_cook_start",
                "page_no": 1,
                "confidence": 0.96,
            },
            {
                "module": "预约控制区",
                "control": "预约定时键",
                "steps": [
                    "先选择所需烹饪模式（如柴火饭、煲汤、杂粮粥）。",
                    "按下“预约定时键”，通过“+/-”或连续短按调整完成时间（支持 0.5~24 小时）。",
                    "确认时间后按下“开始”键，面板进入倒计时预约状态。",
                ],
                "description": "设定饭菜自动完成时间，注意夏季高温食材预约不宜超过 8 小时。",
                "spatial_description": "位于控制面板左侧闹钟图标处，紧邻功能选择键。",
                "anchor_ref": "anchor_rice_timer",
                "page_no": 2,
                "confidence": 0.94,
            },
            {
                "module": "烹饪模式区",
                "control": "功能选择键",
                "steps": [
                    "在待机状态下短按“功能选择键”，依次循环切换柴火饭、快煮、杂粮粥、煲汤、蛋糕模式。",
                    "选中目标模式后，指示灯亮起并显示默认烹饪时长。",
                ],
                "description": "用于在多类默认烹饪菜单间循环切换。",
                "spatial_description": "位于数码显示屏下方左侧第一枚主菜单选择触控键。",
                "anchor_ref": "anchor_rice_menu",
                "page_no": 2,
                "confidence": 0.93,
            },
            {
                "module": "电源与保温区",
                "control": "保温/取消键",
                "steps": [
                    "烹饪过程中如需中止当前程序，长按或轻触“保温/取消键”即可返回待机。",
                    "待机状态下短按可立即进入 65°C 自动保温状态，防止米饭变凉。",
                ],
                "description": "兼具紧急停止当前加热与快速开启恒温保温功能。",
                "spatial_description": "位于面板最右侧边缘区域，标识为“取消/保温”。",
                "anchor_ref": "anchor_rice_cancel",
                "page_no": 3,
                "confidence": 0.95,
            },
            {
                "module": "安全与结构区",
                "control": "开盖按钮与可拆洗蒸汽阀",
                "steps": [
                    "安全警示：煮饭或刚结束加热时蒸汽阀温度极高，切勿用手或面部靠近排气孔。",
                    "开盖时请正按顶部“开盖按钮”，待内部蒸汽散尽后再端出内胆。",
                    "待冷却后逆时针旋转即可取下可拆洗蒸汽阀进行清水冲洗。",
                ],
                "description": "控制上盖开启与排气泄压，每次使用后建议清洗防溢堵。",
                "spatial_description": "开盖按钮位于电饭煲前额斜面上沿；蒸汽阀位于顶盖后部圆形排气盖位置。",
                "anchor_ref": "anchor_rice_lid",
                "page_no": 4,
                "confidence": 0.92,
            },
        ],
    },
    {
        "key": "robam_oven",
        "barcodes": ["6930152800701", "r070a", "robam-r070a"],
        "aliases": ["老板", "烤箱", "嵌入式烤箱", "robam", "oven", "r070a"],
        "device_name": "老板嵌入式烤箱 R070A",
        "controls": [
            {
                "module": "加热模式区",
                "control": "模式选择旋钮",
                "steps": [
                    "根据食材顺时针旋转左侧“模式选择旋钮”选择上烤、上下烤、热风循环或解冻模式。",
                    "烘焙戚风或面包推荐选择“上下烤+热风循环”以保证受热均匀。",
                ],
                "description": "切换烤箱加热管组合与风扇协同工作模式。",
                "spatial_description": "位于烤箱前控制面板最左侧的第一颗机械/触控旋钮。",
                "anchor_ref": "anchor_oven_mode",
                "page_no": 1,
                "confidence": 0.95,
            },
            {
                "module": "温控区",
                "control": "温度调节旋钮",
                "steps": [
                    "旋转“温度调节旋钮”，在 40°C~250°C 区间设定目标烘烤温度。",
                    "建议先空箱预热 10 分钟至提示音后再放入烤盘，严禁将密封容器直接放入高温腔体。",
                ],
                "description": "精确调节烤箱内腔目标温度（支持独立上下管温差控制）。",
                "spatial_description": "位于中央液晶屏左侧或右侧的带温度刻度旋钮。",
                "anchor_ref": "anchor_oven_temp",
                "page_no": 2,
                "confidence": 0.94,
            },
            {
                "module": "时间与确认区",
                "control": "时间调节与启动/暂停键",
                "steps": [
                    "设定模式与温度后，通过“时间旋钮”设定烘烤分钟数。",
                    "轻触“启动/暂停键”开始预热和计时；中途如需翻面可轻按暂停并戴隔热手套拉出烤网。",
                ],
                "description": "控制倒计时长与随时启停烘烤任务。",
                "spatial_description": "位于右侧操作区，带有三角形播放/双竖线暂停标识。",
                "anchor_ref": "anchor_oven_start",
                "page_no": 3,
                "confidence": 0.95,
            },
            {
                "module": "安全与照明区",
                "control": "炉灯/童锁键",
                "steps": [
                    "短按“炉灯/童锁键”点亮内部耐高温照明灯，方便观察上色程度。",
                    "长按 3 秒开启或解除童锁，锁定面板防止儿童误触高温程序。",
                ],
                "description": "提供腔内照明监控与防误触童锁保护。",
                "spatial_description": "位于面板右下角灯泡/锁具双符号按键。",
                "anchor_ref": "anchor_oven_lock",
                "page_no": 4,
                "confidence": 0.92,
            },
        ],
    },
    {
        "key": "mech_keyboard",
        "barcodes": ["6971829300872", "k87-rgb", "k87"],
        "aliases": ["机械键盘", "键盘", "keyboard", "k87", "rgb"],
        "device_name": "三模机械键盘 K87-RGB",
        "controls": [
            {
                "module": "组合功能区",
                "control": "Fn 多功能组合键",
                "steps": [
                    "按住右下角“Fn”键同时点按对应组合键可触发系统快捷键、灯效与蓝牙通道切换。",
                    "Fn+Q/W/E 长按 3 秒进入蓝牙通道 1/2/3 配对模式，指示灯快闪即可连接设备。",
                ],
                "description": "核心组合扩展触发键，所有系统切换、无线配对与背光调节均依赖该键。",
                "spatial_description": "位于键盘最底行右侧空格键右侧第二个按键，印有 Fn 字符。",
                "anchor_ref": "anchor_kb_fn",
                "page_no": 1,
                "confidence": 0.96,
            },
            {
                "module": "背光控制区",
                "control": "PgUp / 灯效切换键",
                "steps": [
                    "按住 Fn + PgUp 可在 18 种预设 RGB 背光动画间循环切换。",
                    "按住 Fn + 上/下方向键调节背光亮度，Fn + 左/右方向键调节流光速度。",
                ],
                "description": "管理 RGB 背光模式、单色切换及亮度等级。",
                "spatial_description": "位于键盘右侧编辑键区顶部第二排右侧位置。",
                "anchor_ref": "anchor_kb_pgup",
                "page_no": 2,
                "confidence": 0.93,
            },
            {
                "module": "防误触区",
                "control": "Win 锁止键 (Fn+Win)",
                "steps": [
                    "游戏模式下按 Fn + 左 Win 键锁定 Windows 徽标键，防止全屏游戏意外切出桌面。",
                    "再次按下 Fn + 左 Win 键即可恢复窗口菜单快捷键功能。",
                ],
                "description": "锁定/解锁左 Win 系统键。",
                "spatial_description": "位于键盘左下角 Ctrl 与 Alt 按键之间。",
                "anchor_ref": "anchor_kb_win",
                "page_no": 2,
                "confidence": 0.92,
            },
            {
                "module": "连接模式区",
                "control": "三模连接拨杆",
                "steps": [
                    "将机身拨杆拨至 2.4G 挡位并插入接收器，或拨至 BT 挡位使用蓝牙。",
                    "拨至中间 USB 挡位并连接 Type-C 数据线，可同时边充电边使用有线低延迟模式。",
                ],
                "description": "在蓝牙、2.4G 无线与 USB 有线模式间物理切换。",
                "spatial_description": "位于键盘顶侧边框左侧边缘拨动开关处。",
                "anchor_ref": "anchor_kb_switch",
                "page_no": 3,
                "confidence": 0.94,
            },
        ],
    },
    {
        "key": "espresso_machine",
        "barcodes": ["6940011205003", "cf-500"],
        "aliases": ["咖啡机", "意式咖啡机", "coffee", "cf-500"],
        "device_name": "全自动意式咖啡机 CF-500",
        "controls": [
            {
                "module": "电源区",
                "control": "电源/预热键",
                "steps": [
                    "向水箱注入纯净水并装好咖啡豆，按下正面“电源/预热键”。",
                    "指示灯闪烁约 45 秒完成锅炉预热，常亮后即可萃取咖啡。",
                ],
                "description": "控制整机通断电与开机自动冲洗预热。",
                "spatial_description": "位于正面面板左上角圆形电源图标按键。",
                "anchor_ref": "anchor_coffee_power",
                "page_no": 1,
                "confidence": 0.95,
            },
            {
                "module": "萃取区",
                "control": "单杯/双杯浓缩键",
                "steps": [
                    "放置咖啡杯于出液口下方，调节出液嘴高度贴近杯沿。",
                    "点击“单杯”或“双杯”浓缩键，机器自动研磨粉饼并完成 9Bar 压力萃取。",
                ],
                "description": "一键萃取单份（35ml）或双份（70ml）意式浓缩。",
                "spatial_description": "位于面板正中上方两颗带咖啡杯图示的触控键。",
                "anchor_ref": "anchor_coffee_shot",
                "page_no": 2,
                "confidence": 0.94,
            },
            {
                "module": "奶泡区",
                "control": "蒸汽打奶泡旋钮",
                "steps": [
                    "将冷藏全脂牛奶倒入拉花缸至三分之一高度，蒸汽棒斜插入液面下约 1cm。",
                    "逆时针打开侧面“蒸汽旋钮”，听到均匀“嘶嘶”进气声打发绵密奶泡；完成后及时旋紧并用湿布擦净蒸汽棒防奶渍结块。",
                ],
                "description": "手动控制干蒸汽输出强度；警告：工作后金属蒸汽棒高温烫手，勿直接触碰。",
                "spatial_description": "位于机器右侧边壁上方的旋转手柄及下方不锈钢蒸汽管。",
                "anchor_ref": "anchor_coffee_steam",
                "page_no": 3,
                "confidence": 0.93,
            },
        ],
    },
]


def tokenize_zh_en(text: str) -> Set[str]:
    """中英文混合轻量分词：英文词 + 中文去停用单字 + 中文连续字符二元组 (2-gram)。"""
    raw = (text or "").lower()
    tokens: Set[str] = set()
    for word in re.findall(r"[a-z0-9_]+", raw):
        if word:
            tokens.add(word)
    for zh_run in re.findall(r"[\u4e00-\u9fff]+", raw):
        chars = [ch for ch in zh_run if ch not in _ZH_STOP_CHARS]
        for ch in chars:
            tokens.add(ch)
        if len(zh_run) >= 2:
            for i in range(len(zh_run) - 1):
                bg = zh_run[i : i + 2]
                if not all(c in _ZH_STOP_CHARS for c in bg):
                    tokens.add(bg)
    return tokens


def _match_preset_manual(hint_text: str) -> Optional[Dict[str, Any]]:
    norm = (hint_text or "").strip().lower()
    if not norm:
        return None
    for preset in PRESET_MANUAL_LIBRARY:
        for code in preset.get("barcodes", []):
            if code.lower() == norm or code.lower() in norm:
                return preset
        for alias in preset.get("aliases", []):
            if alias.lower() in norm:
                return preset
    return None


def _clean_device_title(display_name: str, fallback: str = "智能设备") -> str:
    raw = (display_name or "").strip()
    if not raw or raw.startswith("manual_"):
        return fallback
    raw = re.sub(r"\.(pdf|png|jpe?g|webp|mp4|txt)$", "", raw, flags=re.IGNORECASE)
    return raw[:40].strip() or fallback


def parse_manual_text_locally(
    display_name: str,
    raw_text: str,
    barcode: str = "",
) -> Dict[str, Any]:
    """当外部 LLM 未配置或请求失败时，基于中文文本规则解析或匹配预置标准库生成结构化知识。"""
    text = (raw_text or "").replace("\r\n", "\n").strip()
    hint_bundle = f"{barcode} {display_name} {text[:300]}".strip()

    # 若文本为空（如纯图像/视频但云端 VLM 不可用）或明确命中标准设备别名/条码，优先匹配标准库
    preset = _match_preset_manual(f"{barcode} {display_name}")
    if preset and not text and os.environ.get("TECHROUTE_ENABLE_DEMO_MANUALS") == "1":
        controls = [dict(c) for c in preset["controls"]]
        return {"device_name": preset["device_name"], "controls": controls, "page_count": len(controls), "fallback_mode": "preset_library"}

    if text:
        lines = [ln.strip() for ln in re.split(r"[\n。；;]+", text) if ln.strip()]
        detected_device = _clean_device_title(display_name, fallback="")
        if not detected_device:
            for ln in lines[:4]:
                if len(ln) <= 32 and re.search(r"(说明书|手册|指南|机|煲|箱|键盘|器)", ln):
                    detected_device = re.sub(r"(使用说明书|操作指南|用户手册|说明书)$", "", ln).strip() or ln
                    break
        if not detected_device:
            preset_from_text = _match_preset_manual(text[:240])
            detected_device = preset_from_text["device_name"] if preset_from_text else "已导入设备"

        controls: List[Dict[str, Any]] = []
        safety_notes: List[str] = [
            ln for ln in lines if re.search(r"(注意|警告|切勿|严禁|禁止|小心|烫伤|安全)", ln)
        ]

        # 从文本中提取带按键/旋钮/功能/步骤线索的条目
        candidates = []
        for idx, ln in enumerate(lines):
            if re.search(r"(键|按钮|开关|旋钮|拨杆|模式|步骤|预约|定时|清洗|启动|暂停|保温)", ln):
                candidates.append((idx, ln))

        seen_names: Set[str] = set()
        for c_idx, (line_idx, ln) in enumerate(candidates):
            # 尝试提取短控件名
            m = re.search(r"([A-Za-z0-9/\+\-\u4e00-\u9fff]{1,12}(?:键|按钮|开关|旋钮|拨杆|模式|功能|阀))", ln)
            ctrl_name = m.group(1) if m else ""
            if not ctrl_name:
                m2 = re.match(r"^(?:\d+[.、]|[一二三四五六七八九十]+[、.]|【([^】]+)】)\s*(.+)$", ln)
                ctrl_name = (m2.group(1) or m2.group(2))[:12] if m2 else ln[:12]
            ctrl_name = re.sub(r"^(?:按下|点击|旋转|使用|设备有|以及|本|该|按|先|或|与|和)", "", ctrl_name).strip()
            if len(ctrl_name) < 2 or ctrl_name in seen_names:
                continue
            seen_names.add(ctrl_name)

            # 收集相邻 1~2 句作为步骤和说明
            steps = [ln]
            for next_i in range(line_idx + 1, min(len(lines), line_idx + 3)):
                if any(other_idx == next_i for other_idx, _ in candidates):
                    break  # Do not turn the next control's instructions into this control's steps.
                nxt = lines[next_i]
                if len(nxt) > 4 and nxt not in steps:
                    steps.append(nxt)
            if safety_notes and len(controls) == 0:
                steps.append(f"安全提醒：{safety_notes[0]}")

            module = "安全提示区" if re.search(r"(注意|警告|安全|清洗|阀|童锁)", ln) else ("核心控制区" if c_idx < 3 else "功能调节区")
            controls.append(
                {
                    "module": module,
                    "control": ctrl_name,
                    "steps": steps[:4],
                    "description": ln,
                    "spatial_description": f"位于{detected_device}操作面板，对应“{ctrl_name}”标识区域。",
                    "anchor_ref": f"anchor_{len(controls) + 1}",
                    "page_no": 0,  # Flat text has no preserved PDF page boundaries.
                    "confidence": 0.85,
                }
            )
            if len(controls) >= 8:
                break

        # 如果抽取到的控件不足，但整句中可补充通用条目或命中预置设备
        if not controls:
            preset_hit = _match_preset_manual(hint_bundle)
            if preset_hit and os.environ.get("TECHROUTE_ENABLE_DEMO_MANUALS") == "1":
                return {
                    "device_name": preset_hit["device_name"],
                    "controls": [dict(c) for c in preset_hit["controls"]],
                    "page_count": len(preset_hit["controls"]),
                    "fallback_mode": "preset_library",
                }
            controls.append(
                {
                    "module": "基础操作",
                    "control": "主控制功能",
                    "steps": lines[:4] or ["请查看说明书正文章节并按指引操作。"],
                    "description": text[:200],
                    "spatial_description": f"位于{detected_device}主控制界面区域。",
                    "anchor_ref": "anchor_1",
                    "page_no": 0,
                    "confidence": 0.78,
                }
            )
        return {
            "device_name": detected_device,
            "controls": controls,
            "page_count": 0,
            "fallback_mode": "local_text_parser",
        }

    # 无文本且未命中预设设备时的通用降级结构
    title = _clean_device_title(display_name, fallback="待补充说明书设备")
    return {
        "device_name": title,
        "controls": [
            {
                "module": "快速上手",
                "control": "电源与启动控制",
                "steps": [
                    f"已接收《{title}》图像/视频素材，当前后端未检测到有效文本层且云端多模态服务不可用。",
                    "请在 App“设置”中填写有效的硅基流动/大模型 API Key 后重新解析，或导入包含文字层的 PDF。",
                ],
                "description": f"{title} 基础引导项（待云端 VLM 模型解析补全细节）",
                "spatial_description": "设备正面主要开关/按键面板区",
                "anchor_ref": "anchor_1",
                "page_no": 1,
                "confidence": 0.6,
            }
        ],
        "page_count": 1,
        "fallback_mode": "diagnostic_placeholder",
    }


def _save_manual_bundle(manual_id: str, display_name: str, knowledge: dict, extra: Optional[dict] = None) -> dict:
    chunks = build_retrieval_chunks(knowledge)
    payload: Dict[str, Any] = {
        "manual_id": manual_id,
        "display_name": display_name,
        "knowledge": knowledge,
        "chunks": chunks,
        "created_at": runtime.now_ms(),
    }
    if extra:
        payload.update(extra)
    storage_service.save_json(storage_service.MANUAL_DIR / f"{manual_id}.json", payload)
    storage_service.save_json(storage_service.QA_DIR / f"{manual_id}.json", payload)
    return payload


def _build_local_rag_answer(query: str, selected: List[dict]) -> str:
    if not selected:
        return "当前说明书索引中没有匹配到相关操作条目，请尝试换个关键词或导入更完整的说明书内容。"
    parts: List[str] = [f"根据说明书检索结果（命中 {len(selected)} 条相关说明），为您整理如下操作指引："]
    for i, ch in enumerate(selected[:3], start=1):
        ctrl = ch.get("control") or "相关部件"
        text = ch.get("text") or ""
        # 从拼接文本中提取 steps 或 description
        steps_m = re.search(r"steps:(.*)$", text)
        desc_m = re.search(r"description:(.*?)(?:\s+spatial:|\s+steps:|$)", text)
        desc = desc_m.group(1).strip() if desc_m else ""
        steps_raw = steps_m.group(1).strip() if steps_m else ""
        steps = [s.strip() for s in steps_raw.split("|") if s.strip()]
        block = f"\n{i}. 【{ctrl}】"
        if desc and desc not in steps:
            block += f" {desc}"
        if steps:
            block += "\n" + "\n".join(f"   - 步骤{j}: {s}" for j, s in enumerate(steps, start=1))
        parts.append(block)
    return "\n".join(parts).strip()


def _find_latest_qa_index() -> Optional[dict]:
    files = sorted(storage_service.QA_DIR.glob("*.json"), key=lambda p: p.stat().st_mtime, reverse=True)
    for f in files:
        obj = storage_service.load_json(f)
        if isinstance(obj, dict) and obj.get("chunks"):
            return obj
    return None


@router.post("/v1/manual/structured/analyze", response_model=ApiSuccessResponse, responses=ERROR_RESPONSES)
def analyze_manual_structured(request: ManualStructuredAnalyzeRequest):
    ing = ManualIngestRequest(
        display_name=request.display_name or "manual",
        mime_type=request.mime_type,
        data_url=request.data_url,
        pdf_text=request.pdf_text,
        use_llm=True,
    )
    knowledge = build_manual_knowledge(ing)
    if knowledge.get("fallback_mode") == "diagnostic_placeholder":
        return error_response(503, "manual_not_parsed", "未解析到说明书内容，请导入文字 PDF 或配置视觉模型。")
    fallback = bool(knowledge.get("fallback_mode"))
    return success_response({"knowledge": knowledge, "fallback": fallback})


@router.post("/v1/llm/chat/completions", response_model=ApiSuccessResponse, responses={503: {"model": ApiErrorResponse}})
def llm_chat_completions(request: LlmChatRequest):
    payload = {"model": request.model or llm_service.llm_model, "temperature": request.temperature, "messages": request.messages}
    result = llm_service.call_llm_raw(payload)
    if result is None:
        return error_response(503, "llm_unavailable", "LLM service is unavailable.", llm_service.last_llm_error)
    return success_response(result)


@router.post("/v1/andesvl/chat/completions", response_model=ApiSuccessResponse, responses={503: {"model": ApiErrorResponse}})
def andesvl_chat_completions(payload: AndesVlChatRequest):
    """兼容历史对话路径：优先透传外部 LLM/VLM，不可用时自动降级为最新说明书本地中文 RAG 检索作答。"""
    req_payload = {
        "model": payload.model or llm_service.llm_model,
        "temperature": float(payload.temperature),
        "messages": payload.messages,
    }
    result = llm_service.call_llm_raw(req_payload)
    if result is not None:
        return success_response(result)

    # 提取最后一条用户问题做本地 RAG 兜底回答
    last_user_text = ""
    for msg in reversed(payload.messages or []):
        if isinstance(msg, dict) and msg.get("role") == "user":
            content = msg.get("content", "")
            if isinstance(content, list):
                last_user_text = " ".join(p.get("text", "") for p in content if isinstance(p, dict))
            else:
                last_user_text = str(content)
            break

    idx_obj = _find_latest_qa_index()
    if idx_obj is not None and last_user_text.strip():
        selected = search_chunks(idx_obj.get("chunks", []), last_user_text, top_k=4)
        fallback_answer = _build_local_rag_answer(last_user_text, selected)
        return success_response(
            {
                "id": f"local-rag-{uuid.uuid4().hex[:8]}",
                "choices": [{"index": 0, "message": {"role": "assistant", "content": fallback_answer}}],
                "fallback": True,
            }
        )

    return error_response(503, "llm_unavailable", "LLM service is unavailable.", llm_service.last_llm_error)


@router.post("/v2/manual/ingest", response_model=ApiSuccessResponse, responses=ERROR_RESPONSES)
def v2_manual_ingest(request: ManualIngestRequest):
    task_id = str(uuid.uuid4())
    manual_id = str(uuid.uuid4())
    runtime.create_task(
        runtime.TASK_TYPE_MANUAL_INGEST,
        task_id,
        {
            "task_id": task_id,
            "manual_id": manual_id,
            "status": "queued",
            "state": "queued",
            "created_at": runtime.now_ms(),
            "updated_at": runtime.now_ms(),
        },
    )

    def _run():
        runtime.update_task(task_id, {"status": "running", "state": "running"})
        try:
            knowledge = build_manual_knowledge(request)
            if os.environ.get("TECHROUTE_BACKEND_MODE") == "full" and request.use_llm and knowledge.get("fallback_mode"):
                raise ValueError("视觉模型未解析出说明书内容。请检查模型服务，或上传文字清晰的说明书。")
            if knowledge.get("fallback_mode") == "diagnostic_placeholder":
                raise ValueError("未解析到说明书内容，请导入有文字层的 PDF 或配置视觉模型后重试。")
            _save_manual_bundle(
                manual_id=manual_id,
                display_name=request.display_name,
                knowledge=knowledge,
                extra={"barcode": request.barcode} if request.barcode else None,
            )
            runtime.update_task(
                task_id,
                {
                    "status": "succeeded",
                    "state": "done",
                    "result": {"manual_id": manual_id, "knowledge": knowledge},
                },
            )
        except Exception as e:
            runtime.update_task(task_id, {"status": "failed", "state": "error", "error": str(e)[:600]})

    runtime.executor.submit(_run)
    return success_response({"task_id": task_id, "manual_id": manual_id, "status": "queued"})


@router.get("/v2/manual/ingest/{task_id}", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
def v2_manual_ingest_status(task_id: str):
    t = runtime.get_task_by_type(task_id, runtime.TASK_TYPE_MANUAL_INGEST)
    if t is None:
        return error_response(404, "manual_ingest_task_not_found", "Manual ingest task not found.", f"task_id={task_id}")
    return success_response(t)


@router.get("/v2/manual/knowledge/{manual_id}", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
def v2_manual_knowledge(manual_id: str):
    path = storage_service.record_path(storage_service.MANUAL_DIR, manual_id, ".json")
    payload = storage_service.load_json(path) if path else None
    if payload is None:
        return error_response(404, "manual_knowledge_not_found", "Manual knowledge not found.", f"manual_id={manual_id}")
    return success_response({"manual_id": manual_id, "found": True, "knowledge": payload.get("knowledge", {}), "chunks": payload.get("chunks", [])})


@router.post("/v2/manual/lookup_barcode", response_model=ApiSuccessResponse, responses={400: {"model": ApiErrorResponse}, 404: {"model": ApiErrorResponse}})
def v2_manual_lookup_barcode(request: BarcodeLookupRequest):
    """查找已导入说明书；演示库仅在显式启用时使用，未知条码不编造操作步骤。"""
    raw_value = (request.raw_value or "").strip()
    if not raw_value:
        return error_response(400, "barcode_empty", "raw_value is required.")

    norm = raw_value.lower()
    # 1) 检查已持久化说明书（优先匹配完全相同的 barcode 或设备名）
    for f in sorted(storage_service.MANUAL_DIR.glob("*.json"), key=lambda p: p.stat().st_mtime, reverse=True):
        existing = storage_service.load_json(f)
        if not isinstance(existing, dict):
            continue
        k = existing.get("knowledge", {})
        if not isinstance(k, dict):
            continue
        if k.get("source") in {"barcode_auto_created", "preset_barcode_library"} and os.environ.get("TECHROUTE_ENABLE_DEMO_MANUALS") != "1":
            continue
        saved_code = str(existing.get("barcode") or "").strip().lower()
        dev_name = str(k.get("device_name") or "").strip().lower()
        if (saved_code and saved_code == norm) or (dev_name and dev_name == norm):
            return success_response(
                {
                    "manual_id": existing.get("manual_id", f.stem),
                    "source": "stored_library",
                    "knowledge": k,
                    "chunks": existing.get("chunks", []),
                }
            )

    # 2) 匹配标准演示设备库
    preset = _match_preset_manual(f"{raw_value} {request.device_hint or ''}")
    if preset is not None and os.environ.get("TECHROUTE_ENABLE_DEMO_MANUALS") == "1":
        manual_id = str(uuid.uuid5(uuid.NAMESPACE_DNS, f"techroute.preset.{preset['key']}"))
        knowledge = {
            "device_name": preset["device_name"],
            "controls": [dict(c) for c in preset["controls"]],
            "page_count": len(preset["controls"]),
            "source": "preset_barcode_library",
        }
        saved = _save_manual_bundle(manual_id, preset["device_name"], knowledge, extra={"barcode": raw_value})
        return success_response(
            {
                "manual_id": manual_id,
                "source": "preset_library",
                "knowledge": knowledge,
                "chunks": saved["chunks"],
            }
        )

    # A code is an identifier, not evidence of controls or operating instructions.
    return error_response(404, "manual_not_found", "未找到该设备说明书，请上传原厂说明书后再使用操作引导。")


@router.post("/v2/manual/rag/query", response_model=ApiSuccessResponse, responses=ERROR_RESPONSES)
def v2_manual_rag_query(payload: ManualRagQueryRequest):
    started = time.monotonic()
    request_id = uuid.uuid4().hex
    manual_id = str(payload.manual_id or "").strip()
    query = str(payload.query or "").strip()
    top_k = int(payload.top_k or 5)
    if not manual_id or not query:
        return error_response(400, "manual_id_or_query_missing", "manual_id and query are required.")
    index_path = storage_service.record_path(storage_service.QA_DIR, manual_id, ".json")
    index = storage_service.load_json(index_path) if index_path else None
    if index is None:
        return error_response(404, "manual_index_not_found", "Manual QA index not found.", f"manual_id={manual_id}")
    if (index.get("knowledge") or {}).get("source") in {"barcode_auto_created", "preset_barcode_library"} and os.environ.get("TECHROUTE_ENABLE_DEMO_MANUALS") != "1":
        return error_response(400, "unverified_manual", "这份档案来自旧版演示数据，请重新导入真实说明书。")
    if os.environ.get("TECHROUTE_QA_PROVIDER", "local") == "local_agents":
        from ..services.local_agents import run
        return success_response(run(query, manual_id, use_model=os.environ.get("TECHROUTE_LOCAL_AGENT_USE_MODEL", "1") == "1"))
    chunks = index.get("chunks", [])
    selected = search_chunks(chunks, query, top_k=max(1, top_k))
    trace = [{"component": "backend", "step": "manual_retrieval", "status": "succeeded",
              "evidence_count": len(selected), "latency_ms": round((time.monotonic()-started)*1000)}]
    context_text = "\n".join(f"- control={c.get('control','')} page={c.get('page_no',0)} text={c.get('text','')[:420]}" for c in selected)
    citations = [{"chunk_id": c.get("id"), "control": c.get("control"), "page_no": c.get("page_no"), "text": c.get("text", "")} for c in selected]
    if agentarts.enabled():
        try:
            result = agentarts.invoke(query, manual_id, context_text)
        except agentarts.AgentArtsError as exc:
            return error_response(503, str(exc), "AgentArts 调用未完成，请检查已发布工作流与后端配置。")
        # These are supplied evidence, not a claim the model actually cited every item.
        return success_response({**result, "citations": [], "evidence": citations,
                                 "matched_control": "", "manual_id": manual_id,
                                 "trace": trace + [{"component": "agentarts", "step": "published_workflow",
                                     "status": "succeeded", "execution_id": result["execution_id"],
                                     "latency_ms": result.get("latency_ms")} ]})
    prompt = {
        "model": payload.model or llm_service.llm_model,
        "temperature": float(payload.temperature),
        "messages": [
            {"role": "system", "content": "你是智能说明书问答助手。必须严格依据检索上下文回答操作步骤和注意事项；若上下文未提及某些细节，请明确说明。"},
            {"role": "user", "content": f"用户问题：{query}\n检索上下文：\n{context_text}"},
        ],
    }
    reply = llm_service.call_llm_raw(prompt) if selected and llm_service.is_configured() else None
    answer = llm_service.extract_text_from_response(reply)
    provider = "external_llm" if answer else "local_retrieval"
    fallback_reason = "model_unavailable" if selected and llm_service.is_configured() and not answer else None
    if not answer:
        answer = _build_local_rag_answer(query, selected)
    citations = [{"chunk_id": c.get("id"), "control": c.get("control"), "page_no": c.get("page_no"), "text": c.get("text", "")} for c in selected]
    matched_control = selected[0].get("control", "") if selected else ""
    return success_response({"answer": answer.strip(), "citations": citations, "matched_control": matched_control, "manual_id": manual_id,
                             "provider": provider, "fallback_reason": fallback_reason,
                             "request_id": request_id, "latency_ms": round((time.monotonic()-started)*1000),
                             "trace": trace + [{"component": "backend", "step": provider, "status": "succeeded",
                                                "fallback_reason": fallback_reason}]})


def _collect_image_data_urls(request: ManualIngestRequest) -> List[str]:
    urls: List[str] = []
    candidates: List[str] = []
    if request.data_url and "," in request.data_url:
        candidates.append(request.data_url)
    for item in request.image_data_urls or []:
        if item and "," in item and item not in candidates:
            candidates.append(item)
    for raw_url in candidates[:6]:
        try:
            _, b64 = raw_url.split(",", 1)
            img = storage_service.decode_b64_to_pil(b64)
            urls.append(storage_service.encode_pil_to_b64(img, fmt="JPEG"))
        except Exception:
            continue
    return urls


def build_manual_knowledge(request: ManualIngestRequest) -> dict:
    if not (request.pdf_text or "").strip() and _collect_image_data_urls(request) and not (request.use_llm and llm_service.is_configured()):
        raise ValueError("图片、扫描版 PDF 和视频说明书需要配置可用的视觉模型。当前未配置；请先导入有文字层的 PDF，或配置视觉模型后重试。")
    pages: List[Dict[str, Any]] = []
    if request.pdf_text and request.pdf_text.strip():
        chunks = [x.strip() for x in re.split(r"\n\s*\n", request.pdf_text) if x.strip()]
        if not chunks:
            chunks = [request.pdf_text.strip()]
        for i, chunk in enumerate(chunks, start=1):
            pages.append({"page_no": i, "text": chunk[:8000], "image_b64": None})

    for img_b64 in _collect_image_data_urls(request):
        pages.append({"page_no": len(pages) + 1, "text": "", "image_b64": img_b64})

    pages = pages[: request.max_pages]

    all_controls: List[Dict[str, Any]] = []
    detected_device = _clean_device_title(request.display_name, fallback="")

    if request.use_llm and llm_service.is_configured():
        for p in pages:
            content_blocks: List[Dict[str, Any]] = [
                {
                    "type": "text",
                    "text": f"设备提示名称：{request.display_name}。第{p['page_no']}页说明书内容：{p['text'][:5000]}",
                }
            ]
            if p.get("image_b64"):
                content_blocks.append(
                    {"type": "image_url", "image_url": {"url": f"data:image/jpeg;base64,{p['image_b64']}"}}
                )
            page_prompt = {
                "model": llm_service.vlm_model if p.get("image_b64") else llm_service.llm_model,
                "temperature": 0.1,
                "messages": [
                    {
                        "role": "system",
                        "content": '你是说明书结构化解析引擎。只输出JSON，不要解释。{"device_name":"","controls":[{"module":"","control":"","steps":[""],"description":"","spatial_description":"","anchor_ref":"","confidence":0.0}]}',
                    },
                    {"role": "user", "content": content_blocks},
                ],
            }
            parsed = llm_service.call_llm_structured(page_prompt, timeout_sec=80)
            if not parsed:
                if llm_service.last_llm_error == "http_error status=402":
                    raise ValueError("大模型服务余额或额度不足（HTTP 402），说明书解析未完成。请检查硅基流动账户额度后重试。")
                continue
            dname = str(parsed.get("device_name") or "").strip()
            if dname:
                detected_device = dname
            ctrls = parsed.get("controls") if isinstance(parsed.get("controls"), list) else []
            for i, raw in enumerate(ctrls):
                if isinstance(raw, dict):
                    control = str(raw.get("control") or "").strip()
                    if not control:
                        continue
                    steps = raw.get("steps") if isinstance(raw.get("steps"), list) else [str(raw.get("steps") or "").strip()]
                    steps = [str(s).strip() for s in steps if str(s).strip()] or ["请参考说明书对应章节执行操作"]
                    try:
                        confidence = float(raw.get("confidence", 0.85))
                    except (TypeError, ValueError):
                        confidence = 0.85
                    if not math.isfinite(confidence):
                        confidence = 0.85
                    all_controls.append(
                        {
                            "module": str(raw.get("module") or "通用模块").strip() or "通用模块",
                            "control": control,
                            "steps": steps,
                            "description": str(raw.get("description") or "").strip(),
                            "spatial_description": str(raw.get("spatial_description") or "").strip(),
                            "anchor_ref": str(raw.get("anchor_ref") or f"anchor_{control[:20]}").strip(),
                            "page_no": p["page_no"],
                            "confidence": max(0.0, min(1.0, confidence)),
                        }
                    )

    if not all_controls:
        return parse_manual_text_locally(
            display_name=request.display_name,
            raw_text=request.pdf_text or "",
            barcode=request.barcode or "",
        )

    return {
        "device_name": detected_device or "未知设备",
        "controls": all_controls,
        "page_count": max(1, len(pages)),
    }


def build_retrieval_chunks(knowledge: dict) -> list:
    chunks = []
    for idx, c in enumerate(knowledge.get("controls", []), start=1):
        text = (
            f"module:{c.get('module','')} control:{c.get('control','')} "
            f"description:{c.get('description','')} spatial:{c.get('spatial_description','')} "
            f"steps:{' | '.join(c.get('steps', []))}"
        )
        chunks.append(
            {
                "id": f"chunk_{idx}",
                "text": text,
                "control": c.get("control", ""),
                "anchor_ref": c.get("anchor_ref", ""),
                "page_no": c.get("page_no", 0),
            }
        )
    return chunks


def search_chunks(chunks: list, query: str, top_k: int = 5) -> list:
    """中英文混合检索：二元组加权 + 单字/英文词加权 + 控件名称精确命中加权。"""
    q_tokens = tokenize_zh_en(query)
    q_bigrams = {t for t in q_tokens if len(t) == 2 and "\u4e00" <= t[0] <= "\u9fff"}
    q_lower = (query or "").lower()
    scored: List[Tuple[float, int, dict]] = []
    for idx, ch in enumerate(chunks):
        if not isinstance(ch, dict):
            continue
        ch_text = ch.get("text", "")
        t_tokens = tokenize_zh_en(ch_text)
        overlap = q_tokens & t_tokens
        bg_hits = len(overlap & q_bigrams)
        uni_hits = len(overlap) - bg_hits
        # A shared single character (电 in 电压/电源, 风 in 滤芯换风)
        # is not sufficient evidence that the manual answers this question.
        word_hits = sum(bool(re.fullmatch(r"[a-z0-9_]+", t)) for t in overlap)
        ctrl_name = str(ch.get("control") or "").strip().lower()
        ctrl_bonus = 4.0 if (ctrl_name and (ctrl_name in q_lower or any(sub in q_lower for sub in re.split(r"[/\s·]+", ctrl_name) if len(sub) >= 2))) else 0.0
        if not (bg_hits or word_hits or ctrl_bonus):
            continue
        score = bg_hits * 2.0 + uni_hits * 1.0 + ctrl_bonus
        scored.append((score, -idx, ch))
    scored.sort(key=lambda x: (x[0], x[1]), reverse=True)
    # No lexical evidence must not become a fabricated match to the first
    # controls in the document (and misleading citations).
    return [x[2] for x in scored[:max(1, min(top_k, 20))] if x[0] > 0]
