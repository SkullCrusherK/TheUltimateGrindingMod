package com.skullcrusherk.grindkit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Click an enchantment and the search starts. */
public class TradePickerScreen extends Screen {
	private static final int COLUMNS = 3;
	private static final int ROW = 22;
	private static final int TOP = 74;

	private final Villager villager;
	private final List<Holder<Enchantment>> all = new ArrayList<>();
	private final List<Button> bookButtons = new ArrayList<>();
	private String search = "";
	private int page;
	private Button previous;
	private Button next;

	public TradePickerScreen(Villager villager) {
		super(Component.literal("Choose a trade"));
		this.villager = villager;
	}

	@Override
	protected void init() {
		all.clear();
		minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
				.getTagOrEmpty(EnchantmentTags.TRADEABLE).forEach(all::add);
		all.sort(Comparator.comparing(TradePickerScreen::name));

		int center = width / 2;
		EditBox box = new EditBox(font, center - 150, 24, 300, 18, Component.literal("Search"));
		box.setHint(Component.literal("Search..."));
		box.setValue(search);
		box.setResponder(text -> {
			search = text;
			page = 0;
			showBooks();
		});
		addRenderableWidget(box);
		setInitialFocus(box);

		addRenderableWidget(Button.builder(levelText(), b -> {
			Config.get().maxLevelOnly = !Config.get().maxLevelOnly;
			b.setMessage(levelText());
			showBooks();
		}).bounds(center - 150, 47, 128, 20).build());

		Button price = Button.builder(priceText(), b -> { }).bounds(center + 4, 47, 120, 20).build();
		price.active = false;
		addRenderableWidget(price);
		addRenderableWidget(Button.builder(Component.literal("-"), b -> changePrice(price, -1)).bounds(center - 18, 47, 20, 20).build());
		addRenderableWidget(Button.builder(Component.literal("+"), b -> changePrice(price, 1)).bounds(center + 126, 47, 20, 20).build());

		previous = addRenderableWidget(Button.builder(Component.literal("< Back"), b -> turn(-1)).bounds(center - 150, height - 26, 70, 20).build());
		next = addRenderableWidget(Button.builder(Component.literal("More >"), b -> turn(1)).bounds(center + 80, height - 26, 70, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(center - 40, height - 26, 80, 20).build());

		bookButtons.clear();
		showBooks();
	}

	private void changePrice(Button label, int step) {
		Config.get().maxPrice = Math.clamp(Config.get().maxPrice + step, 5, 64);
		label.setMessage(priceText());
	}

	private void turn(int by) {
		page += by;
		showBooks();
	}

	private int perPage() {
		return Math.max(1, (height - TOP - 30) / ROW) * COLUMNS;
	}

	private void showBooks() {
		bookButtons.forEach(this::removeWidget);
		bookButtons.clear();

		String query = search.toLowerCase(Locale.ROOT).trim();
		List<Holder<Enchantment>> matches = all.stream()
				.filter(e -> name(e).toLowerCase(Locale.ROOT).contains(query)).toList();
		int first = page * perPage();
		for (int i = first; i < Math.min(matches.size(), first + perPage()); i++) {
			Holder<Enchantment> enchantment = matches.get(i);
			int level = Config.get().maxLevelOnly ? enchantment.value().getMaxLevel() : 1;
			int x = width / 2 - 150 + ((i - first) % COLUMNS) * 101;
			int y = TOP + ((i - first) / COLUMNS) * ROW;
			Component label = Config.get().maxLevelOnly
					? Component.literal(Enchantment.getFullname(enchantment, level).getString())
					: Component.literal(name(enchantment));
			Button button = Button.builder(label, b -> choose(enchantment, level, label.getString())).bounds(x, y, 98, 20).build();
			bookButtons.add(addRenderableWidget(button));
		}
		previous.active = page > 0;
		next.active = first + perPage() < matches.size();
	}

	private void choose(Holder<Enchantment> enchantment, int level, String label) {
		onClose();
		TradeFinder.start(minecraft, villager, enchantment, level, Config.get().maxPrice, label);
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.setScreen(null);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(font, title, width / 2, 9, 0xFFFFFFFF);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static String name(Holder<Enchantment> enchantment) {
		return enchantment.value().description().getString();
	}

	private static Component levelText() {
		return Component.literal(Config.get().maxLevelOnly ? "Level: max only" : "Level: any");
	}

	private static Component priceText() {
		return Component.literal("Max price: " + Config.get().maxPrice);
	}
}
