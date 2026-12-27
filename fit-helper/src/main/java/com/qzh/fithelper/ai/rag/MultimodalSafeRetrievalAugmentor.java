package com.qzh.fithelper.ai.rag;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.rag.AugmentationRequest;
import dev.langchain4j.rag.AugmentationResult;
import dev.langchain4j.rag.RetrievalAugmentor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 包一层 {@code DefaultRetrievalAugmentor}，让带图片的多模态消息也能走 RAG。
 * <p>
 * 原因：{@code DefaultRetrievalAugmentor.augment()} 第一件事就是 {@code userMessage.singleText()}，
 * 遇到「文本 + 图片」的消息会直接抛
 * {@code Expecting single text content, but got: [...]}。
 * 这里的做法是：取出文本部分交给 delegate 检索，再把「原文本 + 检索结果」和图片重新拼成一条消息。
 *
 * @author qizhenhai
 */
public class MultimodalSafeRetrievalAugmentor implements RetrievalAugmentor {

    private final RetrievalAugmentor delegate;

    public MultimodalSafeRetrievalAugmentor(RetrievalAugmentor delegate) {
        this.delegate = delegate;
    }

    @Override
    public AugmentationResult augment(AugmentationRequest request) {
        if (!(request.chatMessage() instanceof UserMessage userMessage) || userMessage.contents().size() <= 1) {
            return delegate.augment(request);
        }

        String text = userMessage.contents().stream()
                .filter(TextContent.class::isInstance)
                .map(content -> ((TextContent) content).text())
                .reduce((left, right) -> left + "\n" + right)
                .orElse("");
        List<dev.langchain4j.data.message.Content> nonTextContents = userMessage.contents().stream()
                .filter(content -> !(content instanceof TextContent))
                .toList();

        // 纯图片没有问题文本可检索，原样返回
        if (text.isBlank()) {
            return new AugmentationResult(userMessage, List.of());
        }

        AugmentationResult augmented = delegate.augment(
                new AugmentationRequest(UserMessage.from(text), request.metadata()));

        List<dev.langchain4j.data.message.Content> merged = new ArrayList<>();
        merged.add(TextContent.from(((UserMessage) augmented.chatMessage()).singleText()));
        merged.addAll(nonTextContents);

        return new AugmentationResult(UserMessage.from(merged), augmented.contents());
    }

    @Override
    public CompletableFuture<AugmentationResult> augmentAsync(AugmentationRequest request) {
        return CompletableFuture.completedFuture(augment(request));
    }
}
