当前本机配置
techroute_backend/.env 已选择 local_agents，保留硅基流动密钥；SAM2 指向本机已有权重。
本机可用现有 Start-Backend.cmd --mode api --lan --port 8001 启动。运行需要项目 Python 依赖和SAM2源码，迁移机器时重新配置权重路径。
/demo 本地演示；/v2/agent/run 本地编排；/v2/agent/runs/{local_run_id} 读取回执。
TECHROUTE_ACCESS_TOKEN 为空时保留本地开发连接方式；设置后除 /demo、/health/live 外的HTTP和WebSocket需 Authorization: Bearer <token>。
三项平台工具仍使用独立 X-Tool-Key。访问令牌不是硅基流动密钥，也不是用户账号系统。Demo令牌仅驻留页面内存，不保存到浏览器存储。

Docker部署准备（本次主机没有Docker，未执行容器构建）
在已有Docker的环境配置 TECHROUTE_ACCESS_TOKEN 和 SAM2_WEIGHTS_DIR，后者目录须有 sam2.1_hiera_large.pt。
运行 docker compose -f deploy/compose.yaml config 检查，再 docker compose -f deploy/compose.yaml up --build -d。
镜像不包含.env、用户资料或模型权重；凭据运行时注入，数据持久化于命名卷，模型只读挂载。
默认仅映射主机127.0.0.1:8001；不自动公开服务、不申请域名、不购买云资源。
后续云端部署需HTTPS反向代理、访问令牌、平台可达的工具URL及备份策略；此配置不是已完成云端部署的证据。
