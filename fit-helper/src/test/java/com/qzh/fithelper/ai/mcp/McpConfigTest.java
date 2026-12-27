package com.qzh.fithelper.ai.mcp;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.service.tool.ToolProvider;
import dev.langchain4j.service.tool.ToolProviderRequest;
import dev.langchain4j.service.tool.ToolProviderResult;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 集成测试：验证两个 MCP（Open Food Facts + PubMed）通过 stdio 起来后，只放行了只读查询工具。
 * 依赖本机 npx（node 已在 PATH 中）。
 *
 * @author qizhenhai
 */
@SpringBootTest
class McpConfigTest {

    @Resource
    private ToolProvider toolProvider;

    @Test
    void shouldExposeOnlyReadOnlyTools() {
        ToolProviderResult result = toolProvider.provideTools(
                new ToolProviderRequest(null, UserMessage.from("蛋白质吃多少能减肥")));

        Set<String> names = result.tools().keySet().stream()
                .map(ToolSpecification::name)
                .collect(Collectors.toSet());

        System.out.println("\n========== MCP tools (" + names.size() + ") ==========");
        names.forEach(name -> System.out.println("  - " + name));

        // Open Food Facts：只读查询
        assertThat(names).contains("get_product", "search_products_standard", "search_products_lucene", "autocomplete");
        // PubMed：文献检索
        assertThat(names).contains("search_pubmed", "pubmed_get_summary", "pubmed_get_abstract");
        // 写操作和元工具必须被过滤掉
        assertThat(names).doesNotContain("add_or_edit_product", "upload_image", "select_image", "call_api", "get_skill");
        // 工具总数控制住（每次请求都会带上，太多费 token）
        assertThat(names.size()).isLessThanOrEqualTo(10);
    }
}
