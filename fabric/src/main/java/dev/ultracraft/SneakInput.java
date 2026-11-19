package dev.ultracraft;

/** Syncs Ultracraft's independent sneak key into LocalPlayer's input state without triggering creative-flight descent. */
public interface SneakInput {
	void ultracraft$syncSneak(boolean flushPacket);
}
