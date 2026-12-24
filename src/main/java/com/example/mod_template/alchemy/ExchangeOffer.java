package com.example.mod_template.alchemy;

/**
 * One confirmed-by-clicking offer of «Рівноцінний обмін»: what the player was told, for which game day and since when.
 * Pure arithmetic, so the rules can be tested without a world.
 *
 * @param gain      alchemist experience promised; the price is {@link #price()} of the player's own points
 * @param day       game day whose limit it counts against
 * @param shownAt   game time the forecast was shown
 * @param lastClick game time of the last click seen, to tell a held button from a second press
 */
public record ExchangeOffer(int gain, long day, long shownAt, long lastClick) {

    /** How long a forecast may be confirmed. */
    public static final int WINDOW_TICKS = 100;
    /** Clicks closer than this are one press: a held use button repeats every 4 ticks and must never confirm by itself. */
    public static final int PRESS_GAP_TICKS = 8;

    /** What a click on the empty circle does. */
    public enum Click { SHOW, HELD, CONFIRM }

    /** The most that can be exchanged: whole fours of the player's points, the day's rest, what is missing to level 100. */
    public static int gain(int points, int dayLeft, long xpToMax) {
        return (int) Math.max(0, Math.min(Math.min(points / CircleBlockEntity.EXCHANGE_RATE, dayLeft), xpToMax));
    }

    public int price() {
        return gain * CircleBlockEntity.EXCHANGE_RATE;
    }

    /**
     * Judges a click against the offer standing ({@code null}: none). It is confirmed only as it was shown: the same day,
     * inside the window, a press of its own, and still payable in full. More points than before change nothing — the
     * player pays what they agreed to; fewer make a new forecast.
     */
    public static Click click(@org.jetbrains.annotations.Nullable ExchangeOffer offer, long now, long day, int gainNow) {
        if (offer == null) {
            return Click.SHOW;
        }
        if (now - offer.lastClick < PRESS_GAP_TICKS) {
            return Click.HELD;
        }
        return now - offer.shownAt <= WINDOW_TICKS && offer.day == day && offer.gain > 0 && offer.gain <= gainNow
            ? Click.CONFIRM : Click.SHOW;
    }

    public ExchangeOffer clicked(long now) {
        return new ExchangeOffer(gain, day, shownAt, now);
    }
}
