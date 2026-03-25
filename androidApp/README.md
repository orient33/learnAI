# androidApp

一个最小可用的 Android（Kotlin + Jetpack Compose）应用：通过本地 FastAPI 代理进行对话请求，并以流式方式展示模型输出。

## 已实现功能

- **流式对话**：
  - 发送消息后，将 user/assistant 消息写入本地数据库（Room）。
  - assistant 输出以流式方式追加到同一条 assistant 消息记录中。
  - 支持 Stop 终止当前流式请求。
- **会话管理（抽屉）**：
  - 左侧抽屉顶部提供 **新会话（+）**。
  - 抽屉中间为 **会话列表（可滚动）**，底部 **设置** 按钮固定，不与列表重叠。
  - 会话默认标题：第一条 user 问题的 **前 10 字**。
  - 会话支持 **切换 / 重命名 / 删除**。
- **设置页**：
  - 可配置 **Host/IP** 与 **Port**（并做基本校验）。
  - 配置使用 **DataStore Preferences** 持久化，重启后仍保留。
  - 显示应用 **versionName / versionCode**。
- **返回键行为**：
  - 抽屉展开时按返回键会 **关闭抽屉**。
  - 在设置页按返回键会 **回到 Chat**。

## 先启动后端服务（FastAPI）

请先启动 Python 服务：

```bash
cd ~/learnAI/py3-ai
. venv/bin/activate
uvicorn server.main:app --host 0.0.0.0 --port 8000 --reload
```

## 设备网络说明

- **Android 模拟器** 访问电脑：`http://10.0.2.2:8000`
- **真机**（推荐 USB 调试）：使用端口反向代理

```bash
adb reverse tcp:8000 tcp:8000
```

此时手机可通过 `http://127.0.0.1:8000` 访问电脑上的服务。

## 配置 baseUrl

不再在代码中写死 baseUrl。

- 在应用内进入：抽屉底部 **设置**
- 配置：Host/IP + Port
- 保存后会立即生效，并持久化到 DataStore

## 构建

```bash
cd ~/learnAI/androidApp
./gradlew :app:assembleDebug
```
