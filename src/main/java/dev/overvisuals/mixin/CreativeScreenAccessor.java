package dev.overvisuals.mixin;

import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemGroup;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Custom Inventory: доступ к вкладкам, прокрутке и поиску креативного инвентаря. */
@Mixin(CreativeInventoryScreen.class)
public interface CreativeScreenAccessor {
    @Accessor("selectedTab")
    static ItemGroup overvisuals$selectedTab() { throw new AssertionError(); }

    @Accessor("scrollPosition") float overvisuals$scroll();

    @Accessor("searchBox") TextFieldWidget overvisuals$searchBox();

    @Accessor("deleteItemSlot") Slot overvisuals$deleteSlot();

    @Invoker("getTabX") int overvisuals$tabX(ItemGroup group);

    @Invoker("setSelectedTab") void overvisuals$setTab(ItemGroup group);

    @Invoker("hasScrollbar") boolean overvisuals$hasScrollbar();
}
