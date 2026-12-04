package com.findback.report;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum Category {
    WALLETS,
    ID_CARDS,
    KEYS,
    ELECTRONICS,
    BAGS,
    CLOTHING,
    BOOKS,
    ACCESSORIES,
    OTHER;

    /**
     * Categories people plausibly confuse when filing a report (an ID card inside a wallet, earphones
     * filed as an accessory). Used by the matching engine's candidate filter; OTHER is compatible with all.
     */
    private static final Map<Category, Set<Category>> RELATED = Map.of(
            WALLETS, EnumSet.of(ID_CARDS),
            ID_CARDS, EnumSet.of(WALLETS),
            ELECTRONICS, EnumSet.of(ACCESSORIES),
            ACCESSORIES, EnumSet.of(ELECTRONICS, CLOTHING, KEYS),
            CLOTHING, EnumSet.of(ACCESSORIES),
            KEYS, EnumSet.of(ACCESSORIES),
            BAGS, EnumSet.noneOf(Category.class),
            BOOKS, EnumSet.noneOf(Category.class));

    public Set<Category> compatibleCategories() {
        if (this == OTHER) {
            return EnumSet.allOf(Category.class);
        }
        EnumSet<Category> result = EnumSet.of(this, OTHER);
        result.addAll(RELATED.getOrDefault(this, Set.of()));
        return result;
    }

    public boolean isCompatibleWith(Category other) {
        return compatibleCategories().contains(other);
    }
}
