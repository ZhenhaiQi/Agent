package com.qzh.fithelper.ai.nutrition;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 中文食物营养表：启动时加载 {@code classpath:food-nutrition-zh.csv}，
 * 用「名称 / 别名」做精确匹配，匹配不到时退化为「包含别名」的模糊匹配。
 * <p>
 * 用于校正模型估算（模型容易把家常菜的热量拍高拍低），表里没有的食物再回退到模型自己的估算。
 *
 * @author qizhenhai
 */
@Component
@Slf4j
public class FoodNutritionTable {

    private static final String RESOURCE = "food-nutrition-zh.csv";

    /**
     * 归一化后的名称/别名 → 条目。
     */
    private final Map<String, FoodNutritionEntry> byName = new LinkedHashMap<>();

    /**
     * 别名按长度倒序，模糊匹配时优先匹配更长的别名（「番茄炒蛋」优先于「番茄」）。
     */
    private final List<Map.Entry<String, FoodNutritionEntry>> aliasesByLengthDesc = new ArrayList<>();

    public FoodNutritionTable() {
        load();
    }

    /**
     * 按食物名查表。支持精确匹配（名称或别名）与包含匹配。
     */
    public Optional<FoodNutritionEntry> lookup(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalize(rawName);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }

        FoodNutritionEntry exact = byName.get(normalized);
        if (exact != null) {
            return Optional.of(exact);
        }

        for (Map.Entry<String, FoodNutritionEntry> alias : aliasesByLengthDesc) {
            if (normalized.contains(alias.getKey())) {
                return Optional.of(alias.getValue());
            }
        }
        return Optional.empty();
    }

    public int size() {
        return byName.size();
    }

    private void load() {
        try (InputStream in = FoodNutritionTable.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("找不到营养表资源：" + RESOURCE);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    parseLine(line);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("加载营养表失败：" + RESOURCE, e);
        }

        List<Map.Entry<String, FoodNutritionEntry>> sorted = new ArrayList<>(byName.entrySet());
        sorted.sort(Comparator.comparingInt((Map.Entry<String, FoodNutritionEntry> e) -> e.getKey().length()).reversed());
        aliasesByLengthDesc.addAll(sorted);
        log.info("中文食物营养表已加载：{} 个名称/别名，{} 个食物", byName.size(),
                byName.values().stream().distinct().count());
    }

    private void parseLine(String line) {
        if (line == null || line.isBlank() || line.startsWith("#")) {
            return;
        }
        String[] parts = line.split(",");
        // 允许两种行：名称,别名,kcal,蛋白,碳水,脂肪（六列）或 名称,kcal,蛋白,碳水,脂肪（五列，无别名）
        if (parts.length < 5) {
            log.warn("营养表行格式不对，跳过：{}", line);
            return;
        }
        String name = parts[0].trim();
        String aliasPart = parts.length >= 6 ? parts[1] : "";
        int offset = parts.length >= 6 ? 2 : 1;
        double kcal = Double.parseDouble(parts[offset].trim());
        double protein = Double.parseDouble(parts[offset + 1].trim());
        double carb = Double.parseDouble(parts[offset + 2].trim());
        double fat = Double.parseDouble(parts[offset + 3].trim());
        FoodNutritionEntry entry = new FoodNutritionEntry(name, kcal, protein, carb, fat);

        byName.putIfAbsent(normalize(name), entry);
        for (String alias : aliasPart.split("\\|")) {
            String trimmed = alias.trim();
            if (!trimmed.isEmpty()) {
                byName.putIfAbsent(normalize(trimmed), entry);
            }
        }
    }

    /**
     * 去掉空白、括号注释（如「（熟）」「(生)」）和常见标点，便于匹配。
     */
    private static String normalize(String text) {
        String result = text.replaceAll("[（(【\\[].*?[）)】\\]]", "");
        result = result.replaceAll("[\\s\\-_·、,，。.]+", "");
        return result.trim();
    }
}
