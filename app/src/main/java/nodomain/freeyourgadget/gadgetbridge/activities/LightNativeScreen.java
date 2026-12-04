package nodomain.freeyourgadget.gadgetbridge.activities;

/**
 * Marks an activity drawn entirely with the Light components, which size themselves to the
 * Light Phone's grid. Activities without it are stock Android screens, which
 * {@link AbstractGBActivity} scales up so they're readable on the Light Phone III.
 */
public interface LightNativeScreen {
}
