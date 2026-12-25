package com.skullcrusherk.smpost;

public class PvpScreen extends MenuScreen {
	public PvpScreen() {
		super("PVP", Tab.PVP, null);
	}

	@Override
	protected void build() { }

	@Override
	protected void buildRows() {
		Config config = Config.get();
		int half = (right - left - GAP) / 2;
		int second = left + half + GAP;
		toggle(left, 0, half, "Mining colors", config.miningColors, on -> config.miningColors = on, "Blocks fade from green to red as they break, instead of cracks");
		toggle(second, 0, half, "Clear nether", config.clearNether, on -> config.clearNether = on, "No fog in the Nether");
		toggle(left, 1, half, "Clear water", config.clearWater, on -> config.clearWater = on, "No fog underwater");
		toggle(second, 1, half, "Clear lava", config.clearLava, on -> config.clearLava = on, "No fog in lava");
		toggle(left, 2, half, "Clear powder snow", config.clearPowderSnow, on -> config.clearPowderSnow = on, "No fog in powder snow");
		footer();
	}
}
