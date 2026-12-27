package com.qzh.fithelper.ai.rag;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RAG 检索验证：启动时把 doc/*.md 建索引，再按问题检索，看命中的文档对不对。
 *
 * @author qizhenhai
 */
@SpringBootTest
class AiRagConfigTest {

    @Resource
    private InMemoryEmbeddingStore<TextSegment> embeddingStore;

    @Resource
    private ContentRetriever contentRetriever;

    @Test
    void embeddingStoreShouldBePopulated() {
        System.out.println("向量片段总数：" + embeddingStore.size());
        assertThat(embeddingStore.size()).isGreaterThan(20);
    }

    @ParameterizedTest
    @CsvSource({
            "碳水循环高碳日碳水吃多少, 04-fat-loss-and-carb-cycling.md",
            "Mifflin-St Jeor 怎么算基础代谢, 01-energy-and-macros.md",
            "100克鸡胸肉有多少蛋白质, 02-food-sources.md",
            "深蹲做几组几次合适, 03-training-principles.md|05-muscle-gain-and-beginner-plan.md",
            "训练时胸痛是不是要停下来, 06-safety-and-red-flags.md",
            "肌酸每天吃多少克, 07-recovery-and-lifestyle.md"
    })
    void shouldRetrieveFromExpectedDocument(String query, String expectedFileNames) {
        List<Content> contents = contentRetriever.retrieve(Query.from(query));

        System.out.println("\n查询：" + query);
        for (Content content : contents) {
            TextSegment segment = content.textSegment();
            System.out.printf("  [%s] %s%n",
                    segment.metadata().getString(Document.FILE_NAME),
                    segment.text().lines().findFirst().orElse(""));
        }

        Set<String> expected = Set.of(expectedFileNames.split("\\|"));
        assertThat(contents).isNotEmpty();
        String topFileName = contents.getFirst().textSegment().metadata().getString(Document.FILE_NAME);
        assertThat(expected)
                .as("Top1 命中应来自预期文档，实际是 %s", topFileName)
                .contains(topFileName);
    }

    @Test
    void shouldNotInjectContextWhenNothingRelevant() {
        List<Content> contents = contentRetriever.retrieve(Query.from("今天天气怎么样"));

        System.out.println("\n无关查询命中片段数：" + contents.size());
        assertThat(contents).isEmpty();
    }
}
