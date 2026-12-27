package com.qzh.fithelper.ai.nutrition;

import com.qzh.fithelper.ai.AiFitHelperService.FoodAnalysis;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 待确认的食物估算草稿，按 sessionId 存，等用户确认/修改克数后再定稿。
 * <p>
 * 只放内存：单实例够用；多实例部署时要换成 Redis / MySQL。
 *
 * @author qizhenhai
 */
@Component
public class FoodEstimateDraftStore {

    private final Map<String, FoodAnalysis> drafts = new ConcurrentHashMap<>();

    public void save(String sessionId, FoodAnalysis analysis) {
        if (sessionId != null && analysis != null) {
            drafts.put(sessionId, analysis);
        }
    }

    /**
     * 取出并删除草稿。
     */
    public FoodAnalysis take(String sessionId) {
        return sessionId == null ? null : drafts.remove(sessionId);
    }

    public void clear(String sessionId) {
        if (sessionId != null) {
            drafts.remove(sessionId);
        }
    }
}
