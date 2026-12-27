package com.qzh.fithelper.ai.nutrition;

/**
 * 一条中文食物营养成分（每 100 g 可食部）。
 *
 * @author qizhenhai
 */
public record FoodNutritionEntry(
        String name,
        double kcalPer100g,
        double proteinPer100g,
        double carbPer100g,
        double fatPer100g) {
}
