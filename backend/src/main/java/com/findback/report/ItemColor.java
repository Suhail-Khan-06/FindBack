package com.findback.report;

import java.util.Set;

public enum ItemColor {
    BLACK,
    WHITE,
    GREY,
    SILVER,
    GOLD,
    BLUE,
    RED,
    GREEN,
    YELLOW,
    ORANGE,
    PINK,
    PURPLE,
    BROWN,
    BEIGE,
    MULTICOLOR;

    /** Pairs that people commonly describe interchangeably (lighting, wear, naming habits). */
    private static final Set<Set<ItemColor>> RELATED = Set.of(
            Set.of(BLACK, GREY), Set.of(GREY, SILVER), Set.of(SILVER, WHITE), Set.of(GOLD, YELLOW),
            Set.of(BROWN, BEIGE), Set.of(RED, PINK), Set.of(RED, ORANGE), Set.of(ORANGE, YELLOW),
            Set.of(BLUE, PURPLE), Set.of(PINK, PURPLE), Set.of(BEIGE, WHITE), Set.of(GOLD, BEIGE));

    public boolean isRelatedTo(ItemColor other) {
        return this != other && RELATED.contains(Set.of(this, other));
    }
}
