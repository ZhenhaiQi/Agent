package com.qzh.fithelper.ai.guardrail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 敏感词库（政治 / 暴力 / 色情等），词条来自**本地私有文件**，不随仓库提交。
 * <p>
 * 默认路径 {@code config/sensitive-words.txt}（已在 .gitignore 中忽略），
 * 可用配置 {@code fithelper.guardrail.sensitive-words-path} 或环境变量 {@code SENSITIVE_WORDS_PATH} 覆盖，
 * 支持 {@code classpath:} 前缀。文件不存在/为空时只打一条 warn，护栏放行所有内容。
 * <p>
 * 匹配时做归一化（NFKC + 小写 + 去掉空白和标点），所以「某 个 词」这类加空格/标点的绕过也能命中。
 * 对外只暴露「是否命中」的布尔值，不会泄露命中的是哪个词。
 *
 * @author qizhenhai
 */
@Component
@Slf4j
public class SensitiveWordStore {

    private static final String CLASSPATH_PREFIX = "classpath:";

    private final List<String> words;

    public SensitiveWordStore(
            @Value("${fithelper.guardrail.sensitive-words-path:config/sensitive-words.txt}") String path) {
        this.words = load(path);
        if (words.isEmpty()) {
            log.warn("敏感词库为空或不存在（{}），护栏不会拦截任何内容", path);
        } else {
            log.info("敏感词库已加载：{} 条（来源 {}）", words.size(), path);
        }
    }

    public boolean isEmpty() {
        return words.isEmpty();
    }

    public int size() {
        return words.size();
    }

    /**
     * 文本是否命中敏感词。入参可以为 null。
     */
    public boolean containsSensitiveWord(String text) {
        if (words.isEmpty() || text == null || text.isEmpty()) {
            return false;
        }
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return false;
        }
        for (String word : words) {
            if (normalized.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * NFKC + 小写 + 只保留字母/数字（中文字符属于字母），去掉空白和标点。
     */
    static String normalize(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(normalized.length());
        normalized.codePoints()
                .filter(Character::isLetterOrDigit)
                .forEach(builder::appendCodePoint);
        return builder.toString();
    }

    private static List<String> load(String location) {
        List<String> result = new ArrayList<>();
        if (location == null || location.isBlank()) {
            return result;
        }
        try {
            List<String> lines = readLines(location.trim());
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                String normalized = normalize(trimmed);
                if (!normalized.isEmpty() && !result.contains(normalized)) {
                    result.add(normalized);
                }
            }
        } catch (IOException e) {
            log.warn("读取敏感词库失败（{}）：{}", location, e.getMessage());
        }
        return result;
    }

    private static List<String> readLines(String location) throws IOException {
        if (location.startsWith(CLASSPATH_PREFIX)) {
            String resource = location.substring(CLASSPATH_PREFIX.length());
            try (InputStream in = SensitiveWordStore.class.getClassLoader().getResourceAsStream(resource)) {
                if (in == null) {
                    return List.of();
                }
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    return reader.lines().toList();
                }
            }
        }
        Path file = Path.of(location);
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return reader.lines().toList();
        }
    }
}
