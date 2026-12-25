package com.skullcrusherk.smpost;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Potions the brewer can make, and the ingredients in the order they go in. All of them start from water bottles. */
public enum Brew {
	FIRE_RESISTANCE("Fire Resistance", true, false, Items.NETHER_WART, Items.MAGMA_CREAM),
	HARMING("Harming", false, true, Items.NETHER_WART, Items.SPIDER_EYE, Items.FERMENTED_SPIDER_EYE),
	HEALING("Healing", false, true, Items.NETHER_WART, Items.GLISTERING_MELON_SLICE),
	INFESTED("Infestation", false, false, Items.NETHER_WART, Items.STONE),
	INVISIBILITY("Invisibility", true, false, Items.NETHER_WART, Items.GOLDEN_CARROT, Items.FERMENTED_SPIDER_EYE),
	LEAPING("Leaping", true, true, Items.NETHER_WART, Items.RABBIT_FOOT),
	NIGHT_VISION("Night Vision", true, false, Items.NETHER_WART, Items.GOLDEN_CARROT),
	OOZING("Oozing", false, false, Items.NETHER_WART, Items.SLIME_BLOCK),
	POISON("Poison", true, true, Items.NETHER_WART, Items.SPIDER_EYE),
	REGENERATION("Regeneration", true, true, Items.NETHER_WART, Items.GHAST_TEAR),
	SLOW_FALLING("Slow Falling", true, false, Items.NETHER_WART, Items.PHANTOM_MEMBRANE),
	SLOWNESS("Slowness", true, true, Items.NETHER_WART, Items.SUGAR, Items.FERMENTED_SPIDER_EYE),
	STRENGTH("Strength", true, true, Items.NETHER_WART, Items.BLAZE_POWDER),
	SWIFTNESS("Swiftness", true, true, Items.NETHER_WART, Items.SUGAR),
	TURTLE_MASTER("Turtle Master", true, true, Items.NETHER_WART, Items.TURTLE_HELMET),
	WATER_BREATHING("Water Breathing", true, false, Items.NETHER_WART, Items.PUFFERFISH),
	WEAKNESS("Weakness", true, false, Items.FERMENTED_SPIDER_EYE),
	WEAVING("Weaving", false, false, Items.NETHER_WART, Items.COBWEB),
	WIND_CHARGING("Wind Charging", false, false, Items.NETHER_WART, Items.BREEZE_ROD);

	public enum Power { NORMAL, LONGER, STRONGER }

	public enum Form { DRINK, SPLASH, LINGERING }

	public final String label;
	private final boolean longer;
	private final boolean stronger;
	private final List<Item> base;

	Brew(String label, boolean longer, boolean stronger, Item... base) {
		this.label = label;
		this.longer = longer;
		this.stronger = stronger;
		this.base = List.of(base);
	}

	public boolean allows(Power power) {
		return power == Power.NORMAL || (power == Power.LONGER ? longer : stronger);
	}

	/** One ingredient per brewing step. */
	public List<Item> steps(Power power, Form form) {
		List<Item> steps = new ArrayList<>(base);
		if (power == Power.LONGER) steps.add(Items.REDSTONE);
		if (power == Power.STRONGER) steps.add(Items.GLOWSTONE_DUST);
		if (form != Form.DRINK) steps.add(Items.GUNPOWDER);
		if (form == Form.LINGERING) steps.add(Items.DRAGON_BREATH);
		return steps;
	}
}
