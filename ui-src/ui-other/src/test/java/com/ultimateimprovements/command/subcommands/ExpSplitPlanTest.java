package com.ultimateimprovements.command.subcommands;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure math of {@code /ui expsplit -l}: how many levels leave the bar and how
 * much XP goes into the bottle.
 */
class ExpSplitPlanTest {

    @Test
    void withoutCapTheWholeBarIsSplit() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(10, 0f, 0);

        assertEquals(ExpSplitSubcommand.getXpFromLevels(10), plan.amount());
        assertEquals(0, plan.remainingLevel());
        assertEquals(0, plan.remainingXp());
        assertFalse(plan.capped());
        assertFalse(plan.partial());
        assertEquals(10, plan.levels());
    }

    @Test
    void capEqualToLevelSplitsEverythingAndIsCapped() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(10, 0f, 10);

        assertEquals(ExpSplitSubcommand.getXpFromLevels(10), plan.amount());
        assertEquals(0, plan.remainingLevel());
        assertTrue(plan.capped());
        assertFalse(plan.partial());
    }

    @Test
    void capAboveLevelSplitsEverythingAndIsCapped() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(10, 0f, 50);

        assertEquals(ExpSplitSubcommand.getXpFromLevels(10), plan.amount());
        assertEquals(0, plan.remainingLevel());
        assertTrue(plan.capped());
    }

    @Test
    void capBelowLevelTakesOnlyTheTopLevels() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(10, 0f, 5);

        assertEquals(ExpSplitSubcommand.getXpFromLevels(10) - ExpSplitSubcommand.getXpFromLevels(5),
                plan.amount());
        assertEquals(5, plan.remainingLevel());
        assertEquals(ExpSplitSubcommand.getXpFromLevels(5), plan.remainingXp());
        assertFalse(plan.capped());
        assertTrue(plan.partial());
        assertEquals(5, plan.levels());
    }

    @Test
    void capBelowLevelKeepsTheBarFraction() {
        float progress = 0.5f;
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(10, progress, 5);

        int total = ExpSplitSubcommand.getXpFromLevels(10)
                + (int) (ExpSplitSubcommand.getXpForLevel(10) * progress);
        int remaining = ExpSplitSubcommand.getXpFromLevels(5)
                + (int) (ExpSplitSubcommand.getXpForLevel(5) * progress);

        assertEquals(total - remaining, plan.amount());
        assertEquals(remaining, plan.remainingXp());
        assertEquals(5, plan.remainingLevel());
    }

    @Test
    void capOfOneTakesExactlyOneLevel() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(10, 0f, 1);

        assertEquals(ExpSplitSubcommand.getXpForLevel(9), plan.amount());
        assertEquals(9, plan.remainingLevel());
    }

    @Test
    void levelZeroWithPartialBarStillSplitsSomething() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(0, 0.5f, 0);

        assertEquals((int) (ExpSplitSubcommand.getXpForLevel(0) * 0.5f), plan.amount());
        assertEquals(0, plan.remainingLevel());
        assertFalse(plan.capped());
    }

    @Test
    void levelZeroWithCapSplitsEverythingAndIsCapped() {
        ExpSplitSubcommand.SplitPlan plan = ExpSplitSubcommand.plan(0, 0.5f, 1);

        assertEquals((int) (ExpSplitSubcommand.getXpForLevel(0) * 0.5f), plan.amount());
        assertTrue(plan.capped());
    }

    @Test
    void invalidMaxLevelsAreDeclined() {
        for (String value : new String[]{"0", "-1", "-0.5", "NaN", "Infinity", "-Infinity", "abc", "0.5"}) {
            assertNull(ExpSplitSubcommand.parseMaxLevel(value), value + " must be declined");
        }
    }

    @Test
    void validMaxLevelsAreFloored() {
        assertEquals(5, ExpSplitSubcommand.parseMaxLevel("5").intValue());
        assertEquals(5, ExpSplitSubcommand.parseMaxLevel("5.9").intValue());
        assertEquals(1, ExpSplitSubcommand.parseMaxLevel("1").intValue());
    }
}
