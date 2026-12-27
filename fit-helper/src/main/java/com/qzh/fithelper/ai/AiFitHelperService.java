package com.qzh.fithelper.ai;

import dev.langchain4j.data.message.Content;
import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.UserMessage;

import java.util.List;

/**
 * 健身教练 AI 的能力声明，由 {@link AiFitHelperServiceFactory} 通过 {@code AiServices} 手工装配。
 * <p>
 * {@code @MemoryId} 即会话 ID，配合 {@code ChatMemoryProvider} 使用，
 * 记忆内容通过 {@code MySqlChatMemoryStore} 落库，进程重启后同一 sessionId 仍能续上上下文。
 * <p>
 * 系统提示词统一放在 {@code classpath:system-prompt.txt}，改提示词不需要重新编译代码。
 *
 * @author qizhenhai
 */
public interface AiFitHelperService {

    @SystemMessage(fromResource = "system-prompt.txt")
    String chat(@MemoryId String sessionId, @UserMessage String message);

    /**
     * 流式输出（SSE 用）：返回 {@link TokenStream}，由调用方挂 onPartialResponse / onCompleteResponse / onError 再 start()。
     * <p>
     * 记忆、RAG、护栏和 {@link #chat(String, String)} 走的是同一套配置。
     */
    @SystemMessage(fromResource = "system-prompt.txt")
    TokenStream chatStream(@MemoryId String sessionId, @UserMessage String message);

    /**
     * 和 {@link #chat(String, String)} 一样的内容，但用 {@link Result} 包起来，
     * 除了回答文本还能拿到 token 用量、RAG 命中的知识片段（sources）、结束原因。
     */
    @SystemMessage(fromResource = "system-prompt.txt")
    Result<String> chatWithResult(@MemoryId String sessionId, @UserMessage String message);

    /**
     * 多模态入口（图文），需模型支持多模态输入。
     */
    @SystemMessage(fromResource = "system-prompt.txt")
    String chat(@MemoryId String sessionId, @UserMessage List<Content> contents);

    /**
     * 结构化输出：模型返回的 JSON 会被反序列化成 {@link Report}。
     * <p>
     * langchain4j 会自动在用户消息后追加「You must answer strictly in the following JSON format: ...」的格式约束。
     */
    @SystemMessage(fromResource = "system-prompt.txt")
    Report chatForReport(@MemoryId String sessionId, @UserMessage String message);

    /**
     * 食物照片分析：多模态输入（文字 + 图片），返回结构化的营养估算。
     * <p>
     * 模型返回的 JSON 会被反序列化成 {@link FoodAnalysis}。
     */
    @SystemMessage(fromResource = "food-analysis-prompt.txt")
    FoodAnalysis analyzeFoodPhoto(@MemoryId String sessionId, @UserMessage List<Content> contents);

    /**
     * 学习报告。
     */
    record Report(String name, List<String> suggestionList) {
    }

    /**
     * 单个食物的营养估算。数值为估算区间中值，不是精确值。
     *
     * @param source 估算来源：{@code table}=本地中文营养表校正，{@code model}=模型直接估算
     */
    record FoodItem(
            String name,
            Double grams,
            Integer kcal,
            Double proteinG,
            Double carbG,
            Double fatG,
            String confidence,
            String source) {
    }

    /**
     * 一张食物照片的整体分析结果。
     */
    record FoodAnalysis(
            List<FoodItem> items,
            Integer totalKcal,
            Double totalProteinG,
            Double totalCarbG,
            Double totalFatG,
            String note) {
    }
}
