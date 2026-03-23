import os
from openai import OpenAI
# 需安装openai SDK，  通过 pip install -U openai

# 非流式 多用于 脚本，后台，回复内容短的时候， 不需要给用户看逐字打印的过程

client = OpenAI(
    api_key=os.environ.get("MIFY1"),
    base_url=os.environ.get("MIFY_URL")
)

completion = client.chat.completions.create(
    model="xiaomi/mimo-v2-flash",
    messages=[
        {
            "role": "system",
            "content": "You are mimo, an AI by xiaomi."
        },
        {
             "role":"user",
             "content":"介绍下自己"
        }
    ],
    max_completion_tokens=1024,
    temperature=1.0,
    top_p=0.95,
    stop=None,
    frequency_penalty=0,
    presence_penalty=0
)

print("\n")
print(completion.model_dump_json())
print("\n")
