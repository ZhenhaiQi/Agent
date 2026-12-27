package com.qzh.fithelper.ai.nutrition;

import com.qzh.fithelper.ai.AiFitHelperService.FoodAnalysis;
import com.qzh.fithelper.ai.AiFitHelperService.FoodItem;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 食物照片分析的返回结果：除了校正后的营养估算，还告诉调用方「要不要先让用户确认份量」。
 * <p>
 * 判定规则（满足任意一条就需要确认）：
 * <ul>
 *   <li>没识别出任何食物</li>
 *   <li>某项没给出克数（或 ≤ 0）</li>
 *   <li>某项 confidence 为 low / 空</li>
 *   <li>某项的营养值来自模型而非本地营养表（source=model，说明表里查不到）</li>
 * </ul>
 *
 * @author qizhenhai
 */
public record FoodAnalysisResult(
        FoodAnalysis analysis,
        boolean needsConfirmation,
        String confirmQuestion) {

    public static FoodAnalysisResult of(FoodAnalysis analysis) {
        if (analysis == null || analysis.items() == null || analysis.items().isEmpty()) {
            return new FoodAnalysisResult(analysis, true,
                    "这张照片里我没识别出明确的食物，能告诉我里面有哪些食材、大概多少克吗？");
        }

        List<String> uncertain = uncertainItems(analysis);
        if (uncertain.isEmpty()) {
            return new FoodAnalysisResult(analysis, false, null);
        }
        return new FoodAnalysisResult(analysis, true, buildQuestion(analysis, uncertain));
    }

    private static List<String> uncertainItems(FoodAnalysis analysis) {
        return analysis.items().stream()
                .filter(FoodAnalysisResult::isUncertain)
                .map(FoodItem::name)
                .toList();
    }

    private static boolean isUncertain(FoodItem item) {
        boolean noGrams = item.grams() == null || item.grams() <= 0;
        boolean lowConfidence = item.confidence() == null || "low".equalsIgnoreCase(item.confidence());
        boolean estimatedByModel = FoodAnalysisCorrector.SOURCE_MODEL.equals(item.source());
        return noGrams || lowConfidence || estimatedByModel;
    }

    private static String buildQuestion(FoodAnalysis analysis, List<String> uncertain) {
        String items = analysis.items().stream()
                .map(item -> item.grams() == null
                        ? item.name()
                        : item.name() + " 约" + Math.round(item.grams()) + "g")
                .collect(Collectors.joining("、"));
        return "我估算这餐是：" + items + "，合计约 " + analysis.totalKcal() + " kcal（蛋白 "
                + analysis.totalProteinG() + "g / 碳水 " + analysis.totalCarbG() + "g / 脂肪 "
                + analysis.totalFatG() + "g）。其中「" + String.join("」「", uncertain)
                + "」的份量我不太确定：可以回复「确认」按这个估算，或者直接告诉我实际克数。";
    }
}
