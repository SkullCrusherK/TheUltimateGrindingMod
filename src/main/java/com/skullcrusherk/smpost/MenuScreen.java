package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The window every SMPost menu shares: sections on the left, a title, and a list that scrolls. */
public abstract class MenuScreen extends Screen {
	public enum Section {
		OVERLAYS("Overlays", 0xFFFF7A45),
		VILLAGERS("Villagers", 0xFF5CC8FF),
		REROLLING("Rerolling", 0xFF4FD6B8),
		CHECKLISTS("Checklists", 0xFFFFD24A),
		CHESTS("Search", 0xFFFF9F2E),
		BREWING("Brewing", 0xFFB98CFF),
		ANVIL("Anvil", AutoAnvil.COLOR),
		GENERAL("General", 0xFF8FD14F);

		final String label;
		final int color;

		Section(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	protected static final int GAP = 4;
	protected static final int LINE = 20;
	private static final Identifier LOGO = Identifier.fromNamespaceAndPath("smpost", "logo.png");

	protected Section section;
	private final Screen parent;
	private final List<AbstractWidget> rows = new ArrayList<>();

	/** The area for content, right of the sections and under the title. */
	protected int left;
	protected int right;
	protected int top;
	protected int bottom;
	private int panelX;
	private int panelY;
	private int sideWidth;

	private int scroll;
	private int scrollMax;
	private int scrollFrom;
	private int scrollTo;
	private int scrollRight;

	private String notice = "";
	private long noticeUntil;

	protected MenuScreen(String title, Section section, Screen parent) {
		super(Component.literal(title));
		this.section = section;
		this.parent = parent;
	}

	/** Add everything that stays put. */
	protected void build() { }

	/** Add the widgets that change when something is clicked. */
	protected abstract void buildRows();

	protected String heading() {
		return title.getString();
	}

	@Override
	protected void init() {
		// Everything here is in GUI-scale units, so text follows the GUI scale. The window itself takes about
		// the same share of the screen at any scale, and always fits.
		int panelWidth = Math.min(width - 12, Math.clamp(width * 72L / 100, 400, 600));
		int panelHeight = Math.min(height - 12, Math.clamp(height * 78L / 100, 240, 440));
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
		sideWidth = panelWidth < 360 ? 82 : 100;
		left = panelX + sideWidth + 10;
		right = panelX + panelWidth - 10;
		top = panelY + 34;
		bottom = panelY + panelHeight - 10;

		for (Section each : Section.values()) {
			addRenderableWidget(new SectionButton(panelX + 4, panelY + 36 + each.ordinal() * 22, sideWidth - 8, each));
		}
		if (parent != null) {
			addRenderableWidget(new FlatButton(left, panelY + 8, 18, 18, "<", this::onClose).hint("Back"));
		}
		build();
		rows.clear();
		refresh();
	}

	/** Rebuild the changing part. Text boxes keep their text and focus. */
	protected void refresh() {
		rows.forEach(this::removeWidget);
		rows.clear();
		scrollMax = 0;
		buildRows();
	}

	protected <T extends AbstractWidget> T row(T widget) {
		rows.add(widget);
		return addRenderableWidget(widget);
	}

	/** Place one cell of a list: the item, where it goes, and how wide it is. */
	protected interface Cell<T> {
		void place(T item, int x, int y, int width);
	}

	/** Lay items out between two heights. Whatever doesn't fit can be scrolled to. */
	protected <T> void list(List<T> items, int columns, int from, int to, int cellHeight, Cell<T> cell) {
		list(items, columns, left, right, from, to, cellHeight, cell);
	}

	protected <T> void list(List<T> items, int columns, int fromX, int toX, int from, int to, int cellHeight, Cell<T> cell) {
		int pitch = cellHeight + GAP;
		int visible = Math.max(1, (to - from + GAP) / pitch);
		int lines = (items.size() + columns - 1) / columns;
		scrollMax = Math.max(0, lines - visible);
		scroll = Math.clamp(scroll, 0, scrollMax);
		scrollFrom = from;
		scrollRight = toX;
		scrollTo = from + visible * pitch - GAP;

		int space = toX - fromX - (scrollMax > 0 ? 8 : 0);
		int cellWidth = (space - GAP * (columns - 1)) / columns;
		for (int i = scroll * columns; i < Math.min(items.size(), (scroll + visible) * columns); i++) {
			int spot = i - scroll * columns;
			cell.place(items.get(i), fromX + spot % columns * (cellWidth + GAP), from + spot / columns * pitch, cellWidth);
		}
	}

	/** A row in a menu. The switch and the button are both optional; the detail shows when you hover. */
	protected record Setting(Section section, String name, String about, Boolean on, Consumer<Boolean> set, String button, Runnable open, String detail, ItemStack icon, boolean beta) {
		Setting(Section section, String name, String about, Boolean on, Consumer<Boolean> set, String button, Runnable open) {
			this(section, name, about, on, set, button, open, null, ItemStack.EMPTY, false);
		}

		Setting(Section section, String name, String about, Boolean on, Consumer<Boolean> set) {
			this(section, name, about, on, set, null, null);
		}

		Setting detail(String text) {
			return new Setting(section, name, about, on, set, button, open, text, icon, beta);
		}

		Setting icon(ItemStack stack) {
			return new Setting(section, name, about, on, set, button, open, detail, stack, beta);
		}

		Setting markBeta() {
			return new Setting(section, name, about, on, set, button, open, detail, icon, true);
		}
	}

	protected void settingRow(Setting setting, int x, int y, int cell) {
		int rowWidth = setting.button == null ? cell : cell - 52;
		row(new SettingRow(x, y, rowWidth, setting.name, setting.about, setting.detail, setting.icon, setting.on, () -> {
			setting.set.accept(!setting.on);
			Config.save();
			refresh();
		}).beta(setting.beta));
		if (setting.button != null) {
			row(new FlatButton(x + cell - 50, y, 50, SettingRow.HEIGHT, setting.button, setting.open).accent(setting.section.color));
		}
	}

	Minecraft game() {
		return minecraft;
	}

	protected void scrollToTop() {
		scroll = 0;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int next = Math.clamp(scroll - (int) Math.signum(scrollY), 0, scrollMax);
		if (next != scroll) {
			scroll = next;
			refresh();
		}
		return true;
	}

	protected EditBox textBox(int x, int y, int boxWidth, String hint) {
		EditBox box = new EditBox(font, x, y, boxWidth, 18, Component.literal(hint));
		box.setHint(Component.literal(hint).withColor(0xFF9A9CA8));
		box.setMaxLength(48);
		return addRenderableWidget(box);
	}

	/** What Enter does, if this menu has a text box. */
	protected void submit() { }

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && getFocused() instanceof EditBox) {
			submit();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Ask first, then come back here either way. */
	protected void confirm(String question, String detail, Runnable yes) {
		minecraft.gui.setScreen(new ConfirmScreen(answer -> {
			minecraft.gui.setScreen(this);
			if (answer) yes.run();
		}, Component.literal(question), Component.literal(detail)));
	}

	/** Show a short message at the bottom for a few seconds. */
	protected void notice(String text) {
		notice = text;
		noticeUntil = System.currentTimeMillis() + 4000;
	}

	protected void open(Section next) {
		minecraft.gui.setScreen(switch (next) {
			case BREWING -> new BrewScreen();
			case REROLLING -> new RerollScreen();
			default -> new SettingsScreen(next);
		});
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int panelRight = right + 10;
		int panelBottom = bottom + 10;
		graphics.fill(panelX, panelY, panelRight, panelBottom, 0xF81B1C21);
		graphics.fill(panelX, panelY, panelX + sideWidth, panelBottom, 0xFF141519);
		graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO, panelX + 6, panelY + 6, 0, 0, 24, 24, 24, 24);
		graphics.text(font, "SMP", panelX + 35, panelY + 14, 0xFF5CC8FF);
		graphics.text(font, "ost", panelX + 35 + font.width("SMP"), panelY + 14, 0xFFECECF1);
		graphics.text(font, heading(), left + (parent == null ? 0 : 25), panelY + 13, 0xFFFFFFFF);

		super.extractRenderState(graphics, mouseX, mouseY, delta);

		// Vanilla hides a box's hint while you're typing in it, which leaves an empty black box.
		if (getFocused() instanceof EditBox box && box.getValue().isEmpty()) {
			graphics.text(font, box.getMessage().getString(), box.getX() + 10, box.getY() + 5, 0xFF7E808C);
		}
		if (scrollMax > 0) {
			int track = scrollTo - scrollFrom;
			int bar = Math.max(12, track / (scrollMax + 1));
			int y = scrollFrom + (track - bar) * scroll / scrollMax;
			graphics.fill(scrollRight - 3, scrollFrom, scrollRight, scrollTo, 0xFF26272E);
			graphics.fill(scrollRight - 3, y, scrollRight, y + bar, 0xFF7E808C);
		}
		if (System.currentTimeMillis() < noticeUntil) {
			int middle = (left + right) / 2;
			int half = font.width(notice) / 2 + 8;
			graphics.fill(middle - half, bottom - 18, middle + half, bottom, 0xFF7A3B1E);
			graphics.centeredText(font, notice, middle, bottom - 13, 0xFFFFFFFF);
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** One entry in the list of sections. */
	private class SectionButton extends AbstractButton {
		private final Section target;

		SectionButton(int x, int y, int width, Section target) {
			super(x, y, width, 20, Component.literal(target.label));
			this.target = target;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			boolean selected = target == section;
			if (selected || isHoveredOrFocused()) {
				graphics.fill(getX(), getY(), getX() + width, getY() + height, selected ? 0xFF2C2E37 : 0xFF202228);
			}
			graphics.fill(getX() + 7, getY() + 7, getX() + 13, getY() + 13, target.color);
			graphics.text(font, target.label, getX() + 20, getY() + 6, selected ? 0xFFFFFFFF : 0xFFB9BBC6);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			open(target);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
