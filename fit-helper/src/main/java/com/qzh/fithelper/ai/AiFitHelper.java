package com.qzh.fithelper.ai;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.service.Result;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 应用侧入口：统一带 sessionId 调用，记忆由 {@link AiFitHelperService} + MySQL 承载。
 *
 * @author qizhenhai
 */
@Service
@Slf4j
public class AiFitHelper {

    @Resource
    private AiFitHelperService aiFitHelperService;

    /**
     * @param sessionId 会话 ID，同一个 ID 的对话共享上下文
     */
    public String chat(String sessionId, String message) {
        String reply = aiFitHelperService.chat(sessionId, message);
        log.info("sessionId={} AI输出：{}", sessionId, reply);
        return reply;
    }

    /**
     * 支持多模态（图文）的入口，需模型支持图片输入。
     */
    public String chat(String sessionId, UserMessage userMessage) {
        String reply = aiFitHelperService.chat(sessionId, userMessage.contents());
        log.info("sessionId={} AI输出：{}", sessionId, reply);
        return reply;
    }

    /**
     * 带元信息的回答：除文本外还能拿到 token 用量、RAG 命中的知识片段、结束原因。
     */
    public Result<String> chatWithResult(String sessionId, String message) {
        Result<String> result = aiFitHelperService.chatWithResult(sessionId, message);
        log.info("sessionId={} AI输出：{}，sources={}，tokens={}",
                sessionId, result.content(),
                result.sources().size(), result.tokenUsage());
        return result;
    }

    /**
     * 食物照片分析入口：传入带图片的 UserMessage，返回结构化营养估算。
     */
    public AiFitHelperService.FoodAnalysis analyzeFoodPhoto(String sessionId, UserMessage userMessage) {
        AiFitHelperService.FoodAnalysis analysis =
                aiFitHelperService.analyzeFoodPhoto(sessionId, userMessage.contents());
        log.info("sessionId={} 食物分析：{} kcal，items={}", sessionId, analysis.totalKcal(), analysis.items());
        return analysis;
    }

    /**
     * 结构化输出入口，返回反序列化后的报告对象。
     */
    public AiFitHelperService.Report chatForReport(String sessionId, String message) {
        AiFitHelperService.Report report = aiFitHelperService.chatForReport(sessionId, message);
        log.info("sessionId={} AI报告：{}", sessionId, report);
        return report;
    }
}
