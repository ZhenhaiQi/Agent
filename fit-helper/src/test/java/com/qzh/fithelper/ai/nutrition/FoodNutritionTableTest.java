package com.qzh.fithelper.ai.nutrition;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯单元测试：中文食物营养表的加载与匹配。
 *
 * @author qizhenhai
 */
class FoodNutritionTableTest {

    private final FoodNutritionTable table = new FoodNutritionTable();

    @Test
    void shouldLoadTable() {
        assertThat(table.size()).isGreaterThan(100);
    }

    @Test
    void lookup_shouldMatchNameExactly() {
        FoodNutritionEntry entry = table.lookup("番茄炒蛋").orElseThrow();

        assertThat(entry.name()).isEqualTo("番茄炒蛋");
        assertThat(entry.kcalPer100g()).isEqualTo(86.0);
        assertThat(entry.proteinPer100g()).isEqualTo(4.5);
    }

    @Test
    void lookup_shouldMatchAlias() {
        // 别名：西红柿炒鸡蛋 → 番茄炒蛋
        FoodNutritionEntry entry = table.lookup("西红柿炒鸡蛋").orElseThrow();

        assertThat(entry.name()).isEqualTo("番茄炒蛋");
    }

    @Test
    void lookup_shouldIgnoreBracketsAndSpaces() {
        assertThat(table.lookup("鸡胸肉（熟）")).isPresent()
                .get().extracting(FoodNutritionEntry::name).isEqualTo("鸡胸肉");
    }

    @Test
    void lookup_shouldFallbackToContainMatch() {
        // 「一碗白米饭」包含别名「白米饭」→ 米饭
        FoodNutritionEntry entry = table.lookup("一碗白米饭").orElseThrow();

        assertThat(entry.name()).isEqualTo("米饭");
    }

    @Test
    void lookup_shouldPreferLongerAlias() {
        // 「番茄炒蛋」应命中炒菜而不是「番茄」
        assertThat(table.lookup("番茄炒蛋").orElseThrow().name()).isEqualTo("番茄炒蛋");
    }

    @Test
    void lookup_shouldReturnEmptyForUnknownFood() {
        assertThat(table.lookup("神秘黑暗料理")).isEmpty();
        assertThat(table.lookup("")).isEmpty();
        assertThat(table.lookup(null)).isEmpty();
    }
}
