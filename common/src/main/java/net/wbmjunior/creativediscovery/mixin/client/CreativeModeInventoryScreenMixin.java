package net.wbmjunior.creativediscovery.mixin.client;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.wbmjunior.creativediscovery.client.ClientDiscoveries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

/**
 * Hides undiscovered items from every creative tab and from search. The server refuses them anyway;
 * this only keeps the screen honest.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin implements ClientDiscoveries.Refreshable {
    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    private float scrollOffs;

    @Shadow
    private void selectTab(CreativeModeTab tab) {}

    @Shadow
    private void refreshSearchResults() {}

    @Shadow
    private void refreshCurrentTabContents(Collection<ItemStack> displayList) {}

    @Inject(method = "init", at = @At("TAIL"))
    private void creativediscovery$opened(CallbackInfo ci) {
        ClientDiscoveries.setOpenScreen(this);
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void creativediscovery$closed(CallbackInfo ci) {
        ClientDiscoveries.screenClosed(this);
    }

    @Inject(method = "refreshCurrentTabContents", at = @At("TAIL"))
    private void creativediscovery$filterTab(CallbackInfo ci) {
        creativediscovery$filter();
    }

    @Inject(method = "refreshSearchResults", at = @At("TAIL"))
    private void creativediscovery$filterSearch(CallbackInfo ci) {
        creativediscovery$filter();
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void creativediscovery$filterSelected(CreativeModeTab tab, CallbackInfo ci) {
        creativediscovery$filter();
    }

    /**
     * From 26.4 a click on a tab goes through the tab bar to showTab and never calls selectTab,
     * so the tab's contents are filled there. Older versions have no showTab.
     */
    @Inject(method = "showTab", at = @At("TAIL"), require = 0)
    private void creativediscovery$filterShown(CreativeModeTab tab, CallbackInfo ci) {
        creativediscovery$filter();
    }

    @Unique
    private void creativediscovery$filter() {
        if (!ClientDiscoveries.active() || selectedTab == null) return;
        CreativeModeInventoryScreen.ItemPickerMenu menu = ((CreativeModeInventoryScreen) (Object) this).getMenu();
        switch (selectedTab.getType()) {
            case CATEGORY, SEARCH -> {
                if (menu.items.removeIf(stack -> !ClientDiscoveries.shows(stack))) {
                    if (!menu.canScroll()) scrollOffs = 0;
                    menu.scrollTo(scrollOffs);
                }
            }
            case HOTBAR -> {
                // Saved hotbars are laid out in rows, so blank the slot instead of closing the gap.
                for (int i = 0; i < menu.items.size(); i++) {
                    if (!ClientDiscoveries.shows(menu.items.get(i))) menu.items.set(i, ItemStack.EMPTY);
                }
            }
            default -> {
                // The inventory tab shows what the player really holds.
            }
        }
    }

    @Override
    public void creativediscovery$refresh() {
        if (selectedTab == null) return;
        switch (selectedTab.getType()) {
            case SEARCH -> refreshSearchResults();
            // Refills the tab in place and keeps the scroll; the filter hook above trims it again.
            case CATEGORY -> refreshCurrentTabContents(selectedTab.getDisplayItems());
            case HOTBAR -> selectTab(selectedTab);
            default -> {
                // The inventory tab shows what the player really holds.
            }
        }
    }
}
