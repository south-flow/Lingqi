# 灵启解物（Lingqi）产品交接说明（v1.0.2）

## 1. 项目定位与核心目录

**灵启解物**是一套“Android 客户端 + Windows 本地 Python 后端”的智能设备说明书原型系统，核心包含：
- 多源说明书导入（图片 / PDF / 视频抽帧）与中文结构化问答（RAG + 区域截图问答）
- 条码/二维码扫描匹配设备说明书与本地设备库持久化
- 摄像头实时 AR 控件高亮引导（云端 VLM / 可选本地 MolmoPoint 定位 + 本地 GPU SAM 2.1 分割跟踪）
- 多角度拍摄并基于 PyCOLMAP 生成可旋转缩放的彩色稀疏 3D 点云与交互锚点

仓库核心目录说明：
- `app/`：Android 客户端源码（Kotlin + Jetpack Compose + CameraX + ML Kit + OkHttp，`minSdk 24` / `targetSdk 36`，版本 `1.0.2` / `versionCode 3`）
- `techroute_backend/`：FastAPI 后端服务（说明书解析、中文 RAG、SAM 2.1 WebSocket 追踪、PyCOLMAP 稀疏重建与锚点定位）
- `sam2-main/sam2/`：集成的 Meta SAM 2.1 推理代码（保留上游 `sam2-main/LICENSE` 与 `sam2-main/LICENSE_cctorch`）
- `Start-Backend.cmd`：Windows 一键启动与运行前置检查入口
- `contracts/techroute-openapi.json`：后端 HTTP 接口 OpenAPI 规格
- `examples/sample-manual.png`：用于验证视觉模型解析功能的示例说明书图片
- `docs/release-review.md`：1.0.2 发布审查与开源许可核对说明

---

## 2. 交付物边界

| 交付内容 | 获取方式 | 说明 |
| :--- | :--- | :--- |
| 完整前后端源码、启动脚本、OpenAPI | **本 GitHub 仓库** | 已清理密钥、本地运行数据、模型权重与历史大文件 |
| Android 调试安装包 `lingqi-1.0.2-debug.apk` | **GitHub Release `v1.0.2` 附件**（附 `SHA256SUMS.txt`） | 当前为 Debug 签名；长期正式分发请替换为正式签名 Keystore |
| SAM 2.1 权重 `sam2.1_hiera_small.pt`（约 176 MiB） | **接手方自行从 Meta 官方下载** | 放入 `sam2-main/checkpoints/`，SHA-256 校验值见 `README.md` |
| 云端大模型 API Key | **接手方自行配置于 `techroute_backend/.env`** | 需支持图片输入的 OpenAI 兼容网关（默认示例为硅基流动 `Qwen2.5-VL-72B-Instruct`） |
| 本地 MolmoPoint-8B（可选） | **非必需，按需自行下载** | 未启用时默认使用云端视觉模型进行控件定位 |

---

## 3. 5 步快速启动（Windows + Android 真机）

1. **准备 Python 环境（Windows x64，Python 3.11，推荐带 NVIDIA CUDA GPU）**：
   - 先按 PyTorch 官方指引安装与本机 CUDA 匹配的 `torch` 与 `torchvision`；
   - 再安装完整后端依赖：
     ```powershell
     python -m pip install -r techroute_backend/requirements-full.txt
     ```
2. **下载并放置 SAM 2.1 权重**：
   - 从 SAM 2 官方仓库下载 `sam2.1_hiera_small.pt`，放到 `sam2-main/checkpoints/sam2.1_hiera_small.pt`（或通过环境变量 `SAM2_CKPT` 指定路径）。
3. **配置云端视觉模型**：
   - 将 `techroute_backend/.env.example` 复制为同目录下的 `techroute_backend/.env`，填写有效的 `TECHROUTE_LLM_API_KEY` 以及对应的网关和模型名。
4. **启动后端**：
   - 双击根目录 `Start-Backend.cmd`（或命令行执行 `.\Start-Backend.cmd --check` 做前置检查）。
   - **完整模式（默认）**：预加载 SAM 2.1 并以示例图校验分割、说明书解析与控件定位，要求 PyCOLMAP 可用。
   - **基础模式（`.\Start-Backend.cmd --mode basic`）**：无云端密钥时仍可启动，走本地规则解析、预置说明书和离线 PyCOLMAP（已安装时）。
5. **连接 Android 手机（Android 7.0+，开启 USB 调试并授权电脑）**：
   ```powershell
   adb devices -l
   adb install lingqi-1.0.2-debug.apk
   adb reverse --no-rebind tcp:8000 tcp:8000
   ```
   打开 App → **我的 → 后端连接 → 选择「USB 转发」（`http://127.0.0.1:8000`）→ 测试连接 → 保存并使用**。
   > 若通过同一 Wi-Fi 局域网直连，请改用 `uvicorn techroute_backend.server:app --host 0.0.0.0 --port 8000` 启动并放行电脑防火墙端口（`Start-Backend.cmd` 默认仅监听 `127.0.0.1`）。

---

## 4. 接手后验证命令

> **Windows 构建提示**：含中文或特殊字符的目录路径会导致 Gradle 测试进程漏扫单元测试类。请务必将本仓库克隆到**纯英文（ASCII）路径**下再执行构建与测试。

- **后端基础冒烟测试**：
  ```powershell
  python -m techroute_backend.smoke_test --in-process
  ```
  预期结果：`18/18 checks passed, 0 skipped.`
- **后端完整模式集成测试**（含 CUDA SAM 2.1、本地模拟视觉网关与 PyCOLMAP 重建）：
  ```powershell
  python -m techroute_backend.full_mode_test
  ```
- **Android 调试包构建与单元测试**：
  ```powershell
  .\gradlew.bat assembleDebug testDebugUnitTest --no-daemon
  ```

---

## 5. 已知问题与产品边界（交接必读）

### 待修复代码问题
1. **【高优先级】实物 3D 锚点三角化坐标系不匹配**：
   - `app/src/main/java/com/zero/profile001/tech/TechRouteService.kt` 的 `localizeFromCapturedViews()` 直接把 `[0, 1]` 归一化坐标传给了 `/v2/localization/anchors/build`，而后端 `pycolmap` 导出的 `projection_matrix` 为缩放后图像的像素坐标系（`768 × H`），调用三角化前需乘以 `image_width` 和 `image_height`。
2. **【高优先级】实时 AR 完整模式 WebSocket 定位异常处理与阻塞**：
   - `techroute_backend/routers/realtime.py` 中 `ws_tracking` 调用 `model_runtime.ground_control_point()` 时未加 `try/except` 捕获，也未放入 `run_in_threadpool`；在 `full` 模式下若云端视觉模型单帧未定位到控件会抛出 `ValueError` 导致 WebSocket 断开，且请求期间会阻塞事件循环。
3. **【中优先级】体验与接口细节**：
   - `app/src/main/java/com/zero/profile001/feature/manual/ManualScreens.kt` 导入失败时未透传后端任务的具体错误信息；
   - `app/src/main/java/com/zero/profile001/tech/TechRouteConfig.kt` 真机默认后端地址为历史内网 IP，首次安装后需在 App 设置中切换为「USB 转发」或实际服务端地址；
   - `techroute_backend/routers/localization.py` 中 `/v2/localization/anchors/build` 的 `auto_observe=true` 分支直接调用了本地 `molmo_ground_point()`，未启用本地 MolmoPoint 时无效（当前客户端传 `false`，暂不触发）。

### 产品能力与发布边界
- **真机验收待补**：当前验证均在 Windows 本机、本地模拟视觉网关与合成数据上完成，真实云端账户、真机摄像头实时追踪、语音输入/TTS 播报与真机多视角拍摄 3D 重建留待接手方实机联调验收。
- **外围页面为本地原型/占位**：登录（非空账密 + 勾选协议即进入）、社区发帖/评论与消息页面仅存本地 `SharedPreferences`，无后端账号与内容服务；个人页的“收藏夹 / 我的评价 / 帮助与反馈 / 隐私政策”为占位入口。
- **3D 重建能力边界**：当前为 CPU 版 PyCOLMAP 彩色稀疏点云（最多采样 3,500 点），暂不包含前景隔离、密集网格或 3D Gaussian Splatting，纯色/反光/弱纹理物体易出现匹配失败。
- **公网/开源发布前待办**：如需正式对外发布或公开开源，请补齐正式 APK 签名密钥、后端接口鉴权、收紧 `network_security_config.xml` 明文 HTTP 配置、选定根目录开源 `LICENSE` 并核对应用内图标/插图素材授权。
