package io.github.bags156.embermug.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MugSignalTest {

    private static MugState mug(int current, Integer target, LiquidState liquid) {
        MugState s = new MugState();
        s.link = MugState.Link.READY;
        s.currentCenti = current;
        s.targetCenti = target;
        s.liquidState = liquid;
        s.batteryPercent = 80;
        return s;
    }

    @Test
    public void heatingShowsTheRingFillingWithNoButton() {
        MugSignal s = MugSignal.of(mug(5000, 5750, LiquidState.HEATING), TempUnit.FAHRENHEIT);
        assertEquals("122°F", s.value);
        assertEquals("Heating to 136°F", s.detail);
        assertEquals("ok", s.state);
        assertNull(s.action);
        // whole degrees in Celsius too, for the launcher's one-line strip
        assertEquals("52°C", MugSignal.of(mug(5170, 5750, LiquidState.HEATING), TempUnit.CELSIUS).value);
        assertEquals((5000 - 2000) / (double) (5750 - 2000), s.progress, 1e-9);
    }

    @Test
    public void atTargetIsAFullRing() {
        MugSignal s = MugSignal.of(mug(5700, 5750, LiquidState.AT_TARGET), TempUnit.FAHRENHEIT);
        assertEquals("At 136°F", s.detail);
        assertEquals(1.0, s.progress, 1e-9);
        assertEquals("Cooling to 57.5°C", MugSignal.of(mug(6200, 5750, LiquidState.COOLING), TempUnit.CELSIUS).detail);
    }

    @Test
    public void emptyOrOffHasNoButton() {
        MugSignal empty = MugSignal.of(mug(3000, 5750, LiquidState.EMPTY), TempUnit.FAHRENHEIT);
        assertEquals("Empty", empty.detail);
        assertNull(empty.action);
        assertEquals("idle", empty.state);
        MugSignal off = MugSignal.of(mug(4000, 0, LiquidState.WARM), TempUnit.FAHRENHEIT);
        assertEquals("Heater off", off.detail);
        assertNull(off.action);
    }

    @Test
    public void lowBatteryNeedsAttention() {
        MugState s = mug(5000, 5750, LiquidState.HEATING);
        s.batteryPercent = 8;
        MugSignal low = MugSignal.of(s, TempUnit.FAHRENHEIT);
        assertEquals("attention", low.state);
        assertEquals("Battery 8%", low.detail);
        s.charging = true;
        assertEquals("ok", MugSignal.of(s, TempUnit.FAHRENHEIT).state);
    }

    @Test
    public void nothingWhileDisconnected() {
        MugState s = mug(5000, 5750, LiquidState.HEATING);
        s.link = MugState.Link.WAITING_TO_RECONNECT;
        assertNull(MugSignal.of(s, TempUnit.FAHRENHEIT));
        assertNull(MugSignal.of(null, TempUnit.FAHRENHEIT));
        MugState fresh = new MugState();
        fresh.link = MugState.Link.READY;
        assertNull(MugSignal.of(fresh, TempUnit.FAHRENHEIT));
    }
}
