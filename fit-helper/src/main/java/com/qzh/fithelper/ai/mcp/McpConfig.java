package com.qzh.fithelper.ai.mcp;

import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import dev.langchain4j.service.tool.ToolProvider;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * MCP 接入（两个 stdio 服务）：
 * <ul>
 *   <li><b>openfoodfacts-mcp</b>：Open Food Facts 开放食品库，查包装食品/饮料的条码与营养；</li>
 *   <li><b>@pipeworx/mcp-pubmed</b>：PubMed 生物医学文献检索（NCBI E-utilities），
 *       用于「有没有研究支持」这类循证问题。</li>
 * </ul>
 * 都只放行只读查询工具（写操作/元工具一律过滤掉），避免模型乱用。
 * 启动失败不会让应用起不来：对应客户端降级为空，只打 warn。
 * 开关：{@code fithelper.mcp.enabled=false} 可整体关闭。
 *
 * @author qizhenhai
 */
@Configuration
@Slf4j
public class McpConfig {

    /**
     * Open Food Facts 要求带 User-Agent 标识调用方。
     */
    private static final String OFF_USER_AGENT_PROPERTY =
            "${fithelper.mcp.off.user-agent:fit-helper/1.0 (https://github.com/ZhenhaiQi/Agent)}";

    /**
     * Open Food Facts：只放行只读查询；add_or_edit_product / upload_image / select_image / call_api 等写操作不要。
     */
    private static final List<String> OFF_ALLOWED_TOOLS = List.of(
            "get_product",
            "search_products_standard",
            "search_products_lucene",
            "autocomplete");

    /**
     * PubMed：只放行「搜索 + 看摘要 + 看引用信息」，引用关系/全文/统计类工具用不上就先不放。
     */
    private static final List<String> PUBMED_ALLOWED_TOOLS = List.of(
            "search_pubmed",
            "pubmed_get_summary",
            "pubmed_get_abstract");

    @Value("${fithelper.mcp.enabled:true}")
    private boolean enabled;

    @Value(OFF_USER_AGENT_PROPERTY)
    private String userAgent;

    private final List<McpClient> clients = new ArrayList<>();

    @Bean
    public ToolProvider mcpToolProvider() {
        if (!enabled) {
            log.info("MCP 已关闭（fithelper.mcp.enabled=false），不加载外部工具");
            return McpToolProvider.builder().mcpClients(List.of()).build();
        }

        List<String> allowedTools = new ArrayList<>();
        McpClient offClient = startClient("openfoodfacts", "Open Food Facts",
                List.of("npx", "-y", "openfoodfacts-mcp@3.0.1"),
                Map.of("OFF_USER_AGENT", userAgent));
        if (offClient != null) {
            clients.add(offClient);
            allowedTools.addAll(OFF_ALLOWED_TOOLS);
        }

        McpClient pubmedClient = startClient("pubmed", "PubMed",
                List.of("npx", "-y", "@pipeworx/mcp-pubmed@1.2.1"), Map.of());
        if (pubmedClient != null) {
            clients.add(pubmedClient);
            allowedTools.addAll(PUBMED_ALLOWED_TOOLS);
        }

        if (clients.isEmpty()) {
            return McpToolProvider.builder().mcpClients(List.of()).build();
        }
        log.info("MCP 工具就绪：放行 {}", allowedTools);
        return McpToolProvider.builder()
                .mcpClients(clients)
                .filterToolNames(allowedTools)
                .build();
    }

    private McpClient startClient(String key, String displayName, List<String> command, Map<String, String> env) {
        try {
            McpTransport transport = new StdioMcpTransport.Builder()
                    .command(command)
                    .environment(env)
                    .logEvents(false)
                    .build();
            McpClient client = new DefaultMcpClient.Builder()
                    .transport(transport)
                    .key(key)
                    .clientName("fit-helper")
                    .build();
            log.info("{} MCP 就绪：共 {} 个工具", displayName, client.listTools().size());
            return client;
        } catch (Exception e) {
            log.warn("{} MCP 启动失败，本实例不提供该组工具（{}）。"
                    + "可检查 npx 是否在 PATH 中，或设置 fithelper.mcp.enabled=false 关闭", displayName, e.getMessage());
            return null;
        }
    }

    @PreDestroy
    public void close() {
        for (McpClient client : clients) {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("关闭 MCP 客户端失败", e);
            }
        }
    }
}
