package io.github.bags156.embermug.core;

/**
 * What the launcher's "Your apps" block shows for the mug: one row of the signals contract.
 * Only while the mug is connected; pure, so it's tested without a phone.
 * Contract: https://github.com/bags156/Launcher/blob/main/docs/signals.md
 */
public final class MugSignal {

    public static final String ID = "mug";
    public static final String TITLE = "Mug";
    public static final String ACTION_OFF = "Off";
    /** Room temperature, where the ring starts filling. */
    private static final int ROOM_CENTI = 2000;
    /** Within this of the target counts as there. */
    private static final int NEAR_CENTI = 100;

    public final String value;
    public final String detail;
    /** "ok", "attention", "busy" or "idle". */
    public final String state;
    /** 0 to 1 towards the target, or null. */
    public final Double progress;
    /** A button label for the launcher; none at the moment (kept for the contract). */
    public final String action;

    private MugSignal(String value, String detail, String state, Double progress, String action) {
        this.value = value;
        this.detail = detail;
        this.state = state;
        this.progress = progress;
        this.action = action;
    }

    /**
     * Null when there's nothing to show: the mug isn't connected or hasn't reported yet. The value
     * is whole degrees ("52°C", "122°F"), short enough for the launcher's one-line strip, and
     * there's no button: turning the heater off is a tap away in the app.
     */
    public static MugSignal of(MugState s, TempUnit unit) {
        if (s == null || s.link != MugState.Link.READY || s.currentCenti == null) {
            return null;
        }
        String value = Temperatures.whole(s.currentCenti, unit);
        Integer target = s.targetCenti;
        boolean heating = target != null && target > 0;
        boolean empty = s.liquidState == LiquidState.EMPTY;
        boolean lowBattery = s.batteryPercent != null && s.batteryPercent <= 10 && !s.charging;
        if (empty) {
            return new MugSignal(value, lowBattery ? "Empty, battery " + s.batteryPercent + "%" : "Empty", "idle", null, null);
        }
        if (!heating) {
            return new MugSignal(value, lowBattery ? "Battery " + s.batteryPercent + "%" : "Heater off", lowBattery ? "attention" : "idle", null, null);
        }
        int gap = target - s.currentCenti;
        String detail;
        if (Math.abs(gap) <= NEAR_CENTI) {
            detail = "At " + Temperatures.format(target, unit);
        } else if (gap > 0) {
            detail = "Heating to " + Temperatures.format(target, unit);
        } else {
            detail = "Cooling to " + Temperatures.format(target, unit);
        }
        if (lowBattery) {
            detail = "Battery " + s.batteryPercent + "%";
        }
        double span = Math.max(1, target - ROOM_CENTI);
        double progress = Math.max(0, Math.min(1, (s.currentCenti - ROOM_CENTI) / span));
        if (Math.abs(gap) <= NEAR_CENTI) progress = 1.0;
        return new MugSignal(value, detail, lowBattery ? "attention" : "ok", progress, null);
    }
}
