package de.nxy.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.core.Confidence;
import de.nxy.anticheat.core.ViolationLedger;
import de.nxy.anticheat.fakebase.FakeBaseLayout;
import de.nxy.anticheat.util.ApproachTracker;
import de.nxy.anticheat.util.Buffer;
import de.nxy.anticheat.util.ClickAnalyzer;
import de.nxy.anticheat.util.DigPathAnalyzer;
import de.nxy.anticheat.util.EvidenceTracker;
import de.nxy.anticheat.util.EvidenceTracker.Signal;
import de.nxy.anticheat.util.Geometry;
import de.nxy.anticheat.util.RateWindow;
import de.nxy.anticheat.util.TimerBalance;
import java.util.EnumSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LogicTest {

    @Test
    void violationsDecayOverTime() {
        ViolationLedger ledger = new ViolationLedger();
        assertEquals(10, ledger.add(CheckType.FLY, 10, 0.5, 0), 0.001);
        assertEquals(5, ledger.get(CheckType.FLY, 0.5, 10_000), 0.001);
        assertEquals(0, ledger.get(CheckType.FLY, 0.5, 60_000), 0.001);
    }

    @Test
    void heuristicChecksNeverReachHighConfidence() {
        assertEquals(Confidence.MEDIUM, Confidence.of(CheckType.FREECAM, 100));
        assertEquals(Confidence.HIGH, Confidence.of(CheckType.FLY, 100));
        assertEquals(Confidence.MEDIUM, Confidence.of(CheckType.FREECAM, 5));
    }

    @Test
    void bufferNeedsRepeatedFailures() {
        Buffer buffer = new Buffer();
        assertFalse(buffer.fail(3));
        assertFalse(buffer.fail(3));
        assertTrue(buffer.fail(3));
    }

    @Test
    void rateWindowForgetsOldEvents() {
        RateWindow window = new RateWindow(1000);
        for (int i = 0; i < 5; i++) {
            window.hit(i * 10);
        }
        assertEquals(1, window.hit(5000));
    }

    @Test
    void timerIgnoresNormalSpeedAndDetectsFastClients() {
        TimerBalance normal = new TimerBalance(50, -3000);
        TimerBalance fast = new TimerBalance(50, -3000);
        double normalBalance = 0;
        double fastBalance = 0;
        for (int i = 0; i < 200; i++) {
            normalBalance = normal.packet(i * 50_000_000L);
            fastBalance = fast.packet(i * 40_000_000L);
        }
        assertEquals(0, normalBalance, 0.001);
        assertTrue(fastBalance > 500);
    }

    @Test
    void robotClicksHaveNoDeviation() {
        ClickAnalyzer analyzer = new ClickAnalyzer(10);
        ClickAnalyzer.Result result = null;
        for (int i = 0; i <= 10; i++) {
            result = analyzer.click(i * 70L);
        }
        assertNotNull(result);
        assertEquals(0, result.deviationMillis(), 0.001);
        assertNull(analyzer.click(100_000));
    }

    @Test
    void freecamNeedsSeveralSignalsAndInteractions() {
        EvidenceTracker tracker = new EvidenceTracker(30_000);
        for (int i = 0; i < 20; i++) {
            assertFalse(tracker.add(EnumSet.of(Signal.OUT_OF_VIEW), i, 3, 2), "eine Signalart reicht nie");
        }
        assertTrue(tracker.add(EnumSet.of(Signal.NO_LINE_OF_SIGHT), 100, 3, 2));
        EvidenceTracker single = new EvidenceTracker(30_000);
        assertFalse(single.add(EnumSet.allOf(Signal.class), 0, 1, 1), "eine Interaktion reicht nie");
    }

    @Test
    void digPathCountsTargetedTurns() {
        DigPathAnalyzer analyzer = new DigPathAnalyzer();
        for (int x = 0; x < 16; x++) {
            analyzer.stone(x, 0, 0);
        }
        // Scharfe Kurve direkt auf eine verdeckte Ader zu
        for (int z = 1; z <= 8; z++) {
            analyzer.stone(15, 0, z);
        }
        assertTrue(analyzer.ore(15, 0, 10, true));
        assertEquals(1, analyzer.report().targetedTurns());
        assertFalse(analyzer.ore(15, 0, 11, true), "gleiche Ader zählt nicht doppelt");
    }

    @Test
    void straightTunnelIsNotATargetedTurn() {
        DigPathAnalyzer analyzer = new DigPathAnalyzer();
        for (int x = 0; x < 24; x++) {
            analyzer.stone(x, 0, 0);
        }
        analyzer.ore(25, 0, 0, true);
        assertEquals(0, analyzer.report().targetedTurns());
    }

    @Test
    void approachIsReportedOnce() {
        ApproachTracker tracker = new ApproachTracker(30, 0, 0, 0, 0, 0);
        int reactions = 0;
        for (int x = 2; x <= 20; x += 2) {
            if (tracker.update(x, 0, 0) == ApproachTracker.Reaction.APPROACH) {
                reactions++;
            }
        }
        assertEquals(1, reactions);
    }

    @Test
    void routeChangeIsDetected() {
        ApproachTracker tracker = new ApproachTracker(40, 0, 0, 0, 0, 0);
        boolean changed = false;
        for (int z = 2; z <= 6; z += 2) {
            tracker.update(0, 0, z);
        }
        for (int i = 1; i <= 6; i++) {
            changed |= tracker.update(i * 2, 0, 6 - i * 0.3) == ApproachTracker.Reaction.ROUTE_CHANGE;
        }
        assertTrue(changed);
    }

    @Test
    void geometry() {
        assertEquals(2, Geometry.distanceToBox(3, 0.5, 0.5, 0, 0, 0, 1, 1, 1), 0.001);
        assertEquals(20, Geometry.yawDifference(350, 10), 0.001);
        assertFalse(Geometry.faceVisible(0.5, 0, 0.5, 0, 0, 0, 0, 1, 0));
        assertTrue(Geometry.faceVisible(0.5, 3, 0.5, 0, 0, 0, 0, 1, 0));
    }

    @Test
    void everyFakeBaseStyleProducesBlocks() {
        for (FakeBaseLayout.Style style : FakeBaseLayout.Style.values()) {
            assertFalse(FakeBaseLayout.generate(style, new Random(1)).isEmpty(), style.name());
        }
    }
}
