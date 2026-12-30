package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Options for the auto anvil. */
public class AnvilOptionsScreen extends MenuScreen {
	public AnvilOptionsScreen(Screen parent) {
		super("Auto anvil options", Section.ANVIL, parent);
	}

	@Override
	protected void buildRows() {
		Config config = Config.get();
		int width = (right - left - GAP * 2) / 3;
		int x = left;
		for (AutoAnvil.Combine choice : AutoAnvil.Combine.values()) {
			FlatButton button = new FlatButton(x, top + 28, width, LINE, choice.label, () -> {
				config.anvilCombine = choice;
				Config.save();
				refresh();
			}).hint(choice.about);
			row(config.anvilCombine == choice ? button.accent(section.color) : button);
			x += width + GAP;
		}
		list(List.of(new Setting(section, "Uses left", "About how long the anvil will last", config.anvilUses, on -> config.anvilUses = on)
				.detail("Shows about how many more uses the anvil has. It's an average, because every use has a 12% chance to damage the anvil.")),
				1, top + 58, bottom, SettingRow.HEIGHT, this::settingRow);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		graphics.text(font, "Combine books to max level", left, top + 2, 0xFFECECF1);
		graphics.text(font, FlatButton.fit(font, "Like two Protection III books making Protection IV", right - left), left, top + 14, 0xFFA9ABB7, false);
	}
}
