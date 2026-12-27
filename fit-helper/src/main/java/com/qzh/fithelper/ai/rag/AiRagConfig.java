package com.qzh.fithelper.ai.rag;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.bgesmallzhv15q.BgeSmallZhV15QuantizedEmbeddingModel;
import dev.langchain4j.rag.DefaultRetrievalAugmentor;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * RAG：把 {@code classpath:doc/*.md} 里的知识文档切块、向量化，建成内存向量库，
 * 并暴露 {@link ContentRetriever} 供 AI Service 在回答前检索。
 * <p>
 * 向量化用本地的 bge-small-zh-v1.5（ONNX 量化），不依赖外部 embedding API；
 * 索引在启动时构建，文档更新后重启即可生效。
 *
 * @author qizhenhai
 */
@Configuration
@Slf4j
public class AiRagConfig {

    private static final String DOC_PATTERN = "classpath*:doc/*.md";
    private static final String META_TITLE = "title";

    /**
     * 单个片段的字符上限，以及相邻片段的重叠量。
     * <p>
     * 注意：{@code DocumentSplitters.recursive(int, int)} 这个两参重载是按<b>字符</b>计的
     *（内部 tokenCountEstimator 为 null）；中文场景下 1 字≈0.6～1 个 token，320 字远低于 bge 的 512 上限。
     */
    private static final int SEGMENT_MAX_CHARS = 320;
    private static final int SEGMENT_OVERLAP_CHARS = 40;

    /**
     * 每次检索最多带几段、以及相似度下限（低于该值的不注入上下文）。
     */
    private static final int MAX_RESULTS = 5;
    private static final double MIN_SCORE = 0.70;

    /**
     * bge-small-zh-v1.5 官方建议的查询侧指令前缀（文档侧不加）。
     */
    private static final String QUERY_INSTRUCTION = "为这个句子生成表示以用于检索相关文章：";

    @Bean
    public EmbeddingModel embeddingModel() {
        return new BgeSmallZhV15QuantizedEmbeddingModel();
    }

    @Bean
    public EmbeddingStore<TextSegment> embeddingStore(EmbeddingModel embeddingModel) {
        long start = System.currentTimeMillis();
        InMemoryEmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();
        List<Document> documents = loadDocuments();

        EmbeddingStoreIngestor.builder()
                .documentSplitter(DocumentSplitters.recursive(SEGMENT_MAX_CHARS, SEGMENT_OVERLAP_CHARS))
                // 给每个片段加上文档标题，避免切块后丢失主题信息
                .textSegmentTransformer(segment -> TextSegment.from(
                        "《" + segment.metadata().getString(META_TITLE) + "》\n" + segment.text(),
                        segment.metadata()))
                .embeddingModel(embeddingModel)
                .embeddingStore(store)
                .build()
                .ingest(documents);

        log.info("RAG 知识库就绪：{} 篇文档 → {} 个片段，耗时 {} ms",
                documents.size(), store.size(), System.currentTimeMillis() - start);
        return store;
    }

    @Bean
    public ContentRetriever contentRetriever(EmbeddingStore<TextSegment> embeddingStore,
                                             EmbeddingModel embeddingModel) {
        return EmbeddingStoreContentRetriever.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(new QueryPrefixEmbeddingModel(embeddingModel, QUERY_INSTRUCTION))
                .maxResults(MAX_RESULTS)
                .minScore(MIN_SCORE)
                .build();
    }

    /**
     * 给 AI Service 用的检索增强器。
     * <p>
     * 包了一层 {@link MultimodalSafeRetrievalAugmentor}，否则带图片的消息会在
     * {@code DefaultRetrievalAugmentor#augment} 里的 {@code singleText()} 抛异常。
     */
    @Bean
    public RetrievalAugmentor retrievalAugmentor(ContentRetriever contentRetriever) {
        return new MultimodalSafeRetrievalAugmentor(
                DefaultRetrievalAugmentor.builder()
                        .contentRetriever(contentRetriever)
                        .build());
    }

    private static List<Document> loadDocuments() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(DOC_PATTERN);
            Arrays.sort(resources, Comparator.comparing(resource -> String.valueOf(resource.getFilename())));
            List<Document> documents = new ArrayList<>(resources.length);
            for (Resource resource : resources) {
                String text = resource.getContentAsString(StandardCharsets.UTF_8);
                String fileName = resource.getFilename();
                Metadata metadata = new Metadata()
                        .put(Document.FILE_NAME, fileName)
                        .put(META_TITLE, titleOf(text, fileName));
                documents.add(Document.from(text, metadata));
            }
            return documents;
        } catch (IOException e) {
            throw new IllegalStateException("加载 RAG 文档失败：" + DOC_PATTERN, e);
        }
    }

    /**
     * 取 Markdown 首个一级标题作为标题，没有就退回文件名。
     */
    private static String titleOf(String text, String fileName) {
        for (String line : text.split("\n")) {
            if (line.startsWith("# ")) {
                return line.substring(2).trim();
            }
        }
        return fileName == null ? "" : fileName.replaceAll("\\.md$", "");
    }
}
