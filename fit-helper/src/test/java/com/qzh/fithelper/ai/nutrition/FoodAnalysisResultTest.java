package com.qzh.fithelper.ai.nutrition;

import com.qzh.fithelper.ai.AiFitHelperService.FoodAnalysis;
import com.qzh.fithelper.ai.AiFitHelperService.FoodItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯单元测试：什么时候需要让用户确认份量。
 *
 * @author qizhenhai
 */
class FoodAnalysisResultTest {

    @Test
    void shouldAskWhenNoFoodRecognized() {
        FoodAnalysisResult result = FoodAnalysisResult.of(
                new FoodAnalysis(List.of(), null, null, null, null, "看不清"));

        assertThat(result.needsConfirmation()).isTrue();
        assertThat(result.confirmQuestion()).contains("没识别出");
    }

    @Test
    void shouldAskWhenConfidenceLow() {
        FoodAnalysisResult result = FoodAnalysisResult.of(new FoodAnalysis(
                List.of(new FoodItem("番茄炒蛋", 200.0, 172, 9.0, 8.0, 11.0, "low", FoodAnalysisCorrector.SOURCE_TABLE)),
                172, 9.0, 8.0, 11.0, null));

        assertThat(result.needsConfirmation()).isTrue();
        assertThat(result.confirmQuestion()).contains("番茄炒蛋").contains("番茄炒蛋 约200g");
    }

    @Test
    void shouldAskWhenGramsMissing() {
        FoodAnalysisResult result = FoodAnalysisResult.of(new FoodAnalysis(
                List.of(new FoodItem("番茄炒蛋", null, 172, 9.0, 8.0, 11.0, "high", FoodAnalysisCorrector.SOURCE_TABLE)),
                172, 9.0, 8.0, 11.0, null));

        assertThat(result.needsConfirmation()).isTrue();
    }

    @Test
    void shouldAskWhenNutritionEstimatedByModel() {
        FoodAnalysisResult result = FoodAnalysisResult.of(new FoodAnalysis(
                List.of(new FoodItem("外婆秘制炖菜", 250.0, 300, 12.0, 20.0, 18.0, "high", FoodAnalysisCorrector.SOURCE_MODEL)),
                300, 12.0, 20.0, 18.0, null));

        assertThat(result.needsConfirmation()).isTrue();
    }

    @Test
    void shouldNotAskWhenConfidentAndFromTable() {
        FoodAnalysisResult result = FoodAnalysisResult.of(new FoodAnalysis(
                List.of(new FoodItem("番茄炒蛋", 200.0, 172, 9.0, 8.0, 11.0, "high", FoodAnalysisCorrector.SOURCE_TABLE)),
                172, 9.0, 8.0, 11.0, null));

        assertThat(result.needsConfirmation()).isFalse();
        assertThat(result.confirmQuestion()).isNull();
    }
}
