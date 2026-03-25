偏向移动端AI app，计划清单如下
# 总路线（建议 10–12 周，可按时间拉伸）
- 0–2 周：LLM API + 流式 UI（先把“产品”跑起来）
- 3–5 周：RAG（知识库）+ 后端（Python）+ 评测
- 6–8 周：语音/多模态（ASR/TTS/图片）+ 端上体验优化
- 9–12 周：端侧模型（可选）+ 上线工程（监控/成本/安全

语言策略：
- **Python（必学）**：做 RAG、文档处理、评测、后端服务
- **Kotlin（主力）**：App 体验、流式渲染、音视频、端侧推理
- TS（可选）：如果后续要做 Web 管理台/运营后台再补

# 阶段 0（1–2 天）：打基础与工具链
清单：
- [ ] 学会 HTTP/JSON、鉴权、SSE/WebSocket 的基本概念
- [ ] 熟悉 3 个关键词：token、context、embedding
- [ ] 搭好 Python 环境：venv + pip/uv（二选一即可）+ pytest
- [ ] 选定一个 LLM 供应商（OpenAI/Anthropic/国内任一）并能成功调用

产出：
- 一个最小 Demo：Python 调用模型 → 返回文本

---

# 阶段 1（第 1–2 周）：LLM Chat + 流式输出（移动端核心体验）
你要先把“像样的聊天体验”做出来，这是移动端 AI 的第一竞争力。

学习点：
- Chat Completions / Messages 结构
- **流式输出**（SSE）与 UI 增量渲染
- 会话管理：history 截断、总结（summary）避免上下文爆炸
- 错误处理与重试：超时、限流、网络波动

项目 1：Android Chat App（流式）
- [ ] Jetpack Compose：聊天列表、输入框、发送/停止按钮
- [ ] SSE 流式接收：边来边显示（逐 token/逐 chunk）
- [ ] 本地存储：Room 保存会话与消息
- [ ] Prompt 模板：系统提示词 + 用户消息
- [ ] 成本保护：限制最大 history、最大输出 tokens

加分项（移动端很重要）：
- [ ] 离线草稿、断网提示、发送队列
- [ ] Markdown 渲染（代码块高亮）
# 阶段 2（第 3–5 周）：RAG 知识库（移动端 + 轻后端）
移动端一般不直接做重型向量检索，建议：**App 端负责体验，Python 端负责 RAG**。

学习点：
- 文档切分（chunking）、embedding、向量检索、重排（rerank）
- 数据清洗：PDF/HTML/Markdown 解析
- 评测：检索命中率、答案一致性（非常关键）

项目 2：个人知识库问答（RAG）
后端（Python，建议 FastAPI）清单：
- [ ] /ingest：上传或拉取文档 → 解析 → 切分 → embedding → 入库
- [ ] /query：问题 → 检索 topK →（可选 rerank）→ 拼接上下文 → LLM 生成
- [ ] 向量库选型（先简单）：FAISS/Chroma/SQLite-vec 选一个
- [ ] 基础评测脚本：给定 Q/A 集合，跑检索与回答并输出指标

App 端清单：
- [ ] “知识源管理”：选择知识库、刷新、查看状态
- [ ] 查询时显示引用来源（sources）
- [ ] 流式输出 + 引用折叠展示

---

# 阶段 3（第 6–8 周）：语音与多模态（更像 App，而不是聊天网页）
移动端 AI 的差异化主要来自：语音、相机、系统集成。

学习点：
- ASR（语音转文字）、TTS（文字转语音）
- 音频录制/播放、权限、打断控制（来电/后台）
- 图片理解：拍照 → 压缩 → 上传 → 多模态模型

项目 3：语音助手模式（Push-to-talk）
- [ ] 长按说话：录音 → ASR → LLM → TTS 播放
- [ ] 支持中断：用户再次说话立刻停止播报
- [ ] 噪声与静音检测（简单阈值即可）

项目 4：拍照问答（视觉）
- [ ] 相机拍照/相册选择 → 压缩 → 上传
- [ ] 模型输出结构化结果（例如：识别菜单并生成点单建议）

---

# 阶段 4（第 9–12 周，可选）：端侧模型与上线工程
端侧模型不是“必须”，但会成为你简历亮点。

方向 A：端侧推理（选一个切入）
- [ ] ONNX Runtime / TFLite / llama.cpp（Android）
- [ ] 小模型任务：离线总结、文本分类、关键词提取
- [ ] 量化与性能：4bit/8bit、CPU/GPU/NPU 选择

方向 B：上线必备工程（强烈建议）
- [ ] 账号与配额：匿名/登录、每日次数限制
- [ ] 缓存：相同问题/相同文档的结果缓存
- [ ] 监控：请求耗时、失败率、token 消耗
- [ ] 安全：不要把 API Key 放 App；全部走你自己的后端签名/代理

项目 5：可上线的 AI App（完整闭环）
- [ ] App：Chat + RAG + 语音（至少 2 个能力）
- [ ] 后端：鉴权、限流、日志、成本统计、基础监控
- [ ] 部署：一键启动（Docker Compose 或最简单的云部署脚本）

---

# 每周学习清单（可直接照做）
第 1 周：LLM API + Android 流式聊天
第 2 周：会话管理 + 本地存储 + Markdown
第 3 周：FastAPI 基础 + 向量库/embedding
第 4 周：RAG 端到端 + sources 引用展示
第 5 周：评测脚本 + 提升检索质量（chunk/rerank）
第 6 周：ASR/TTS 语音闭环
第 7 周：中断控制 + 后台音频体验优化
第 8 周：拍照问答（多模态）
第 9 周：鉴权/限流/成本统计
第 10 周：端侧小模型（可选）
第 11 周：打磨产品与稳定性
第 12 周：整理作品集（README、演示视频、架构图）

---


# 你现在就可以做的 3 个练习（最有效）
1) **Android SSE 流式渲染**（1 天）
2) **Python FastAPI 做一个 /chat 代理**（1 天）
3) **RAG：从 1 个 PDF 建库到可问答**（2–3 天）

---
# 学习过程
0 py3-ai 相当于0的环境+API调用验证+流式

## 阶段一
1 py3-ai/server 即 最小Chat代理 FastAPI
详细见 @py3-ai/server/README.md
 先实现 最小chat代理，用 FastAPI, 
    新建py3-ai/server
    POST /chat 非流式
    环境变量中读取key  url, 
    超时2分钟，最大token 2048

2 andoridApp 移动端聊天UI+流式渲染
 androidApp/中
 目前只用了 流式 api
 添加了网络错误提示，markdown显示，最大token限制等

## 阶段二
3 后端
移动端一般不直接做重型向量检索，建议：**App 端负责体验，Python 端负责 RAG**。

学习点：
- 文档切分（chunking）、embedding、向量检索、重排（rerank）
- 数据清洗：PDF/HTML/Markdown 解析
- 评测：检索命中率、答案一致性（非常关键）

项目 2：个人知识库问答（RAG）
后端（Python，建议 FastAPI）清单：
- [ ] /ingest：上传或拉取文档 → 解析 → 切分 → embedding → 入库
- [ ] /query：问题 → 检索 topK →（可选 rerank）→ 拼接上下文 → LLM 生成
- [ ] 向量库选型（先简单）：FAISS/Chroma/SQLite-vec 选一个
- [ ] 基础评测脚本：给定 Q/A 集合，跑检索与回答并输出指标

App 端清单：
- [ ] “知识源管理”：选择知识库、刷新、查看状态
- [ ] 查询时显示引用来源（sources）
- [ ] 流式输出 + 引用折叠展示
