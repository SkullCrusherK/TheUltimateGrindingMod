package com.skullcrusherk.smpost;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Predicate;

/** The gear buttons in the auto anvil. */
public enum GearType {
	PICKAXE(Items.DIAMOND_PICKAXE, stack -> stack.is(ItemTags.PICKAXES)),
	AXE(Items.DIAMOND_AXE, stack -> stack.is(ItemTags.AXES)),
	SHOVEL(Items.DIAMOND_SHOVEL, stack -> stack.is(ItemTags.SHOVELS)),
	SWORD(Items.DIAMOND_SWORD, stack -> stack.is(ItemTags.SWORDS)),
	SHIELD(Items.SHIELD, stack -> stack.is(Items.SHIELD)),
	HELMET(Items.DIAMOND_HELMET, stack -> stack.is(ItemTags.HEAD_ARMOR)),
	CHESTPLATE(Items.DIAMOND_CHESTPLATE, stack -> stack.is(ItemTags.CHEST_ARMOR)),
	LEGGINGS(Items.DIAMOND_LEGGINGS, stack -> stack.is(ItemTags.LEG_ARMOR)),
	BOOTS(Items.DIAMOND_BOOTS, stack -> stack.is(ItemTags.FOOT_ARMOR));

	public final Item icon;
	private final Predicate<ItemStack> test;

	GearType(Item icon, Predicate<ItemStack> test) {
		this.icon = icon;
		this.test = test;
	}

	public String label() {
		return name().toLowerCase();
	}

	public boolean matches(ItemStack stack) {
		return test.test(stack);
	}

	/** Null for things like bows, which don't have a button of their own. */
	public static GearType of(ItemStack stack) {
		for (GearType type : values()) {
			if (type.matches(stack)) return type;
		}
		return null;
	}
}
