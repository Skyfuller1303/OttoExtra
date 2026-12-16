package de.ottoextra.config;

import de.ottoextra.OttoExtra;
import de.ottoextra.config.settings.OttoExtraSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.input.AbstractInput;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class OttoExtraMenuButton extends PressableWidget {

    private static final Identifier ICON = OttoExtra.id("icon.png");
    private static final int ICON_SIZE = 24;
    private static final int ICON_TEX = 128;

    private final Runnable action;

    public OttoExtraMenuButton(int x, int y, int size, Screen parent) {
        this(x, y, size, Text.translatable("ottoextra.menu.settings"),
                () -> MinecraftClient.getInstance().setScreen(OttoExtraSettingsScreen.create(parent)));
    }

    public OttoExtraMenuButton(int x, int y, int size, Text tooltip, Runnable action) {
        super(x, y, size, size, Text.empty());
        this.action = action;
        setTooltip(Tooltip.of(tooltip));
    }

    @Override
    public void onPress(AbstractInput input) {
        action.run();
    }

    @Override
    public void drawIcon(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int ix = getX() + (getWidth() - ICON_SIZE) / 2;
        int iy = getY() + (getHeight() - ICON_SIZE) / 2;

        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ICON, ix, iy, 0f, 0f,
                ICON_SIZE, ICON_SIZE, ICON_TEX, ICON_TEX, ICON_TEX, ICON_TEX);
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }
}
