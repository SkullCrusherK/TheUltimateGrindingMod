package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The frame every SMPost menu shares: logo, sign tabs, a panel, and a list that can turn pages. */
public abstract class MenuScreen extends Screen {
	public enum Tab {
		PVP(0xFFFF7A45, 0xFFB5532C, 0xFF7E3B21),
		GRINDING(0xFF5CC8FF, 0xFF3682AB, 0xFF275C79),
		MISC(0xFFFFD24A, 0xFFA8872A, 0xFF75601F);

		final int color;
		final int hover;
		final int dim;

		Tab(int color, int hover, int dim) {
			this.color = color;
			this.hover = hover;
			this.dim = dim;
		}

		Screen open() {
			return switch (this) {
				case PVP -> new PvpScreen();
				case GRINDING -> new GrindingScreen();
				case MISC -> new MiscScreen();
			};
		}
	}

	protected static final int GAP = 4;
	protected static final int ROW = 20 + GAP;
	private static final Identifier LOGO = Identifier.fromNamespaceAndPath("smpost", "logo.png");

	protected final Tab tab;
	private final Screen parent;
	private final List<AbstractWidget> rows = new ArrayList<>();
	private int page;
	private int pages = 1;

	/** The area inside the panel. */
	protected int left;
	protected int right;
	protected int top;
	protected int bottom;

	protected MenuScreen(String title, Tab tab, Screen parent) {
		super(Component.literal(title));
		this.tab = tab;
		this.parent = parent;
	}

	/** Add everything that stays put. */
	protected abstract void build();

	/** Add the widgets that change when something is clicked. */
	protected abstract void buildRows();

	@Override
	protected void init() {
		int panelWidth = Math.min(width - 12, 380);
		int panelHeight = Math.min(height - 12, 240);
		left = (width - panelWidth) / 2 + 8;
		right = left + panelWidth - 16;
		int panelTop = (height - panelHeight) / 2;
		top = panelTop + 38;
		bottom = panelTop + panelHeight - 8;

		int tabWidth = Math.min(92, (right - left - 32) / 3);
		for (Tab each : Tab.values()) {
			addRenderableWidget(new SignTab(left + 32 + each.ordinal() * tabWidth, panelTop + 10, tabWidth - 2, each, each == tab));
		}
		build();
		rows.clear();
		refresh();
	}

	/** Rebuild the changing part. Text boxes keep their text and focus. */
	protected void refresh() {
		rows.forEach(this::removeWidget);
		rows.clear();
		pages = 1;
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

	/** Lay items out in columns between two heights, one page at a time. */
	protected <T> void list(List<T> items, int maxColumns, int from, int to, Cell<T> cell) {
		int columns = Math.max(1, Math.min(maxColumns, (right - left + GAP) / (112 + GAP)));
		int perPage = Math.max(1, (to - from + GAP) / ROW) * columns;
		pages = Math.max(1, (items.size() + perPage - 1) / perPage);
		page = Math.clamp(page, 0, pages - 1);
		int cellWidth = (right - left - GAP * (columns - 1)) / columns;
		for (int i = page * perPage; i < Math.min(items.size(), (page + 1) * perPage); i++) {
			int spot = i - page * perPage;
			cell.place(items.get(i), left + spot % columns * (cellWidth + GAP), from + spot / columns * ROW, cellWidth);
		}
	}

	/** Back button on the left, page buttons on the right. */
	protected void footer() {
		int y = bottom - 20;
		row(new FlatButton(left, y, 60, parent == null ? "Close" : "< Back", this::onClose));
		if (pages > 1) {
			row(new FlatButton(right - 104, y, 24, "<", () -> turn(-1)).enabled(page > 0));
			row(new FlatButton(right - 76, y, 48, (page + 1) + " / " + pages, () -> { }).enabled(false));
			row(new FlatButton(right - 24, y, 24, ">", () -> turn(1)).enabled(page < pages - 1));
		}
	}

	/** An on/off setting that saves itself. */
	protected void toggle(int x, int line, int width, String name, boolean on, Consumer<Boolean> set, String hint) {
		row(new FlatButton(x, top + line * ROW, width, name, () -> {
			set.accept(!on);
			saveAndRefresh();
		}).toggle(on).hint(hint));
	}

	protected void saveAndRefresh() {
		Config.save();
		refresh();
	}

	protected void firstPage() {
		page = 0;
	}

	private void turn(int by) {
		int next = Math.clamp(page + by, 0, pages - 1);
		if (next == page) return;
		page = next;
		refresh();
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY != 0) turn(scrollY < 0 ? 1 : -1);
		return true;
	}

	protected EditBox textBox(int x, int y, int boxWidth, String hint) {
		EditBox box = new EditBox(font, x, y, boxWidth, 20, Component.literal(hint));
		box.setHint(Component.literal(hint).withColor(0xFF9AA3C2));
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
		minecraft.setScreen(new ConfirmScreen(answer -> {
			minecraft.setScreen(this);
			if (answer) {
				yes.run();
			}
		}, Component.literal(question), Component.literal(detail)));
	}

	protected void text(GuiGraphics graphics, String text, int y, int color) {
		graphics.drawCenteredString(font, text, (left + right) / 2, y, color);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		graphics.fill(left - 8, top - 38, right + 8, bottom + 8, 0xF0161B2E);
		graphics.fill(left - 8, top - 6, right + 8, top - 4, tab.color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO, left, top - 32, 0, 0, 24, 24, 24, 24);
		super.render(graphics, mouseX, mouseY, delta);
		// Vanilla hides a box's hint while you're typing in it, which leaves an empty black box.
		if (getFocused() instanceof EditBox box && box.getValue().isEmpty()) {
			graphics.drawString(font, box.getMessage().getString(), box.getX() + 10, box.getY() + 6, 0xFF7C86A8);
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
