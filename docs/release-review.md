# 1.0.2 预发布审查

> 此文保留整合前版本的验收记录，下面的 CUDA、COLMAP 和旧测试数量不代表本轮重新验证。2026-11-30 本轮实测以 [赛题二验收记录](topic2-review-2026-11-30.txt) 为准。

- 启动入口为 `Start-Backend.cmd`。完整模式预加载 SAM 2.1、验证视觉网关和定位链路，并要求 PyCOLMAP 可用。基础模式可以从弹窗或命令行主动选择。PyCOLMAP 已安装时，基础模式也能离线重建。
- Android 端显示后端模式。实物结果默认显示彩色稀疏点云，使用实际相机投影计算锚点。匹配失败会提示重新采集。稀疏点云适用于原型验证，密集网格、背景隔离和 Gaussian Splatting 尚未纳入此版。
- 本机使用模型完整模式时以 `.env` 配置密钥。启动器默认只监听回环地址。重建由后台指定工具执行，HTTP 请求只能提交图片或引用后端重建目录中的图片。
- Release 附件包括调试签名的 APK 和 SHA-256 校验文件。准备长期分发前由维护者指定正式签名方案。现有 Android 安装的更新取决于签名是否一致。

## 本地验收

- Windows 验证了缺失 SAM 2.1 权重、PyCOLMAP 和模型密钥时的提示内容，以及弹窗按钮对应的重试、基础模式和退出动作。
- 后端冒烟测试 18 项通过。完整模式集成使用本地模拟视觉网关，验证了 SAM 2.1 的 CUDA 分割、图片入库以及真 COLMAP 运算。13 张合成视图产生了 3,500 个展示点和 7 张带相机投影的返回视图。一帧输入失败时返回采集建议。
- 从拟公开的 Android 源码快照构建成功，19 项 Android 单元测试通过。APK 为 `com.zero.profile001` 1.0.2（版本号 3），v2 签名已核对。
- 真实云端账户、可选本地 MolmoPoint 加载及使用新 APK 在真机上拍摄实物，留待发布前验收。

## 发布范围及许可确认

候选源码从当前工作区按路径筛选，提供独立快照。比赛材料、历史 APK、模型权重、本地运行数据、凭据、签名文件和原 Git 历史留在原工作区。原历史存在超过 100 MiB 的文件。可用此快照作为新仓库的起点，经负责人确认后再建立远程仓库、推送和创建 Release。

| 内容 | 发布核对 |
| --- | --- |
| 项目自有 Android 与 Python 源码 | 发布前由项目负责人选定根目录许可证，确认参与者的代码和素材分发授权 |
| `sam2-main/sam2` | 保留同目录上游 `LICENSE` 和 `LICENSE_cctorch`，权重链接至上游 |
| Android 内 Font Awesome | 保留包内第三方许可证。其余图标、插图和媒体请维护者核实分发权限 |
| PyCOLMAP、PyTorch、MolmoPoint | 从官方来源安装或下载，遵守各项目许可。发布包使用安装说明链接 |
| `examples/sample-manual.png` | 为此版本生成的测试图，不包含真实设备或用户数据 |

GitHub 的普通 Git 历史与 Release 附件使用不同的文件限制。[GitHub 大文件说明](https://docs.github.com/en/repositories/working-with-files/managing-large-files/about-large-files-on-github) · [GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository)
