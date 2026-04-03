# 学习过程
# 0  阶段0 基础与工具链
py3-ai 相当于0的环境+API调用验证+流式
使用python + openSDK 直接调用对应LLM的api。
配置好 baseUrl， apiKey, 了解相关参数

temperature 越大越随机， 一般 1， 取值 [0-2]
top_p 采样xxx的， 越大越多样性。

## 阶段一 LLM-chat 与流式输出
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

## 阶段二：RAG（最小可跑通） 了。
  在动手前需要你确认 3 个点（避免我猜错导致返工）：
  1) 向量库选哪个：Chroma 还是 FAISS？
  2) 先支持哪些文档：Markdown/TXT（按 todo 建议）是否 OK？需要 PDF 先不做？
  3) RAG 放在现有 py3-ai/server 里实现（新增 /ingest + /query），还是单独一个服务？
  你确认后我就按“端到端最小闭环”做：
  /ingest 入库 -> /query 返回 answer + sources -> AndroidApp 展示引用。

> 1 Chroma,  2 支持Markdown,txt即可 3 放在 py3-ai/server/ 即可
..........一顿输出......
 RAG（Chroma + 本地 embedding）已接上，端到端最小闭环具备了：
  后端（py3-ai/server）
   - 新增接口：
     - POST /ingest：写入 Chroma（持久化目录默认 py3-ai/server/.chroma）
     - POST /query：向量检索 topK + 组装 sources 上下文 + 调用现有 chat 生成 answer，并返回 sources
   - 新增文件：
     - server/rag_store.py（分块/向量化/Chroma 存取）
     - server/rag_types.py（Pydantic 请求/响应结构）
     - server/__init__.py
   - 依赖已加入 py3-ai/requirements.txt：chromadb, sentence-transformers, pytest
  你现在可以这样跑：
  1) 安装依赖（已做过可跳过）
    cd py3-ai && . venv/bin/activate && pip install -r requirements.txt
  2) 启动服务
    cd py3-ai && . venv/bin/activate && uvicorn server.main:app --reload
  示例调用：
   1 curl -s http://127.0.0.1:8000/ingest \
   2   -H 'Content-Type: application/json' \
   3   -d '{"collection":"default","items":[{"source_id":"demo.md","content_type":"text/markdown","content":"# Title\n\nHello RAG.\n\nThis project uses Chroma."}]}'
    
    curl -s http://127.0.0.1:8000/query \
      -H 'Content-Type: application/json' \
      -d '{"collection":"default","query":"What vector store does this project use?","top_k":3}'
  AndroidApp
   - 先把 sources 的 UI 组件做了（消息气泡底部显示 Sources 列表）；目前还没把 /query 接入到 app 的发送链路（因为现有是 /chat/stream/v3 流式文本，/query 是 JSON）。
     - 新增：ui/Sources.kt
     - ChatModels.kt 加了 ChatSource 和 ChatMessage.sources
  下一步你选一个方向我继续做：
  1) App 走 RAG：把发送从 /chat/stream/v3 切到 /query（非流式），并把返回的 sources 填到 assistant 消息里。
  2) 保留流式体验：后端新增 POST /chat/stream/v3_rag（流式输出 + 在末尾追加一个 JSON sources 段/或自定义分隔协议），App 侧解析并展示 sources。

走2 
 ◐  设计流式协议：在 v3 纯文本流末尾追加可解析的 sources 段（分隔符 + JSON），并在 README 写明格式       │
 ○  后端实现 /chat/stream/v3_rag：检索 sources -> system 注入 -> 流式输出 answer -> 末尾输出 sources 段  │
 ○  AndroidApp：解析流末尾 sources 段，绑定到 assistant 消息 sources 并更新 UI                           │
 ○  添加后端/前端最小测试覆盖（协议解析、sources JSON）                                                  │
 ○  运行构建/测试，修复失败项  
..........................................AI...................
  已按“保留流式体验”接通 RAG：
  后端
   - 新增接口：POST /chat/stream/v3_rag
   - 行为：先检索 sources（Chroma），把 sources 注入 system prompt，然后 按 v3 纯文本流式输出；结束后追加 trailer：
   1   \n\n[[SOURCES_JSON]]\n
   2   {...json...}
   3   \n[[/SOURCES_JSON]]\n
   - 文档：py3-ai/server/README.md 已补充格式说明
  AndroidApp
   - 流式请求改为走 /chat/stream/v3_rag
   - 增加 trailer 解析：RagTrailerParser 会从最终累计文本里拆出 answerText + sources
   - UI：assistant 气泡底部显示 Sources 列表（SourcesList）
  你怎么验证
  1) 先 POST /ingest 灌一份 md/txt
  2) App 发问，应该仍然边打字边出答案；结束后 Sources 出现在消息底部
  剩余：我还没给 trailer parser 补单测（如果你要我补，我继续做）。
--------------------验证ok--- 忽略测试用例。 ----------------
  下一步建议按“阶段2主线”推进这 3 件里选 1 个（我按收益/工作量排序）：
  1) 把 Ingest 做成可用的入口（最关键）
     - AndroidApp 里加一个“导入文档/粘贴文本/选择文件(先 txt/md)”的页面或入口
     - 调 /ingest，显示进度与结果（chunks_added、失败原因）
    这样 RAG 才不是只能靠 curl 手动喂。
  2) Sources 体验升级（低成本高收益）
     - Sources 默认折叠、可展开
     - 点击 source 显示全文片段、支持复制/分享
     - 可跳转到 source_id（如果你后面有文件管理）
  3) 后端稳健性（为阶段2铺路）
     - /ingest 支持去重（同 source_id 覆盖/删除旧 chunks）
     - collection 管理（列出/清空）
     - 返回更明确错误码（embedding 下载失败/Chroma 写入失败）
  你想先做哪一个：(1) App 端 Ingest 入口 / (2) Sources 交互 / (3) 后端增强
--------------------------------------------------------
已把 Ingest 做成可用入口（不再需要 curl 手动喂）。
  你现在在 App 里怎么用
   - 左侧抽屉新增 “导入” 菜单
   - 进入后可：
     - 选择文件（txt/md）读取内容
     - 或直接 粘贴文本
     - 填 collection / source_id / content_type / chunk_size / chunk_overlap
     - 点 导入 → 显示 chunks_added 或错误原因
  相关改动点（代码）
   - 新增页面：androidApp/app/src/main/java/com/example/learnai/IngestScreen.kt
   - 路由新增：AppRoute.Ingest（Nav.kt）
   - 抽屉新增入口：DrawerContent.kt
   - MainActivity.kt 增加 Ingest 路由渲染 + 标题
   - ChatViewModel.kt 增加 ingest 状态 + 调用 IngestApi.ingest()
  构建验证
   - ./gradlew :app:assembleDebug ✅
   - ./gradlew :app:lintDebug ✅（lint 在你当前工程环境会崩，我在 app/build.gradle.kts 里禁用了几个会触发崩溃的 detector，让 lint 能跑完）
   - ./gradlew :app:testDebugUnitTest ✅（当前无单测）
  接下来要不要我做第 4 步“最小手动验证脚本/步骤”（比如 adb reverse + 后端启动 + 导入 demo.md + 立刻去 Chat 问一句看到 sources
  -------已经验证，通过手机app中导入的文本后， 提问关联的内容，可以正确答出-----------
2） Source体验升级
添加可展开，折叠的Source区域 （跳转没测试--rag没有file管理呢）
- 默认折叠：现在会显示 `Sources (n)`，点击展开/收起
- 点击任意 source：弹出详情对话框（source_id / chunk_id / score / content）
- 支持复制：对话框里点“复制”把 content 放到剪贴板
- 仅 assistant 消息显示 sources（user 不显示）
3）后端稳健性
a /ingest 去重覆盖（强烈推荐）
- 同 collection + source_id：先删除旧 chunks 再写入
- 解决反复导入导致重复命中/噪声累积
done
- 同 collection + source_id：先查旧 ids -> delete -> 再 add 新 chunks
- pytest 已跑过（新增 test_ingest_dedup.py）
b collection管理
- GET  /collections   /列出会话
- POST /collections/clear（清空某个 collection）
中间有几次 chroma数据库版本导致报错， fix
clear验证了

c 错误码明确
并添加 test_smoke_api等测试。 python -m pytest .. see @py3-ai/server/README.md

### RAG 与 LLM的关系
 RAG 本身不“连接”LLM；它负责把你的问题变成“可检索的向量”，在向量库里找 topK chunks，然后把这些 chunks 作为“上下文”拼进 prompt，再调用 LLM。
 
 在本项目里链路是：
 
 1) /ingest（RagStore.ingest）
 - split_text() 把文档切 chunk
 - sentence-transformers 生成每个 chunk 的 embedding
 - 写入 Chroma（documents + embeddings + metadatas[source_id, chunk_index]）
 
 2) /query（main.py）
 - RagStore.query()：对 req.query 做 embedding + 在 Chroma 检索 top_k，得到 sources（chunk 文本 + 分数）
 - main.py 把 sources 拼成一个 system prompt（SOURCES: ...）
 - 然后调用 OpenAI SDK（client.chat.completions.create）生成 answer
 
 3) /chat/stream/v3_rag（main.py）
 - 同样先 RagStore.query() 拿 sources
 - 把 sources 注入 system prompt
 - 再用 OpenAI SDK 做 stream=True 流式输出
 - 最后追加 SOURCES_JSON trailer 给 App 展示
 
 一句话：RagStore ↔ Chroma 负责“检索”，LLM 调用在 main.py 里完成（把检索结果塞进 messages 后再请求模型

 ## 阶段三 语音，图像
 ### 语音
 (android)系统的ASR(语音转文字)，然后把文字传给LLM， 而TTS即把文字转语音，androidApp中都依赖系统服务。
 当前实现中，没引入其他三方SDK，来转换。（考虑到时间以及成本）

 ### 图像
需要LLM支持，（确认当前的模型支持 mimo-v2-omni 是支持的），流式响应
复用openai sdk 的格式。（大多数LLM都兼容此格式）
service接口 POST /chat/stream/v3_vision， 输入 prompt+image
协议保持现有的即可，即流式，纯文本

androidApp
1 新增图片入口，位于底部输入框上边，依次有 图片，拍照（后实现）
2 图片压缩，按需缩放，
图片使用 base64编码，发送给server端
后端
增加 /chat/stream/v3_vision,

另外，语音能力，也可以类似图像，将语音编码为base64，传给支持语音的LLM，输出文字。or 反之。

## 阶段四 端侧模型
### 纯kotlin 文本AI
字符 n-gram 的哈希特征 + 多分类逻辑回归（softmax 线性分类）
它不理解语义，只是在学“哪些字符片段/符号模式”更像某一类通知。
  1) 特征怎么来的：字符 n-gram + 哈希桶
  输入是 标题 + "\n" + 内容 这样的文本。
  我们不会分词（中文分词成本高且不稳），而是取 字符 n-gram（你配置的是 2~3）：
   - 2-gram："京东" "东】" "】限" ...
   - 3-gram："限时秒" "时秒杀" ...
  每个 n-gram 通过一个哈希函数（FNV-1a）映射到固定维度 numBuckets=2048 的桶里：
   - idx = hash(ngram) % 2048
   - 对应桶的计数 +1
  这样得到一个稀疏向量 x（长度 2048，大多数维度为 0）。
  最后做 L2 归一化：让长文本不会因为字多就天然得分更大。
  > 直观理解：它在统计“某些字串出现了多少”，并把这些统计压缩到 2048 维里。
  2) 模型是什么：5 个类别各一套权重
  你有 5 类：新闻/广告/社交/系统/其他。
  模型里每一类都有：
   - bias[c]：偏置（先验倾向）
   - weights[c][j]：第 j 个特征桶对该类的影响
  因此对某个输入文本，我们先算每个类的 logit（未归一化得分）：
   1 logit[c] = bias[c] + Σ_j (weights[c][j] * x[j])
  如果某些 n-gram（比如“红包”“立减”“领取”）经常出现在“广告”样本里，训练后这些对应桶的 weights[广告][j] 会变成正；而在别的类里可能是负。
  3) 为什么输出是概率：softmax
  把 5 个 logit 变成概率分布：
   1 p[c] = exp(logit[c]) / Σ_k exp(logit[k])
  所以你看到的是每一类的 score（0~1，总和=1）。
  4) 训练在干嘛：把“预测错的方向”拉回来
  训练用的是多分类逻辑回归的交叉熵损失。
  对每条样本（真实标签 y），模型会：
   - 如果把“广告”预测得太低，就会把和该样本相关的特征桶在 weights[广告][*] 上往“增加能得分”的方向更新
   - 同时把其它类别对应权重往“减少得分”的方向推一点
  循环很多轮（epochs），直到在训练集上把这些模式学得更好。
  5) 为什么你现在不准（核心原因）
   - 域偏移：合成通知和你手机真实通知风格差别巨大（App 名称、营销话术、系统文案、社交口吻都不一样）
   - 样本太少：线性模型虽然不吃算力，但仍需要覆盖“常见通知模板/关键词”
   - 类别边界本身模糊：例如“天气提醒”“快递”是其他还是系统？不同人会标不同类
   - 哈希碰撞：2048 维很小，不同 n-gram 可能撞到同一桶，噪声会增加（可把 buckets 调大缓解）
  如果你之后愿意继续提升，但仍不加复杂依赖，最直接有效的是：把 numBuckets 提到 8192/16384 + 用真实通知补样本

### llama.cpp + 
third_party/llama.cpp 需要手动下载仓库
git clone git@github.com:ggml-org/llama.cpp.git
使用llama.cpp 加 下载好的模型文件，实现端侧文本总结
下载地址
https://huggingface.co/hugging-quants/Llama-3.2-1B-Instruct-Q4_K_M-GGUF/
808MB
so库16KB对齐待实现--可能依赖库
