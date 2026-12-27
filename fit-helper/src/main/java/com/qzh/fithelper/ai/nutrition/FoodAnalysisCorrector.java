package com.qzh.fithelper.ai.nutrition;

import com.qzh.fithelper.ai.AiFitHelperService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 用本地中文营养表校正模型的食物估算：能查到表就按「每 100g × 克数」重算，
 * 查不到就保留模型自己的数字（标记 source=model），并重算总量。
 *
 * @author qizhenhai
 */
@Component
@RequiredArgsConstructor
public class FoodAnalysisCorrector {

    public static final String SOURCE_TABLE = "table";
    public static final String SOURCE_MODEL = "model";

    private final FoodNutritionTable table;

    public AiFitHelperService.FoodAnalysis correct(AiFitHelperService.FoodAnalysis raw) {
        if (raw == null || raw.items() == null || raw.items().isEmpty()) {
            return raw;
        }

        List<AiFitHelperService.FoodItem> items = raw.items().stream()
                .map(this::correctItem)
                .toList();

        int totalKcal = items.stream()
                .mapToInt(item -> item.kcal() == null ? 0 : item.kcal())
                .sum();
        double totalProtein = round1(items.stream()
                .mapToDouble(item -> item.proteinG() == null ? 0 : item.proteinG()).sum());
        double totalCarb = round1(items.stream()
                .mapToDouble(item -> item.carbG() == null ? 0 : item.carbG()).sum());
        double totalFat = round1(items.stream()
                .mapToDouble(item -> item.fatG() == null ? 0 : item.fatG()).sum());

        return new AiFitHelperService.FoodAnalysis(items, totalKcal, totalProtein, totalCarb, totalFat, raw.note());
    }

    /**
     * 用户确认/改克数后定稿：按传入的克数覆盖（没传的保持原估算）并重算总量。
     */
    public AiFitHelperService.FoodAnalysis override(AiFitHelperService.FoodAnalysis analysis,
                                                   Map<String, Double> gramsOverrides) {
        if (analysis == null || analysis.items() == null || gramsOverrides == null || gramsOverrides.isEmpty()) {
            return analysis;
        }
        List<AiFitHelperService.FoodItem> items = analysis.items().stream()
                .map(item -> applyOverride(item, gramsOverrides))
                .toList();
        return correct(new AiFitHelperService.FoodAnalysis(
                items, null, null, null, null, analysis.note()));
    }

    private AiFitHelperService.FoodItem applyOverride(AiFitHelperService.FoodItem item,
                                                     Map<String, Double> gramsOverrides) {
        Double newGrams = gramsOverrides.get(item.name());
        if (newGrams == null || newGrams <= 0) {
            return item;
        }
        // 表外的食物（source=model）先按比例缩放，表内的食物交给 correct() 重算
        double oldGrams = item.grams() == null || item.grams() <= 0 ? 0 : item.grams();
        double ratio = oldGrams > 0 ? newGrams / oldGrams : 0;
        return new AiFitHelperService.FoodItem(
                item.name(),
                newGrams,
                ratio > 0 && item.kcal() != null ? (int) Math.round(item.kcal() * ratio) : item.kcal(),
                ratio > 0 && item.proteinG() != null ? round1(item.proteinG() * ratio) : item.proteinG(),
                ratio > 0 && item.carbG() != null ? round1(item.carbG() * ratio) : item.carbG(),
                ratio > 0 && item.fatG() != null ? round1(item.fatG() * ratio) : item.fatG(),
                "high",
                item.source());
    }

    private AiFitHelperService.FoodItem correctItem(AiFitHelperService.FoodItem item) {
        Optional<FoodNutritionEntry> lookedUp = table.lookup(item.name());
        Double grams = item.grams();
        if (lookedUp.isPresent() && grams != null && grams > 0) {
            FoodNutritionEntry entry = lookedUp.get();
            double factor = grams / 100.0;
            return new AiFitHelperService.FoodItem(
                    item.name(),
                    grams,
                    (int) Math.round(entry.kcalPer100g() * factor),
                    round1(entry.proteinPer100g() * factor),
                    round1(entry.carbPer100g() * factor),
                    round1(entry.fatPer100g() * factor),
                    item.confidence(),
                    SOURCE_TABLE);
        }
        return new AiFitHelperService.FoodItem(
                item.name(), item.grams(), item.kcal(), item.proteinG(), item.carbG(), item.fatG(),
                item.confidence(), SOURCE_MODEL);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
