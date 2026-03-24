import OpenAI from 'openai';
// 需安装 openai SDK，通过 npm install openai

// 流式输出 用于前台界面展示，用户可以看到逐字打印输出，或者回复内容很长时

const client = new OpenAI({
  apiKey: process.env.MIFY1,
  baseURL: process.env.MIFY_URL,
});

async function main() {
  const stream = await client.chat.completions.create({
    model: 'xiaomi/mimo-v2-flash',
    messages: [
      {
        role: 'user',
        content: '介绍下自己',
      },
    ],
    stream: true,
  });

  // 流式输出，逐字打印
  for await (const chunk of stream) {
    const content = chunk.choices[0]?.delta?.content;
    if (content) {
      process.stdout.write(content);
    }
  }

  console.log('\n');
}

main().catch(console.error);