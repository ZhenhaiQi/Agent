package com.qzh.fithelper.ai;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.UserMessage;

/**
 * 带工具调用能力的 AI Service，挂了两个 MCP：
 * <ul>
 *   <li>Open Food Facts：包装食品/饮料的条码与营养查询；</li>
 *   <li>PubMed：生物医学文献检索，用于「有没有研究支持」这类循证问题。</li>
 * </ul>
 * <p>
 * 单独一个接口，是为了不把工具定义塞给 {@link AiFitHelperService} 里返回 JSON 的结构化方法
 * （{@code chatForReport} / {@code analyzeFoodPhoto}），避免工具调用和「必须输出 JSON」打架。
 *
 * @author qizhenhai
 */
public interface AiFitHelperToolService {

    @SystemMessage(fromResource = "system-prompt.txt")
    String chat(@MemoryId String sessionId, @UserMessage String message);

    /**
     * 流式对话（SSE 用），同样挂了 MCP 工具：模型可能会先调工具再流式输出答案。
     */
    @SystemMessage(fromResource = "system-prompt.txt")
    TokenStream chatStream(@MemoryId String sessionId, @UserMessage String message);

    /**
     * 带元信息（含 toolExecutions）的版本，方便验证工具确实被调用。
     */
    @SystemMessage(fromResource = "system-prompt.txt")
    Result<String> chatWithResult(@MemoryId String sessionId, @UserMessage String message);
}
