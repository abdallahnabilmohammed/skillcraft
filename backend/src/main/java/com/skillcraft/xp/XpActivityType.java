package com.skillcraft.xp;

public enum XpActivityType {
    VIDEO_COMPLETION(10),
    LESSON_CHECK_PASS(10),
    LESSON_EXERCISE_PASS(20),
    FINAL_BOSS_BONUS(40);

    private final int fixedXp;

    XpActivityType(int fixedXp) {
        this.fixedXp = fixedXp;
    }

    public int fixedXp() {
        return fixedXp;
    }
}
