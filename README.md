# 灵启解物

赛题二的新增接入、配置边界和实机复测方法见 [AgentArts 接入说明](docs/agentarts-topic2-setup.txt)。本地 `/demo` 可验证说明书导入与问答；只有配置并实际调用已发布工作流后，才能证明 AgentArts 云端接入成功。

本轮修复、真机采集与模型调用的结果见 [赛题二验收记录](docs/topic2-review-2026-11-30.txt)，包含已验证项目、CPU 延迟及尚未验收的功能。

本目录为 2026-11-30 与桌面原版核对后的整合修复版。改动、验证结果和剩余限制见 [整合验收记录](docs/merge-review-2026-11-30.txt)。未配置模型时可先执行 `python -m techroute_backend.smoke_test --in-process --protocol-only` 验证基础接口；这不代表模型精度已验收。

用 Android 手机导入设备说明书、扫码查找设备、对准实物进行实时引导，或从多角度照片生成可旋转的稀疏点云。后端运行在 Windows 电脑上，手机通过 USB 调试连接。

## Windows 快速开始

1. 下载并解压源码。在 Windows x64 上使用 Python 3.11。已有 `codex` 环境时运行下列命令。使用系统 Python 时，将 `conda run -n codex python` 替换为 `py -3.11`。建议先按 [PyTorch 安装说明](https://pytorch.org/get-started/locally/)安装与电脑匹配的一对 PyTorch 和 torchvision，再安装项目依赖。

   ```powershell
   conda run -n codex python -m pip install -r techroute_backend/requirements-full.txt
   ```

2. 从 [SAM 2 官方检查点](https://github.com/facebookresearch/sam2#download-checkpoints)下载 `sam2.1_hiera_small.pt`，放入 `sam2-main/checkpoints/`。需要时可用 `SAM2_CKPT` 指向别处。已在本机通过自检的检查点 SHA-256 如下。

   ```text
   6d1aa6f30de5c92224f8172114de081d104bbd23dd9dc5c58996f0cad5dc4d38
   ```

3. 将 `techroute_backend/.env.example` 复制成同目录的 `.env`。填写使用者自己的 `TECHROUTE_LLM_API_KEY`，按服务商设置支持图片输入的 OpenAI 兼容网关和模型名。电脑端 `.env` 是一键启动版的配置入口。完整模式启动时会发送合成示例图验证视觉模型，导入或定位时也会按所选功能发送相应图像。

4. 双击 `Start-Backend.cmd`。默认选择**完整模式**，会检查 SAM 2.1 权重、视觉模型配置和 PyCOLMAP，预加载 SAM 2.1 并实际验证分割、图片说明书解析和控件定位。缺项时，窗口提供补齐方法，并允许**重试、进入基础模式或退出**。看到 Uvicorn 监听 `127.0.0.1:8000` 后即可连手机。

   ```powershell
   .\Start-Backend.cmd --check             # 仅检查本机依赖和配置
   .\Start-Backend.cmd --mode basic       # 启用基础模式
   .\Start-Backend.cmd --no-gui           # 默认完整模式，失败时输出诊断并退出
   ```

   启动器优先读取 `TECHROUTE_PYTHON`，其次查找 Conda 的 `codex` 环境，再查找系统 Python。若当前机有 Conda、使用的却是另一个 Python，可在启动前把 `TECHROUTE_PYTHON` 指向该环境的 `python.exe`。原端口被占用时可指定 `--port 8001`，手机端转发和连接地址要同步修改。

## 安卓真机连接与验证

手机要求 Android 7.0 或更高。下载 Releases 中的 APK，开启 USB 调试并授权电脑。安装 [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)后，在电脑执行下列命令并核对唯一目标设备。

```powershell
adb devices -l
adb install lingqi-1.0.2-debug.apk
adb reverse --no-rebind tcp:8000 tcp:8000
```

打开 App 的 **我的 → 后端连接 → USB 转发 → 测试连接**，看到完整或基础模式提示后点 **保存并使用**。如果 USB 断开过，重新检查 `adb reverse --list`。

| 模式 | 说明书与追踪 | 3D |
| --- | --- | --- |
| 完整 | 云端视觉解析和控件定位，SAM 2.1 本地分割。可选择本地 MolmoPoint 定位 | 从照片重建彩色稀疏点云。视角匹配失败时返回采集建议 |
| 基础 | 本地文字规则、预置说明书和检索。若 SAM 2.1 权重可用，首次追踪时按需加载 | 已安装 PyCOLMAP 时可离线重建彩色稀疏点云。工具缺失时显示「模板预览」 |

用 [示例说明书](examples/sample-manual.png)检查能否解析出 POWER 和 TIMER 两个按键。实际 3D 测试时选一个纹理丰富、保持静止的小物件，确保光线充足、画面之间重叠，再缓慢环绕拍摄。至少需要四个角度，建议采集 12–36 个清晰视角。成功结果可在 App 中旋转和缩放。

可选的本地控件定位由 [MolmoPoint-8B](https://huggingface.co/allenai/MolmoPoint-8B)提供。按模型卡下载完整快照并配置 `MOLMO_HF_MODEL` 为本地目录，同时设置 `TECHROUTE_ENABLE_LOCAL_MOLMO=1`。该选项需要与模型卡匹配的 Transformers、Accelerate 及足够的内存。图片说明书仍走配置好的云端模型。当前 Windows 验证使用 Python 3.11、RTX 4060 Laptop GPU 和 PyCOLMAP 3.13.0。PyCOLMAP 重建使用 CPU。模型独立下载，源码包体积保持可控。

## 开发与发布

- `app/` 是 Android 客户端，使用 JDK 21、Android SDK 36 和项目自带的 Gradle Wrapper 构建。运行 `.\gradlew.bat assembleDebug testDebugUnitTest`。
- `techroute_backend/` 是后端。基础烟测运行 `python -m techroute_backend.smoke_test --in-process`。完整集成测试运行 `python -m techroute_backend.full_mode_test`，使用本地模拟视觉网关和可重复生成的多视角图像。
- API 规格见 [OpenAPI](contracts/techroute-openapi.json)。发布范围及待审事项见 [发布审查](docs/release-review.md)。

## 接口分组

Manual 相关
- `POST /v1/manual/structured/analyze`：说明书结构化抽取（设备名、控件、步骤等）
- `POST /v2/manual/ingest`：创建说明书入库任务
- `GET /v2/manual/ingest/{task_id}`：查询入库任务状态
- `GET /v2/manual/knowledge/{manual_id}`：获取已入库知识与检索分块
- `POST /v2/manual/rag/query`：基于分块检索和 LLM 生成答案

Reconstruction 相关
- `POST /v1/reconstruction/instantsplat/build`：快速估算式重建结果
- `POST /v2/reconstruction/jobs`：创建重建任务
- `GET /v2/reconstruction/jobs/{task_id}`：查询重建任务状态
- `POST /v2/reconstruction/{reconstruction_id}/render_views`：返回渲染视图（无渲染图时回退原始帧）

Localization 与 QA 相关
- `POST /v2/localization/molmo2/point`：文本提示点定位
- `POST /v2/localization/anchors/build`：多视角观测三角化构建 3D 锚点
- `GET /v2/localization/anchors/{device_id}`：读取设备锚点
- `POST /v2/qa/region`：区域截图 + 检索上下文问答

Realtime 相关
- `POST /v1/tracking/sam2/start`：创建实时追踪会话
- `WS /ws/tracking/{session_id}`：按帧接收追踪结果

状态码约定
- `200` 成功返回
- `400` 请求字段缺失或非法（例如 manual_id/query 为空）
- `404` 资源不存在（task/manual/anchor/index 不存在）
- `409` 资源状态不满足执行条件（例如重建任务没有可用帧）
- `422` FastAPI 参数校验失败

返回结构约定
- HTTP 成功响应统一为 `success/data` 结构
- HTTP 失败响应统一为 `success/error` 结构
- WebSocket 消息维持事件流格式（不套 `success/data`）
