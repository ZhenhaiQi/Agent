package com.qzh.codehelper.ai;

import dev.langchain4j.data.message.UserMessage;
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
     * 结构化输出入口，返回反序列化后的报告对象。
     */
    public AiFitHelperService.Report chatForReport(String sessionId, String message) {
        AiFitHelperService.Report report = aiFitHelperService.chatForReport(sessionId, message);
        log.info("sessionId={} AI报告：{}", sessionId, report);
        return report;
    }
}
