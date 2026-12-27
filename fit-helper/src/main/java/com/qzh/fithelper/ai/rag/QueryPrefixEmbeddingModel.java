package com.qzh.fithelper.ai.rag;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;

import java.util.List;

/**
 * 给「查询」加检索指令前缀的 EmbeddingModel 装饰器。
 * <p>
 * bge-small-zh-v1.5 官方建议在查询侧加 {@code 为这个句子生成表示以用于检索相关文章：} 前缀，
 * 文档侧不加。langchain4j 的进程内实现不会自动加，所以这里包一层：
 * 入库用原始模型，检索用本装饰器。
 *
 * @author qizhenhai
 */
public class QueryPrefixEmbeddingModel implements EmbeddingModel {

    private final EmbeddingModel delegate;
    private final String queryInstruction;

    public QueryPrefixEmbeddingModel(EmbeddingModel delegate, String queryInstruction) {
        this.delegate = delegate;
        this.queryInstruction = queryInstruction;
    }

    @Override
    public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
        List<TextSegment> prefixed = segments.stream()
                .map(segment -> TextSegment.from(queryInstruction + segment.text()))
                .toList();
        return delegate.embedAll(prefixed);
    }

    @Override
    public int dimension() {
        return delegate.dimension();
    }
}
