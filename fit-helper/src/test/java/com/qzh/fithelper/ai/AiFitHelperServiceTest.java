package com.qzh.fithelper.ai;

import com.qzh.fithelper.ai.memory.AiChatMessage;
import com.qzh.fithelper.ai.memory.AiChatMessageRepository;
import com.qzh.fithelper.ai.nutrition.FoodAnalysisResult;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.service.Result;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 集成测试：需要真实 MySQL + DeepSeek API Key。
 *
 * @author qizhenhai
 */
@SpringBootTest
class AiFitHelperServiceTest {

    private static final int PREVIEW_LENGTH = 60;

    @Resource
    private AiFitHelperService aiFitHelperService;

    @Resource
    private AiFitHelper aiFitHelper;

    @Resource
    private AiChatMessageRepository repository;

    @Resource
    private ChatMemoryStore chatMemoryStore;

    /**
     * 结构化输出 + 持久化验证：返回 {@code Report} 对象，同时会话照旧落 MySQL。
     */
    @Test
    void chatForReportShouldReturnStructuredOutput() {
        String sessionId = UUID.randomUUID().toString();

        AiFitHelperService.Report report = aiFitHelperService.chatForReport(
                sessionId, "我是振海，男，178cm，82kg，减脂期，请给我 3 条本周可执行的饮食建议");

        System.out.println("\n========== chatForReport ==========");
        System.out.println("name = " + report.name());
        report.suggestionList().forEach(suggestion -> System.out.println("  - " + suggestion));
        System.out.println();

        assertThat(report.name()).isNotBlank();
        assertThat(report.suggestionList()).isNotEmpty();

        // 结构化输出的这一轮同样写进了会话记忆：System + User + AI = 3 条
        List<AiChatMessage> rows = repository.findByMemoryIdOrderByIdAsc(sessionId);
        assertThat(rows).hasSize(3);
        System.out.println("入库行数：" + rows.size() + "，memory_id=" + sessionId);
    }

    @Test
    void chatFit() {
        String sessionId = "123456";
        // 固定 sessionId 便于直接去库里看数据，先清掉上一次运行留下的记录，保证断言稳定
        chatMemoryStore.deleteMessages(sessionId);

        AiFitHelperService.Report report = aiFitHelperService.chatForReport(
                sessionId, "我是振海，男，178cm，78kg，减脂期，我想使用碳循环减脂，给我一个计划");

        // 结构化输出的这一轮同样写进了会话记忆：System + User + AI = 3 条
        List<AiChatMessage> rows = repository.findByMemoryIdOrderByIdAsc(sessionId);
        assertThat(rows).hasSize(3);
        System.out.println("入库行数：" + rows.size() + "，memory_id=" + sessionId);
    }

    @Test
    void chatWithMemory() {
        // 用随机 sessionId，避免历史记忆影响断言
        String sessionId = UUID.randomUUID().toString();

        aiFitHelperService.chat(sessionId, "你好，我是振海，正在做碳循环减脂");
        String reply = aiFitHelperService.chat(sessionId, "我是谁？我正在做什么？");

        assertThat(reply).contains("振海");
    }

    /**
     * 持久化验证：两轮对话后直接查库，打印每一行，并用 ChatMemoryStore 读回来比对。
     */
    @Test
    void chatWithMemoryShouldPersistToMysql() {
        String sessionId = UUID.randomUUID().toString();

        aiFitHelperService.chat(sessionId, "我叫振海，男，30 岁，身高 178，体重 82kg，目标是减脂");
        aiFitHelperService.chat(sessionId, "按我的数据，蛋白质每天吃多少克？");

        // 1. 直接看数据库里的原始行
        List<AiChatMessage> rows = repository.findByMemoryIdOrderByIdAsc(sessionId);
        System.out.println("\n========== ai_chat_message (memory_id=" + sessionId + ") ==========");
        System.out.printf("%-6s %-22s %s%n", "id", "type", "preview");
        for (AiChatMessage row : rows) {
            ChatMessage message = ChatMessageDeserializer.messageFromJson(row.getMessageJson());
            System.out.printf("%-6s %-22s %s%n", row.getId(), typeOf(message), preview(textOf(message)));
        }
        System.out.println("总计 " + rows.size() + " 条，created_at 首行=" + rows.getFirst().getCreatedAt());
        System.out.println();

        // 2. 断言：System + 2 轮 × (User + AI) = 5 条
        assertThat(rows).hasSize(5);
        assertThat(ChatMessageDeserializer.messageFromJson(rows.getFirst().getMessageJson()))
                .isInstanceOf(SystemMessage.class);

        // 3. 从 ChatMemoryStore 反序列化回来，顺序与内容要和库里一致
        List<ChatMessage> restored = chatMemoryStore.getMessages(sessionId);
        assertThat(restored).hasSize(rows.size());
        assertThat(restored).isEqualTo(rows.stream()
                .map(row -> ChatMessageDeserializer.messageFromJson(row.getMessageJson()))
                .toList());
    }

    /**
     * Result 封装：一次回答同时拿到文本、token 用量、RAG 命中的知识片段、结束原因。
     */
    @Test
    void chatWithResultShouldExposeMetadata() {
        String sessionId = UUID.randomUUID().toString();

        Result<String> result = aiFitHelperService.chatWithResult(
                sessionId, "碳水循环的高碳日碳水应该吃多少？");

        System.out.println("\n========== chatWithResult ==========");
        System.out.println("content      = " + preview(result.content()));
        System.out.println("tokenUsage   = " + result.tokenUsage());
        System.out.println("finishReason = " + result.finishReason());
        System.out.println("sources(" + result.sources().size() + "):");
        result.sources().forEach(source -> System.out.println("  - "
                + source.textSegment().metadata().getString(Document.FILE_NAME)));
        System.out.println();

        assertThat(result.content()).isNotBlank();
        assertThat(result.tokenUsage()).isNotNull();
        assertThat(result.tokenUsage().inputTokenCount()).isPositive();
        assertThat(result.finishReason()).isNotNull();
        // 这个问题命中知识库，应该能拿到 RAG 来源
        assertThat(result.sources()).isNotEmpty();
        assertThat(result.sources().stream()
                .map(source -> source.textSegment().metadata().getString(Document.FILE_NAME))
                .toList()).contains("04-fat-loss-and-carb-cycling.md");

        // 带 Result 的调用同样写会话记忆：System + User + AI = 3 条
        assertThat(repository.findByMemoryIdOrderByIdAsc(sessionId)).hasSize(3);
    }


    /**
     * 多模态：deepseek-chat 现在支持图片输入，验证 chat(sessionId, List<Content>) 这条链路能走通。
     */
    @Test
    void chatWithImageShouldWork() {
        String sessionId = UUID.randomUUID().toString();

        ImageContent image = ImageContent.from("iVBORw0KGgoAAAANSUhEUgAAAGAAAABgCAIAAABt+uBvAAABnklEQVR4nO3bwU0EMQxA0dmIJtIQFVEGFVEQuXLhzpUL8yXGdryj/6+gjfXwRlqx8/j++jzs78bJz0wgTiBIIEggSCBIIEggSCBIIEggSCBIIEggSCBIIEggSCBIIEggSCBIIEggSCBIIEggSCDo5djd+ng7/4X5+n7s67HlywuLUPpgVQOt/9LsYqoDWhE09UwVQCuappJpPLXOkf/646mnLzgl6y22SmgK3m7jNjpHzrnjNjpJp/tRoxZobV2fjBnGzXTCJxn304mdxzuoBGg1W5/AqdygfKDVcn2iZnODkoFW4/UJmdANggSCBMoEWu0voOtzukGQQJBAkECQQJBAkECQQJBAkECZQHPrd79q5nSDIIEggZKBZvtr6OKEblA+0Gy8RNdnc4NKgGbLJQqZyg2qAprNlihqnsgNmm2MAicJfovNBkaxM3gHlQPNrUsUfnrKBs1NRhnn5j7ts6r+N533J8m9g2bJKqWekn5Jz2Sj7Nf3iUPIZ1Yhn3puCfQ7n5t/7vyoAQkECQQJBAkECQQJBAkECQQJdJz3A29ghTuHuR8ZAAAAAElFTkSuQmCC", "image/png");
        String reply = aiFitHelperService.chat(sessionId, List.of(
                TextContent.from("这张图主色调是什么？请用一句话回答。"),
                image));

        System.out.println("\n========== chatWithImage ==========");
        System.out.println(reply);
        System.out.println();

        assertThat(reply).isNotBlank();
        assertThat(reply).doesNotContainIgnoringCase("cannot").doesNotContain("无法");
    }


    /**
     * 食物照片分析：多模态输入 → 结构化营养估算（FoodAnalysis）。
     */
    @Test
    void analyzeFoodPhotoShouldReturnNutritionEstimate() throws Exception {
        String sessionId = UUID.randomUUID().toString();

        // 走门面：模型估算后会被本地中文营养表校正，不确定时会要求用户确认
        FoodAnalysisResult result = aiFitHelper.analyzeFoodPhoto(
                sessionId, UserMessage.from(
                        TextContent.from("帮我看看这顿饭的热量、蛋白质、碳水和脂肪"), syntheticMealImage()));
        AiFitHelperService.FoodAnalysis analysis = result.analysis();

        System.out.println("\n========== analyzeFoodPhoto ==========");
        System.out.println("needsConfirm  = " + result.needsConfirmation());
        System.out.println("confirmQuestion = " + result.confirmQuestion());
        System.out.println("totalKcal     = " + analysis.totalKcal());
        System.out.println("totalProteinG = " + analysis.totalProteinG());
        System.out.println("totalCarbG    = " + analysis.totalCarbG());
        System.out.println("totalFatG     = " + analysis.totalFatG());
        analysis.items().forEach(item -> System.out.printf("  - %s %sg %skcal P%s C%s F%s [%s|%s]%n",
                item.name(), item.grams(), item.kcal(), item.proteinG(), item.carbG(), item.fatG(),
                item.confidence(), item.source()));
        System.out.println("note = " + analysis.note());
        System.out.println();

        assertThat(analysis.items()).isNotEmpty();
        System.out.println("按营养表校正的项数 = " + analysis.items().stream()
                .filter(item -> "table".equals(item.source())).count() + " / " + analysis.items().size());
        assertThat(analysis.items()).anyMatch(item -> "table".equals(item.source()));
        assertThat(analysis.totalKcal()).isNotNull().isPositive();
        assertThat(analysis.totalProteinG()).isNotNull();
        assertThat(analysis.totalCarbG()).isNotNull();
        assertThat(analysis.totalFatG()).isNotNull();
        assertThat(analysis.note()).isNotBlank();

        // 这一轮同样写入会话记忆：System + User + AI = 3 条
        List<AiChatMessage> rows = repository.findByMemoryIdOrderByIdAsc(sessionId);
        assertThat(rows).hasSize(3);
        // 图片只落 URL / 占位符，base64 不进库
        String userJson = rows.get(1).getMessageJson();
        System.out.println("user 行 json 长度 = " + userJson.length() + "，内容 = " + userJson);
        assertThat(userJson).doesNotContain("iVBORw0KGgo");
        assertThat(userJson.length()).isLessThan(1000);

        // 合成图没有参照物，模型会给 low confidence → 应该要求用户确认；确认后拿回定稿
        if (result.needsConfirmation()) {
            AiFitHelperService.FoodAnalysis confirmed = aiFitHelper.confirmFoodAnalysis(sessionId).orElseThrow();
            System.out.println("用户确认后 totalKcal = " + confirmed.totalKcal());
            assertThat(confirmed.totalKcal()).isEqualTo(analysis.totalKcal());
        }
    }

    /**
     * 画一张合成"餐盘"图（盘子 + 米饭 + 鸡胸肉 + 西兰花），避免测试依赖外部图片文件。
     */
    private static ImageContent syntheticMealImage() throws Exception {
        BufferedImage image = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(235, 228, 216));
        g.fillRect(0, 0, 320, 240);
        g.setColor(Color.WHITE);
        g.fillOval(30, 10, 260, 220);
        g.setColor(new Color(250, 249, 243));
        g.fillOval(80, 55, 95, 85);
        g.setColor(new Color(196, 146, 96));
        g.fillRoundRect(185, 70, 75, 60, 18, 18);
        g.setColor(new Color(78, 130, 62));
        g.fillOval(120, 150, 55, 45);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return ImageContent.from(Base64.getEncoder().encodeToString(out.toByteArray()), "image/png");
    }

    private static String typeOf(ChatMessage message) {
        if (message instanceof SystemMessage) {
            return "SystemMessage";
        }
        if (message instanceof UserMessage) {
            return "UserMessage";
        }
        if (message instanceof AiMessage) {
            return "AiMessage";
        }
        return message.getClass().getSimpleName();
    }

    private static String textOf(ChatMessage message) {
        if (message instanceof SystemMessage systemMessage) {
            return systemMessage.text();
        }
        if (message instanceof UserMessage userMessage) {
            return userMessage.singleText();
        }
        if (message instanceof AiMessage aiMessage) {
            return aiMessage.text();
        }
        return message.toString();
    }

    private static String preview(String text) {
        String singleLine = text.replaceAll("\\s+", " ");
        return singleLine.length() <= PREVIEW_LENGTH
                ? singleLine
                : singleLine.substring(0, PREVIEW_LENGTH) + "...";
    }
}
