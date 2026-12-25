package net.crossvault;

import net.minecraft.util.StringRepresentable;

/**
 * Visual state of the Vault Terminal, matching its block models:
 * closed and empty, closed with items inside, the 7-frame opening
 * animation, and fully open.
 */
public enum TerminalState implements StringRepresentable {
	EMPTY("empty"),
	PACKED("packed"),
	OPENING_1("opening_1"),
	OPENING_2("opening_2"),
	OPENING_3("opening_3"),
	OPENING_4("opening_4"),
	OPENING_5("opening_5"),
	OPENING_6("opening_6"),
	OPENING_7("opening_7"),
	OPEN("open");

	/** Frames 1..7 of the opening animation; frame 8 is fully open. */
	public static final int OPEN_FRAME = 8;

	private final String name;

	TerminalState(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	/** frame 0 = closed (empty or packed), 1..7 = opening, 8 = open. */
	public static TerminalState forFrame(int frame, boolean hasItems) {
		if (frame <= 0) {
			return hasItems ? PACKED : EMPTY;
		}
		if (frame >= OPEN_FRAME) {
			return OPEN;
		}
		return values()[OPENING_1.ordinal() + frame - 1];
	}
}
