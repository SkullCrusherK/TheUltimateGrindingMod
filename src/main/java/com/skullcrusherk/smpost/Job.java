package com.skullcrusherk.smpost;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/**
 * Villager jobs whose first trades can be rerolled, the block that does it, and what they can offer.
 * Fishermen and leatherworkers are left out: their blocks (barrels, cauldrons) usually hold something.
 */
public enum Job {
	LIBRARIAN(VillagerProfession.LIBRARIAN, Blocks.LECTERN, List.of()),
	FARMER(VillagerProfession.FARMER, Blocks.COMPOSTER, List.of(buys("wheat", Items.WHEAT), buys("potatoes", Items.POTATO),
			buys("carrots", Items.CARROT), buys("beetroot", Items.BEETROOT), sells("bread", Items.BREAD))),
	FLETCHER(VillagerProfession.FLETCHER, Blocks.FLETCHING_TABLE, List.of(buys("sticks", Items.STICK),
			sells("arrows", Items.ARROW), sells("flint", Items.FLINT))),
	CLERIC(VillagerProfession.CLERIC, Blocks.BREWING_STAND, List.of(buys("rotten flesh", Items.ROTTEN_FLESH),
			sells("redstone", Items.REDSTONE))),
	ARMORER(VillagerProfession.ARMORER, Blocks.BLAST_FURNACE, List.of(buys("coal", Items.COAL),
			sells("iron helmet", Items.IRON_HELMET), sells("iron chestplate", Items.IRON_CHESTPLATE),
			sells("iron leggings", Items.IRON_LEGGINGS), sells("iron boots", Items.IRON_BOOTS))),
	TOOLSMITH(VillagerProfession.TOOLSMITH, Blocks.SMITHING_TABLE, List.of(buys("coal", Items.COAL),
			sells("stone pickaxe", Items.STONE_PICKAXE), sells("stone axe", Items.STONE_AXE),
			sells("stone shovel", Items.STONE_SHOVEL), sells("stone hoe", Items.STONE_HOE))),
	WEAPONSMITH(VillagerProfession.WEAPONSMITH, Blocks.GRINDSTONE, List.of(buys("coal", Items.COAL),
			sells("iron axe", Items.IRON_AXE), sells("iron sword", Items.IRON_SWORD))),
	MASON(VillagerProfession.MASON, Blocks.STONECUTTER, List.of(buys("clay balls", Items.CLAY_BALL), sells("bricks", Items.BRICK))),
	CARTOGRAPHER(VillagerProfession.CARTOGRAPHER, Blocks.CARTOGRAPHY_TABLE, List.of(buys("paper", Items.PAPER), sells("empty maps", Items.MAP))),
	BUTCHER(VillagerProfession.BUTCHER, Blocks.SMOKER, List.of(buys("raw chicken", Items.CHICKEN), buys("raw porkchops", Items.PORKCHOP),
			buys("raw rabbit", Items.RABBIT), sells("rabbit stew", Items.RABBIT_STEW))),
	SHEPHERD(VillagerProfession.SHEPHERD, Blocks.LOOM, List.of(buys("white wool", Items.WOOL.white()), buys("brown wool", Items.WOOL.brown()),
			buys("black wool", Items.WOOL.black()), buys("gray wool", Items.WOOL.gray()), sells("shears", Items.SHEARS)));

	/** One first-level trade. */
	public record Trade(String label, Item item) {
		boolean matches(MerchantOffer offer) {
			return offer.getCostA().is(item) || offer.getResult().is(item);
		}
	}

	public final ResourceKey<VillagerProfession> profession;
	public final Block block;
	public final List<Trade> trades;

	Job(ResourceKey<VillagerProfession> profession, Block block, List<Trade> trades) {
		this.profession = profession;
		this.block = block;
		this.trades = trades;
	}

	private static Trade buys(String name, Item item) {
		return new Trade("Buys " + name, item);
	}

	private static Trade sells(String name, Item item) {
		return new Trade("Sells " + name, item);
	}

	public String label() {
		return name().charAt(0) + name().substring(1).toLowerCase();
	}

	public String blockName() {
		return block.getName().getString().toLowerCase();
	}

	/** The job of a villager whose trades can still change, or null. */
	public static Job ofFresh(Villager villager) {
		if (villager.isBaby() || villager.getVillagerData().level() > 1) return null;
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		for (Job job : values()) {
			if (profession.is(job.profession)) return job;
		}
		return null;
	}

	/** The job for a checklist entry like "job:minecraft:fletcher", or null if it can't be rerolled. */
	public static Job byGoal(String goal) {
		for (Job job : values()) {
			if (goal.equals("job:minecraft:" + job.name().toLowerCase())) return job;
		}
		return null;
	}
}
