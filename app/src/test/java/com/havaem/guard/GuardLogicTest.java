package com.havaem.guard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class GuardLogicTest {
    private static final String GMS = "com.google.android.gms";
    private static final String SELF = "com.havaem.guard";

    @Test public void repairKeepsExistingPackagesInOrder() {
        assertEquals("a.b,c.d," + GMS + "," + SELF, SettingsGuard.repairedValue(" a.b, c.d,,a.b", "old.app", GMS, SELF));
    }

    @Test public void repairDoesNotDuplicateTheRequiredItem() {
        assertEquals("a.b," + GMS + "," + SELF, SettingsGuard.repairedValue("a.b," + GMS, null, GMS, SELF));
    }

    @Test public void emptyListIsRestoredFromTheLastGoodValue() {
        assertEquals("a.b,c.d," + GMS + "," + SELF, SettingsGuard.repairedValue(null, "a.b,c.d", GMS, SELF));
        assertEquals("a.b," + GMS + "," + SELF, SettingsGuard.repairedValue(" , ", "a.b", GMS, SELF));
    }

    @Test public void emptyListWithoutHistoryUsesTheDefaults() {
        assertEquals("com.tencent.mm,com.android.vending," + GMS + "," + SELF,
                SettingsGuard.repairedValue("", null, GMS, SELF));
    }

    @Test public void containsPackageMatchesWholeNamesOnly() {
        assertTrue(SettingsGuard.containsPackage("a.b, " + GMS, GMS));
        assertFalse(SettingsGuard.containsPackage(GMS + ".extra", GMS));
        assertFalse(SettingsGuard.containsPackage(null, GMS));
    }

    @Test public void unwatchedTimeHandlesFirstCheckAndReboot() {
        assertEquals(0L, GuardLog.unwatchedMs(-1L, 5000L));
        assertEquals(4000L, GuardLog.unwatchedMs(1000L, 5000L));
        assertEquals(700L, GuardLog.unwatchedMs(9000L, 700L));
    }

    @Test public void repeatedRepairsSlowDownThenRecover() {
        RepairBackoff backoff = new RepairBackoff();
        long now = 1000L;
        assertEquals(RepairBackoff.DEBOUNCE_MS, backoff.delay(now));
        long previous = RepairBackoff.DEBOUNCE_MS;
        for (int i = 1; i <= 50; i++) {
            backoff.onRepair(now);
            long delay = backoff.delay(now);
            assertEquals(i >= 3, backoff.isRepeating(now));
            assertTrue(delay >= previous && delay <= RepairBackoff.MAX_DELAY_MS);
            previous = delay;
            now += delay;
        }
        assertEquals(RepairBackoff.MAX_DELAY_MS, previous);
        now += RepairBackoff.QUIET_MS + 1L;
        assertEquals(RepairBackoff.DEBOUNCE_MS, backoff.delay(now));
    }

    @Test public void sleepListKeepsOtherEntries() {
        List<String> gms = Arrays.asList(GMS);
        assertEquals(GMS, SleepGuard.with(null, gms));
        assertEquals("a.b_" + GMS, SleepGuard.with("a.b", gms));
        assertEquals("a.b_" + GMS, SleepGuard.with("a.b_", gms));
        assertEquals("a.b_c.d", SleepGuard.without("a.b_" + GMS + "_c.d", gms));
        assertEquals("", SleepGuard.without(GMS + "_", gms));
    }

    @Test public void touchingTheSleepListChangesOnlyItsText() {
        assertEquals("a.b_", SleepGuard.touched("a.b"));
        assertEquals("a.b", SleepGuard.touched("a.b_"));
    }

    @Test public void newestApkIsPickedAcrossChannels() {
        String base = "https://github.com/havaem/HAVAEM-GUARD/releases/download/";
        String stable = "<link href=\"https://github.com/havaem/HAVAEM-GUARD/releases/tag/v1.0.9\"/>\n"
                + "    <title>HAVAEMGuard v1.0.9</title>";
        String nightly = stable.replace("tag/v1.0.9", "tag/nightly-3")
                .replace("Guard v1.0.9<", "Guard v1.0.12 (nightly)<");
        String apk = base + "nightly-3/HAVAEMGuard-v1.0.12.apk";
        assertEquals(apk, Updater.newestApk(stable + nightly));
        assertEquals(apk, Updater.newestApk(nightly + stable));
        assertEquals(12, Updater.buildNumber(apk));
        assertEquals(-1, Updater.buildNumber(null));
        assertEquals(-1, Updater.buildNumber("https://example.com/HAVAEMGuard-v1.0.99.apk"));
        assertEquals(-1, Updater.buildNumber(base + "v1/../HAVAEMGuard-v1.0.99999999999.apk"));
        assertNull(Updater.newestApk("<feed></feed>"));
    }

    @Test public void requestsAreSpacedOut() {
        assertTrue(GuardService.isDue(-1L, 5L, 1000L));
        assertFalse(GuardService.isDue(5L, 1004L, 1000L));
        assertTrue(GuardService.isDue(5L, 1005L, 1000L));
    }

    @Test public void onlyTheMissingPackageIsAdded() {
        assertEquals("a.b," + SELF + "," + GMS,
                SettingsGuard.repairedValue("a.b," + SELF, null, GMS, SELF));
    }

    @Test public void chosenAppsAreKeptBesidesTheRequiredItem() {
        assertEquals("a.b," + GMS + ",com.zing.zalo," + SELF,
                SettingsGuard.repairedValue("a.b", null, GMS + ",com.zing.zalo", SELF));
        assertEquals("a.b," + GMS + "," + SELF, SettingsGuard.repairedValue("a.b", null, GMS + ",", SELF));
    }

    @Test public void releasingAnAppLeavesTheOthers() {
        assertEquals("a.b," + GMS, SettingsGuard.without("a.b, com.zing.zalo," + GMS, "com.zing.zalo"));
        assertEquals("com.zing.zalo.beta", SettingsGuard.without("com.zing.zalo.beta", "com.zing.zalo"));
        assertEquals("", SettingsGuard.without(null, "com.zing.zalo"));
    }

    @Test public void placeholdersAreFilledIn() {
        assertEquals("OK 09:30, 3 / 3", NotificationStyle.fill("OK {time}, {repairs} / {repairs}", "09:30", 3));
        assertEquals("{other} plain", NotificationStyle.fill("{other} plain", "09:30", 3));
    }

    @Test public void ownNotificationTextNeverHidesAProblem() {
        assertEquals("auto", NotificationStyle.pick("  ", "auto", false));
        assertEquals("mine", NotificationStyle.pick(" mine ", "auto", false));
        assertEquals("problem", NotificationStyle.pick("mine", "problem", true));
    }
}
