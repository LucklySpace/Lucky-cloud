# Lucky AI Starter

这是供应商无关的 Spring AI 基础 starter，不强制引入 OpenAI、Anthropic 或 Ollama。
业务选择任一官方模型 starter 后，Spring AI 创建 `ChatClient.Builder`，本模块再自动提供
`LuckyAiClient`，支持同步、流式和结构化输出。

```yaml
lucky:
  im:
    ai:
      enabled: true
      system-prompt: You are the IM operations assistant.
```

模型地址、密钥、模型名继续使用 `spring.ai.*` 官方配置，本模块不复制第二套供应商参数。
