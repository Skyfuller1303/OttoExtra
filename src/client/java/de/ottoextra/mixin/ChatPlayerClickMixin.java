package de.ottoextra.mixin;

import de.ottoextra.rpnames.RpNamesServices;
import de.ottoextra.rpnames.chat.ChatMeetLink;
import de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.DrawnTextConsumer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Style;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatPlayerClickMixin {

    @Inject(method = "mouseClicked(Lnet/minecraft/client/gui/Click;Z)Z",
            at = @At("HEAD"), cancellable = true)
    private void ottoextra$clickPlayer(Click click, boolean doubled,
                                            CallbackInfoReturnable<Boolean> cir) {
        try {
            if (click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || !RpNamesServices.isActive()) {
                return;
            }
            MinecraftClient mc = MinecraftClient.getInstance();
            boolean shift = (click.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;

            DrawnTextConsumer.ClickHandler handler = new DrawnTextConsumer.ClickHandler(
                    mc.textRenderer, (int) click.x(), (int) click.y()).insert(true);
            mc.inGameHud.getChatHud().render(handler, mc.getWindow().getScaledHeight(),
                    mc.inGameHud.getTicks(), true);
            Style style = handler.getStyle();
            if (style == null) {
                return;
            }
            // Our own "unknown" span carries the real account: a click meets the person, or opens
            // the people book entry when the meet dialog is off or the person is known by now.
            String meetAccount = ChatMeetLink.account(style);
            if (meetAccount != null) {
                if (!RpNamesServices.meetFromChat((ChatScreen) (Object) this, meetAccount)) {
                    RpNamesPeopleBookScreen.openFor(null, meetAccount, null);
                }
                cir.setReturnValue(true);
                return;
            }
            if (!shift || !RpNamesServices.openBookOnClickEnabled()) return;
            String account = null;
            if (style.getInsertion() != null && !style.getInsertion().isBlank()) {
                account = style.getInsertion().trim();
            } else if (style.getHoverEvent() instanceof HoverEvent.ShowText shown) {
                String first = shown.value().getString();
                int nl = first.indexOf('\n');
                if (nl >= 0) {
                    first = first.substring(0, nl);
                }
                first = first.trim();
                if (RpNamesServices.findProfileByAnyName(first) != null) {
                    account = first;
                }
            }
            if (account == null) {
                return;
            }
            RpNamesPeopleBookScreen.openFor(null, account, null);
            cir.setReturnValue(true);
        } catch (Throwable ignored) {

        }
    }
}
