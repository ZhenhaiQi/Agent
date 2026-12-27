package com.qzh.fithelper.ai.nutrition;

import com.qzh.fithelper.ai.AiFitHelperService.FoodAnalysis;
import com.qzh.fithelper.ai.AiFitHelperService.FoodItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯单元测试：营养表校正逻辑。
 *
 * @author qizhenhai
 */
class FoodAnalysisCorrectorTest {

    private final FoodAnalysisCorrector corrector = new FoodAnalysisCorrector(new FoodNutritionTable());

    @Test
    void shouldRecalculateItemFromTable() {
        FoodAnalysis raw = new FoodAnalysis(
                List.of(new FoodItem("番茄炒蛋", 200.0, 999, 99.0, 99.0, 99.0, "medium", null)),
                null, null, null, null, "模型估算");

        FoodAnalysis corrected = corrector.correct(raw);
        FoodItem item = corrected.items().getFirst();

        // 番茄炒蛋 86 kcal / P4.5 / C4.0 / F5.5 每 100g，200g → 翻倍
        assertThat(item.kcal()).isEqualTo(172);
        assertThat(item.proteinG()).isEqualTo(9.0);
        assertThat(item.carbG()).isEqualTo(8.0);
        assertThat(item.fatG()).isEqualTo(11.0);
        assertThat(item.source()).isEqualTo(FoodAnalysisCorrector.SOURCE_TABLE);
        // 总量同步重算
        assertThat(corrected.totalKcal()).isEqualTo(172);
        assertThat(corrected.totalProteinG()).isEqualTo(9.0);
        assertThat(corrected.totalCarbG()).isEqualTo(8.0);
        assertThat(corrected.totalFatG()).isEqualTo(11.0);
        assertThat(corrected.note()).isEqualTo("模型估算");
    }

    @Test
    void shouldKeepModelNumbersWhenNotInTable() {
        FoodItem unknown = new FoodItem("外婆秘制炖菜", 250.0, 300, 12.0, 20.0, 18.0, "low", null);
        FoodAnalysis raw = new FoodAnalysis(List.of(unknown), 300, 12.0, 20.0, 18.0, "模型估算");

        FoodAnalysis corrected = corrector.correct(raw);
        FoodItem item = corrected.items().getFirst();

        assertThat(item.kcal()).isEqualTo(300);
        assertThat(item.proteinG()).isEqualTo(12.0);
        assertThat(item.source()).isEqualTo(FoodAnalysisCorrector.SOURCE_MODEL);
        assertThat(corrected.totalKcal()).isEqualTo(300);
    }

    @Test
    void shouldMixTableAndModelItems() {
        FoodAnalysis raw = new FoodAnalysis(
                List.of(
                        new FoodItem("白米饭", 150.0, 500, 0.0, 0.0, 0.0, "medium", null),
                        new FoodItem("外婆秘制炖菜", 100.0, 300, 12.0, 20.0, 18.0, "low", null)
                ),
                null, null, null, null, "模型估算");

        FoodAnalysis corrected = corrector.correct(raw);

        assertThat(corrected.items()).extracting(FoodItem::source)
                .containsExactly(FoodAnalysisCorrector.SOURCE_TABLE, FoodAnalysisCorrector.SOURCE_MODEL);
        // 白米饭 116/100g × 150g = 174，加上模型估的 300 → 474
        assertThat(corrected.totalKcal()).isEqualTo(474);
        assertThat(corrected.totalProteinG()).isEqualTo(3.9 + 12.0);
    }

    @Test
    void shouldSkipWhenGramsMissing() {
        FoodAnalysis raw = new FoodAnalysis(
                List.of(new FoodItem("番茄炒蛋", null, 120, 5.0, 4.0, 6.0, "low", null)),
                null, null, null, null, null);

        FoodAnalysis corrected = corrector.correct(raw);
        FoodItem item = corrected.items().getFirst();

        assertThat(item.kcal()).isEqualTo(120);
        assertThat(item.source()).isEqualTo(FoodAnalysisCorrector.SOURCE_MODEL);
    }

    @Test
    void shouldReturnRawWhenEmpty() {
        FoodAnalysis raw = new FoodAnalysis(List.of(), null, null, null, null, "没识别出食物");

        assertThat(corrector.correct(raw)).isSameAs(raw);
        assertThat(corrector.correct(null)).isNull();
    }

    @Test
    void override_shouldRecomputeFromTableWithNewGrams() {
        FoodAnalysis draft = new FoodAnalysis(
                List.of(new FoodItem("番茄炒蛋", 200.0, 172, 9.0, 8.0, 11.0, "low", FoodAnalysisCorrector.SOURCE_TABLE)),
                172, 9.0, 8.0, 11.0, null);

        FoodAnalysis confirmed = corrector.override(draft, Map.of("番茄炒蛋", 300.0));

        assertThat(confirmed.items().getFirst().grams()).isEqualTo(300.0);
        assertThat(confirmed.totalKcal()).isEqualTo(258);      // 86 × 3
        assertThat(confirmed.totalProteinG()).isEqualTo(13.5);
        assertThat(confirmed.items().getFirst().source()).isEqualTo(FoodAnalysisCorrector.SOURCE_TABLE);
    }

    @Test
    void override_shouldScaleModelEstimatedItem() {
        FoodAnalysis draft = new FoodAnalysis(
                List.of(new FoodItem("外婆秘制炖菜", 250.0, 300, 12.0, 20.0, 18.0, "low", FoodAnalysisCorrector.SOURCE_MODEL)),
                300, 12.0, 20.0, 18.0, null);

        FoodAnalysis confirmed = corrector.override(draft, Map.of("外婆秘制炖菜", 500.0));

        // 克数翻倍 → 模型估的数字按比例翻倍（表里查不到，保留 model 来源）
        assertThat(confirmed.totalKcal()).isEqualTo(600);
        assertThat(confirmed.totalProteinG()).isEqualTo(24.0);
        assertThat(confirmed.items().getFirst().source()).isEqualTo(FoodAnalysisCorrector.SOURCE_MODEL);
    }

    @Test
    void override_shouldKeepItemsNotMentioned() {
        FoodAnalysis draft = new FoodAnalysis(
                List.of(
                        new FoodItem("番茄炒蛋", 200.0, 172, 9.0, 8.0, 11.0, "low", FoodAnalysisCorrector.SOURCE_TABLE),
                        new FoodItem("白米饭", 150.0, 174, 3.9, 38.8, 0.5, "low", FoodAnalysisCorrector.SOURCE_TABLE)),
                346, 12.9, 46.8, 11.5, null);

        FoodAnalysis confirmed = corrector.override(draft, Map.of("白米饭", 300.0));

        assertThat(confirmed.items()).hasSize(2);
        assertThat(confirmed.items().get(0).grams()).isEqualTo(200.0);
        assertThat(confirmed.items().get(1).grams()).isEqualTo(300.0);
        assertThat(confirmed.totalKcal()).isEqualTo(172 + 348);   // 米饭 116 × 3
    }
}
