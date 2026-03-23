import os
from openai import OpenAI
#  需安装openai SDK，  通过 pip install -U openai
# 流式输出 用于前台界面展示，用户可以看到逐字打印输出， 或者回复内容很长时。
# 
client = OpenAI(
    api_key=os.environ.get("MIFY1"),
    base_url=os.environ.get("MIFY_URL")
)

stream_response = client.chat.completions.create(
    model = "xiaomi/mimo-v2-flash",
    messages = [
        {
             "role":"user",
             "content":"介绍下自己"
        }
    ],
    stream = True
)

#print(chu.model_dump_json) 会每次打印多余的参数。即全部的json， 因此一般打印 choices[0].delta.content
for chu in stream_response:
    content1 = chu.choices[0].delta.content if chu.choices else None
    if content1:
        print(content1, end = "", flush = True)
#    else: #第一个返回 只有role，直接返回了。 导致后续无打印正式内容
#        break

print("\n")
