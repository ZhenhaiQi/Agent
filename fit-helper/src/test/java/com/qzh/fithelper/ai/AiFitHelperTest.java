package com.qzh.fithelper.ai;

import com.qzh.fithelper.ai.nutrition.FoodAnalysisCorrector;
import com.qzh.fithelper.ai.nutrition.FoodAnalysisResult;
import com.qzh.fithelper.ai.nutrition.FoodEstimateDraftStore;
import com.qzh.fithelper.ai.nutrition.FoodNutritionTable;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.service.Result;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 纯单元测试：不启动 Spring，不打真实网络，不需要 MySQL 与 API Key。
 *
 * @author qizhenhai
 */
class AiFitHelperTest {

    private final AiFitHelperService service = mock(AiFitHelperService.class);

    private final AiFitHelperToolService toolService = mock(AiFitHelperToolService.class);

    private final FoodEstimateDraftStore draftStore = new FoodEstimateDraftStore();

    private AiFitHelper newHelper() {
        AiFitHelper aiFitHelper = new AiFitHelper();
        ReflectionTestUtils.setField(aiFitHelper, "aiFitHelperService", service);
        ReflectionTestUtils.setField(aiFitHelper, "aiFitHelperToolService", toolService);
        ReflectionTestUtils.setField(aiFitHelper, "foodAnalysisCorrector",
                new FoodAnalysisCorrector(new FoodNutritionTable()));
        ReflectionTestUtils.setField(aiFitHelper, "foodEstimateDraftStore", draftStore);
        return aiFitHelper;
    }

    @Test
    void chat_shouldPassSessionIdAndMessageThrough() {
        when(service.chat("s1", "你好")).thenReturn("你好，我是 AI");

        assertThat(newHelper().chat("s1", "你好")).isEqualTo("你好，我是 AI");
        verify(service).chat("s1", "你好");
    }

    @Test
    void chat_shouldForwardMultimodalContents() {
        UserMessage userMessage = UserMessage.from(
                TextContent.from("这张体态图有什么问题"),
                ImageContent.from("https://example.com/a.png")
        );
        when(service.chat("s1", userMessage.contents())).thenReturn("圆肩");

        assertThat(newHelper().chat("s1", userMessage)).isEqualTo("圆肩");
        verify(service).chat("s1", userMessage.contents());
    }

    @Test
    void chatWithTools_shouldDelegateToToolService() {
        when(toolService.chat("s1", "西红柿炒鸡蛋怎么做")).thenReturn("先炒蛋再炒西红柿");

        assertThat(newHelper().chatWithTools("s1", "西红柿炒鸡蛋怎么做")).isEqualTo("先炒蛋再炒西红柿");
        verify(toolService).chat("s1", "西红柿炒鸡蛋怎么做");
    }

    @Test
    void analyzeFoodPhoto_shouldCorrectEstimateAndNotAskWhenConfident() {
        UserMessage userMessage = UserMessage.from(
                TextContent.from("看看这顿饭多少热量"),
                ImageContent.from("aGVsbG8=", "image/png")
        );
        // 模型把「番茄炒蛋 200g」估成了 500 kcal / 蛋白 99g（离谱值），应该被营养表校正成 172 kcal
        AiFitHelperService.FoodAnalysis raw = new AiFitHelperService.FoodAnalysis(
                List.of(new AiFitHelperService.FoodItem("番茄炒蛋", 200.0, 500, 99.0, 99.0, 99.0, "high", null)),
                500, 99.0, 99.0, 99.0, "份量靠拍照估算，误差 ±20%~30%，请确认");
        when(service.analyzeFoodPhoto("s1", userMessage.contents())).thenReturn(raw);

        FoodAnalysisResult result = newHelper().analyzeFoodPhoto("s1", userMessage);
        AiFitHelperService.FoodAnalysis actual = result.analysis();

        AiFitHelperService.FoodItem item = actual.items().getFirst();
        assertThat(item.kcal()).isEqualTo(172);
        assertThat(item.proteinG()).isEqualTo(9.0);
        assertThat(item.carbG()).isEqualTo(8.0);
        assertThat(item.fatG()).isEqualTo(11.0);
        assertThat(item.source()).isEqualTo(FoodAnalysisCorrector.SOURCE_TABLE);
        assertThat(actual.totalKcal()).isEqualTo(172);
        assertThat(actual.note()).contains("请确认");
        // confidence=high 且查到了营养表 → 不用再问用户
        assertThat(result.needsConfirmation()).isFalse();
        assertThat(result.confirmQuestion()).isNull();
        verify(service).analyzeFoodPhoto("s1", userMessage.contents());
    }

    @Test
    void analyzeFoodPhoto_shouldAskConfirmationWhenUncertain() {
        UserMessage photo = UserMessage.from(ImageContent.from("aGVsbG8=", "image/png"));
        AiFitHelperService.FoodAnalysis raw = new AiFitHelperService.FoodAnalysis(
                List.of(new AiFitHelperService.FoodItem("外婆秘制炖菜", 250.0, 300, 12.0, 20.0, 18.0, "low", null)),
                300, 12.0, 20.0, 18.0, "份量不确定");
        when(service.analyzeFoodPhoto("s1", photo.contents())).thenReturn(raw);

        FoodAnalysisResult result = newHelper().analyzeFoodPhoto("s1", photo);

        assertThat(result.needsConfirmation()).isTrue();
        assertThat(result.confirmQuestion()).contains("外婆秘制炖菜").contains("确认");

        // 用户确认 → 取回草稿
        Optional<AiFitHelperService.FoodAnalysis> confirmed = newHelper().confirmFoodAnalysis("s1");
        assertThat(confirmed).isPresent();
        assertThat(confirmed.get().totalKcal()).isEqualTo(300);
        // 草稿只能取一次
        assertThat(newHelper().confirmFoodAnalysis("s1")).isEmpty();
    }

    @Test
    void confirmFoodAnalysis_shouldRecomputeWithUserGrams() {
        UserMessage photo = UserMessage.from(ImageContent.from("aGVsbG8=", "image/png"));
        AiFitHelperService.FoodAnalysis raw = new AiFitHelperService.FoodAnalysis(
                List.of(new AiFitHelperService.FoodItem("番茄炒蛋", 200.0, 500, 99.0, 99.0, 99.0, "low", null)),
                500, 99.0, 99.0, 99.0, null);
        when(service.analyzeFoodPhoto("s2", photo.contents())).thenReturn(raw);

        AiFitHelper helper = newHelper();
        assertThat(helper.analyzeFoodPhoto("s2", photo).needsConfirmation()).isTrue();

        // 用户说实际只有 300g
        AiFitHelperService.FoodAnalysis confirmed = helper
                .confirmFoodAnalysis("s2", Map.of("番茄炒蛋", 300.0)).orElseThrow();

        assertThat(confirmed.items().getFirst().grams()).isEqualTo(300.0);
        assertThat(confirmed.totalKcal()).isEqualTo(258);   // 86 kcal/100g × 300g
        assertThat(confirmed.totalProteinG()).isEqualTo(13.5);
    }

    @Test
    void chatWithResult_shouldReturnResultWithMetadata() {
        Result<String> expected = Result.<String>builder()
                .content("高碳日碳水 3-5 g/kg")
                .tokenUsage(new TokenUsage(120, 30))
                .sources(List.of(Content.from("《减脂与碳水循环》")))
                .finishReason(FinishReason.STOP)
                .build();
        when(service.chatWithResult("s1", "高碳日吃多少碳水")).thenReturn(expected);

        Result<String> actual = newHelper().chatWithResult("s1", "高碳日吃多少碳水");

        assertThat(actual).isSameAs(expected);
        assertThat(actual.content()).isEqualTo("高碳日碳水 3-5 g/kg");
        assertThat(actual.tokenUsage().inputTokenCount()).isEqualTo(120);
        assertThat(actual.sources()).hasSize(1);
        assertThat(actual.finishReason()).isEqualTo(FinishReason.STOP);
        verify(service).chatWithResult("s1", "高碳日吃多少碳水");
    }
}
