package de.ottoextra.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {

    @Accessor("focusedSlot")
    Slot ottoextra$focusedSlot();

    @Accessor("x")
    int ottoextra$x();

    @Accessor("y")
    int ottoextra$y();

    @Accessor("backgroundWidth")
    int ottoextra$backgroundWidth();
}
