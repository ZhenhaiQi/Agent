package com.qzh.fithelper.ai;

import com.qzh.fithelper.ai.nutrition.FoodAnalysisCorrector;
import com.qzh.fithelper.ai.nutrition.FoodAnalysisResult;
import com.qzh.fithelper.ai.nutrition.FoodEstimateDraftStore;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.TokenStream;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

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

    @Resource
    private AiFitHelperToolService aiFitHelperToolService;

    @Resource
    private FoodAnalysisCorrector foodAnalysisCorrector;

    @Resource
    private FoodEstimateDraftStore foodEstimateDraftStore;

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
     * 流式对话入口：拿到 TokenStream 后由调用方挂回调并 start()（Controller 里接成 SSE）。
     */
    public TokenStream chatStream(String sessionId, String message) {
        return aiFitHelperService.chatStream(sessionId, message);
    }

    /**
     * 带工具的流式对话入口：先检索/查 MCP 工具，再流式输出答案。
     */
    public TokenStream chatStreamWithTools(String sessionId, String message) {
        return aiFitHelperToolService.chatStream(sessionId, message);
    }

    /**
     * 带工具的对话入口（挂了 Open Food Facts MCP：包装食品/饮料的条码与营养查询）。
     */
    public String chatWithTools(String sessionId, String message) {
        String reply = aiFitHelperToolService.chat(sessionId, message);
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
     * <p>
     * 模型的估算会再用本地中文营养表校正一次：能查到表的食物按
     * 「每 100g × 克数」重算（source=table），查不到的保留模型估算（source=model）。
     * <p>
     * 如果估算有不确定的地方（克数缺失 / confidence=low / 查不到营养表），
     * 结果里 {@code needsConfirmation=true} 并带一个确认问句，草稿存起来等用户确认。
     */
    public FoodAnalysisResult analyzeFoodPhoto(String sessionId, UserMessage userMessage) {
        AiFitHelperService.FoodAnalysis raw = aiFitHelperService.analyzeFoodPhoto(sessionId, userMessage.contents());
        AiFitHelperService.FoodAnalysis corrected = foodAnalysisCorrector.correct(raw);
        FoodAnalysisResult result = FoodAnalysisResult.of(corrected);

        if (result.needsConfirmation()) {
            foodEstimateDraftStore.save(sessionId, corrected);
        } else {
            foodEstimateDraftStore.clear(sessionId);
        }

        long fromTable = corrected.items() == null ? 0 : corrected.items().stream()
                .filter(item -> FoodAnalysisCorrector.SOURCE_TABLE.equals(item.source()))
                .count();
        log.info("sessionId={} 食物分析：{} kcal，{} 项（其中 {} 项按本地营养表校正），需确认={}",
                sessionId, corrected.totalKcal(), corrected.items() == null ? 0 : corrected.items().size(),
                fromTable, result.needsConfirmation());
        return result;
    }

    /**
     * 用户确认估算（直接认可）→ 返回定稿结果。
     */
    public Optional<AiFitHelperService.FoodAnalysis> confirmFoodAnalysis(String sessionId) {
        return confirmFoodAnalysis(sessionId, Map.of());
    }

    /**
     * 用户确认并修正克数 → 按新克数重算后返回定稿结果。
     *
     * @param gramsOverrides 食材名 → 修正后的克数，未列出的保持原估算
     */
    public Optional<AiFitHelperService.FoodAnalysis> confirmFoodAnalysis(
            String sessionId, Map<String, Double> gramsOverrides) {
        AiFitHelperService.FoodAnalysis draft = foodEstimateDraftStore.take(sessionId);
        if (draft == null) {
            log.warn("sessionId={} 没有待确认的食物估算，先调 analyzeFoodPhoto", sessionId);
            return Optional.empty();
        }
        AiFitHelperService.FoodAnalysis confirmed = foodAnalysisCorrector.override(draft, gramsOverrides);
        log.info("sessionId={} 用户已确认食物估算：{} kcal，{} 项",
                sessionId, confirmed.totalKcal(), confirmed.items().size());
        return Optional.of(confirmed);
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
