package com.qzh.fithelper.ai.guardrail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯单元测试：敏感词库的加载与匹配。
 *
 * @author qizhenhai
 */
class SensitiveWordStoreTest {

    @TempDir
    Path tempDir;

    private SensitiveWordStore storeWith(String content) throws Exception {
        Path file = tempDir.resolve("sensitive-words.txt");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return new SensitiveWordStore(file.toString());
    }

    @Test
    void shouldIgnoreCommentsAndBlankLines() throws Exception {
        SensitiveWordStore store = storeWith("""
                # 这是注释
                测试禁词A
                  
                # 又一个注释
                testbadword
                """);

        assertThat(store.size()).isEqualTo(2);
        assertThat(store.isEmpty()).isFalse();
    }

    @Test
    void shouldMatchPlainText() throws Exception {
        SensitiveWordStore store = storeWith("测试禁词A\n");

        assertThat(store.containsSensitiveWord("这里有测试禁词A啊")).isTrue();
        assertThat(store.containsSensitiveWord("正常聊健身")).isFalse();
        assertThat(store.containsSensitiveWord(null)).isFalse();
        assertThat(store.containsSensitiveWord("")).isFalse();
    }

    @Test
    void shouldMatchIgnoringSpacesPunctuationAndCase() throws Exception {
        SensitiveWordStore store = storeWith("测试禁词A\ntestbadword\n");

        // 加空格/标点/全角也能命中
        assertThat(store.containsSensitiveWord("测试 禁词-A")).isTrue();
        assertThat(store.containsSensitiveWord("test bad word")).isTrue();
        assertThat(store.containsSensitiveWord("TESTBADWORD")).isTrue();
    }

    @Test
    void shouldBeEmptyWhenFileMissing() {
        SensitiveWordStore store = new SensitiveWordStore(tempDir.resolve("nope.txt").toString());

        assertThat(store.isEmpty()).isTrue();
        assertThat(store.containsSensitiveWord("任何内容")).isFalse();
    }
}
