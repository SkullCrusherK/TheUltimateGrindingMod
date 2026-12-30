package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Map;

/** Drag the on-screen pieces around, and resize them by the corner or with the scroll wheel. */
public class HudEditorScreen extends Screen {
	private static final float MIN_SCALE = 0.5F;
	private static final float MAX_SCALE = 3.0F;
	private static final int HANDLE = 6;

	private final Screen parent;
	/** The piece being dragged, by id. */
	private String held;
	private boolean resizing;
	private double grabX;
	private double grabY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Move and resize"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(new FlatButton(width / 2 - 84, height - 24, 80, 20, "Reset all", () -> Config.get().hudPlaces.clear()));
		addRenderableWidget(new FlatButton(width / 2 + 4, height - 24, 80, 20, "Done", this::onClose).accent(0xFF8FD14F));
	}

	private List<Hud.Placed> layout() {
		return Hud.layout(minecraft, width, height, true, held);
	}

	private Hud.Placed at(double x, double y) {
		Hud.Placed found = null;
		for (Hud.Placed placed : layout()) {
			// The corner sticks out a little, so small pieces are still easy to grab.
			if (placed.contains(x, y) || onHandle(placed, x, y)) found = placed;
		}
		return found;
	}

	private static boolean onHandle(Hud.Placed placed, double x, double y) {
		return Math.abs(x - placed.x() - placed.width()) <= HANDLE && Math.abs(y - placed.y() - placed.height()) <= HANDLE;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		Hud.Placed placed = at(event.x(), event.y());
		if (placed == null) return false;
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
			Config.get().hudPlaces.remove(placed.element().id());
			return true;
		}
		held = placed.element().id();
		resizing = onHandle(placed, event.x(), event.y());
		grabX = event.x() - placed.x();
		grabY = event.y() - placed.y();
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (held == null) return super.mouseDragged(event, dragX, dragY);
		for (Hud.Placed placed : layout()) {
			if (!placed.element().id().equals(held)) continue;
			if (placed.element().isChecklist()) pinOtherLists(held);
			if (resizing) {
				float scale = (float) ((event.x() - placed.x()) / (placed.width() / placed.scale()));
				put(placed, placed.x(), placed.y(), scale);
			} else {
				put(placed, (int) Math.round(event.x() - grabX), (int) Math.round(event.y() - grabY), placed.scale());
			}
			break;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		held = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		Hud.Placed placed = at(x, y);
		if (placed == null || scrollY == 0) return false;
		if (placed.element().isChecklist()) pinOtherLists(placed.element().id());
		put(placed, placed.x(), placed.y(), placed.scale() + (scrollY > 0 ? 0.1F : -0.1F));
		return true;
	}

	/** Keep the other checklists where they are, so moving one doesn't make the rest slide around. */
	private void pinOtherLists(String moving) {
		Map<String, Hud.Place> places = Config.get().hudPlaces;
		for (Hud.Placed placed : layout()) {
			String id = placed.element().id();
			if (!placed.element().isChecklist() || id.equals(moving) || places.containsKey(id)) continue;
			put(placed, placed.x(), placed.y(), placed.scale());
			if (placed.element().shortened()) places.get(id).lines = placed.element().lines().size();
		}
	}

	/** Save a spot, measured from whichever edges are closer so it stays put when the window changes size. */
	private void put(Hud.Placed placed, int x, int y, float scale) {
		float size = Math.clamp(Math.round(scale * 20) / 20.0F, MIN_SCALE, MAX_SCALE);
		int newWidth = Math.round(placed.width() / placed.scale() * size);
		int newHeight = Math.round(placed.height() / placed.scale() * size);
		int left = Math.clamp(x, 0, Math.max(0, width - newWidth));
		int top = Math.clamp(y, 0, Math.max(0, height - newHeight));

		Hud.Place place = new Hud.Place();
		place.scale = size;
		place.fromRight = left + newWidth / 2 > width / 2;
		place.fromBottom = top + newHeight / 2 > height / 2;
		place.x = place.fromRight ? width - left - newWidth : left;
		place.y = place.fromBottom ? height - top - newHeight : top;
		Config.get().hudPlaces.put(placed.element().id(), place);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		graphics.fill(0, 0, width, height, 0x50000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Hud.Placed hovered = at(mouseX, mouseY);
		String tip = "Drag to move. Scroll or drag a corner to resize. Right-click to reset one.";
		for (Hud.Placed placed : layout()) {
			Hud.draw(graphics, minecraft, placed);
			boolean active = placed.element().id().equals(held) || (held == null && hovered != null && hovered.element().id().equals(placed.element().id()));
			int color = active ? 0xFFFFFFFF : 0x90FFFFFF;
			int x = placed.x();
			int y = placed.y();
			int endX = x + placed.width();
			int endY = y + placed.height();
			graphics.fill(x, y, endX, y + 1, color);
			graphics.fill(x, endY - 1, endX, endY, color);
			graphics.fill(x, y, x + 1, endY, color);
			graphics.fill(endX - 1, y, endX, endY, color);
			graphics.fill(endX - 3, endY - 3, endX + 2, endY + 2, active ? 0xFF8FD14F : color);
			if (active) tip = placed.element().name() + ": " + Math.round(placed.scale() * 100) + "%";
		}
		int half = font.width(tip) / 2 + 6;
		graphics.fill(width / 2 - half, height - 42, width / 2 + half, height - 28, 0xE0141519);
		graphics.centeredText(font, tip, width / 2, height - 39, 0xFFECECF1);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
