import OpenAI from 'openai';
// 需安装 openai SDK，通过 npm install openai

// 非流式 多用于 脚本、后台、回复内容短的时候，不需要给用户看逐字打印的过程

const client = new OpenAI({
  apiKey: process.env.MIFY1,
  baseURL: process.env.MIFY_URL,
});

async function main() {
  const completion = await client.chat.completions.create({
    model: 'xiaomi/mimo-v2-flash',
    messages: [
      {
        role: 'system',
        content: 'You are mimo, an AI by xiaomi.',
      },
      {
        role: 'user',
        content: '介绍下自己',
      },
    ],
    max_completion_tokens: 1024,
    temperature: 1.0,
    top_p: 0.95,
    stop: null,
    frequency_penalty: 0,
    presence_penalty: 0,
  });

  console.log('\n');
  console.log(JSON.stringify(completion, null, 2));
  console.log('\n');
}

main().catch(console.error);