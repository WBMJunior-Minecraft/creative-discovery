package net.wbmjunior.creativediscovery.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wbmjunior.creativediscovery.CreativeDiscovery;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Used only for testing: with CD_CLIENTTEST set, a client that has joined a server as an operator in
 * creative plays the mod through once (empty tabs, pick-block, the hearts, a refused item), saves
 * screenshots, logs the result and closes the game. Normal games never run it. A number in CD_CLIENTTEST is
 * how many discoveries the server is known to have for the player, to test very large lists.
 */
public final class ClientTest {
    private ClientTest() {}

    private static final boolean ON = System.getenv("CD_CLIENTTEST") != null;

    /** How many players to wait for before starting, so that they play at the same time. */
    private static final int PLAYERS = Integer.parseInt(System.getenv().getOrDefault("CD_CLIENTTEST_PLAYERS", "1"));

    private static final List<String> PROBLEMS = new ArrayList<>();
    private static int inWorld;
    private static float healthBefore;

    public static void tick(Minecraft mc) {
        if (!ON || mc.player == null || mc.level == null || inWorld > 400) return;
        if (inWorld == 0 && mc.player.connection.getOnlinePlayers().size() < PLAYERS) return;
        // The "chat can't be verified" notice would cover the pictures.
        mc.getToasts().clear();
        // A second player stands well away and finds another block, so anything mixed up between them shows.
        boolean second = !mc.player.getGameProfile().getName().equals("Tester");
        Item found = second ? Items.EMERALD_BLOCK : Items.GOLD_BLOCK;
        switch (++inWorld) {
            case 20 -> {
                if (second) mc.player.connection.sendCommand("tp @s ~40 ~ ~");
            }
            case 50 -> {
                String number = System.getenv("CD_CLIENTTEST");
                int expected = number.matches("\\d+") ? Integer.parseInt(number) : 0;
                if (expected > 1) check(ClientDiscoveries.count() == expected, ClientDiscoveries.count() + " of " + expected + " discoveries arrived");
            }
            case 60 -> {
                for (String command : List.of("gamemode creative @s", "clear @s", "discovery reset @s", "time set day",
                        "fill ~-3 ~ ~-3 ~3 ~3 ~3 air", "fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 stone", "setblock ~ ~1 ~2 " + id(found), "tp @s ~ ~ ~ 0 0")) {
                    mc.player.connection.sendCommand(command);
                }
            }
            case 100 -> {
                check(ClientDiscoveries.active(), "the server's discovery list never arrived");
                check(mc.gameMode.canHurtPlayer(), "no hearts for a creative player who can be hurt");
                mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false));
            }
            case 110 -> {
                check(tab(mc).isEmpty(), "the first tab isn't empty at the start: " + names(tab(mc)));
                shoot(mc);
                mc.player.closeContainer();
            }
            // The pick-block key, the way the game handles a middle click.
            case 120 -> KeyMapping.click(mc.options.keyPickItem.getDefaultKey());
            case 140 -> {
                check(mc.player.getInventory().getSelected().is(found), "pick-block left " + mc.player.getInventory().getSelected());
                check(ClientDiscoveries.shows(new ItemStack(found)), "picking the block didn't discover it");
                mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false));
            }
            case 150 -> {
                check(tab(mc).size() == 1 && tab(mc).get(0).is(found), "the building tab shows " + names(tab(mc)));
                shoot(mc);
                // The search tab is the last one in the top row.
                double x = (mc.screen.width + 195) / 2.0 - 13;
                double y = (mc.screen.height - 136) / 2.0 - 12;
                mc.screen.mouseClicked(x, y, 0);
                mc.screen.mouseReleased(x, y, 0);
            }
            case 160 -> {
                check(tab(mc).stream().allMatch(s -> s.is(found)) && !tab(mc).isEmpty(), "search shows " + names(tab(mc)));
                shoot(mc);
                mc.player.closeContainer();
            }
            // A game that asks for something the player hasn't found, as one without the mod can.
            case 170 -> {
                ItemStack diamond = new ItemStack(Items.DIAMOND);
                mc.player.getInventory().setItem(3, diamond);
                mc.gameMode.handleCreativeModeItemAdd(diamond, 36 + 3);
            }
            case 185 -> {
                check(mc.player.getInventory().getItem(3).isEmpty(), "an undiscovered diamond stayed in the inventory");
                shoot(mc);
                healthBefore = mc.player.getHealth();
                mc.player.connection.sendCommand("damage @s 6");
            }
            case 200 -> {
                check(mc.player.getHealth() < healthBefore, "damage left the player at " + mc.player.getHealth());
                shoot(mc);
                mc.player.connection.sendCommand("discovery");
                mc.player.connection.sendCommand("kill @s");
            }
            case 230 -> {
                check(!ClientDiscoveries.shows(new ItemStack(found)), "dying didn't forget the carried block");
                shoot(mc);
                if (PROBLEMS.isEmpty()) CreativeDiscovery.LOG.info("CD CLIENTTEST PASSED for {}", mc.player.getGameProfile().getName());
                else CreativeDiscovery.LOG.error("CD CLIENTTEST FAILED: {}", PROBLEMS);
            }
            case 240 -> mc.stop();
            default -> {}
        }
    }

    private static void check(boolean ok, String problem) {
        if (!ok) PROBLEMS.add(problem);
    }

    private static List<ItemStack> tab(Minecraft mc) {
        return mc.screen instanceof CreativeModeInventoryScreen screen ? screen.getMenu().items : List.of(new ItemStack(Items.BARRIER));
    }

    private static String names(List<ItemStack> stacks) {
        return stacks.size() + " " + stacks.stream().limit(5).map(ItemStack::getItem).map(ClientTest::id).collect(Collectors.joining(", "));
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static void shoot(Minecraft mc) {
        Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), message -> {});
    }
}
