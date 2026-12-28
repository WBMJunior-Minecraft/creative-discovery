package net.wbmjunior.creativediscovery;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wbmjunior.creativediscovery.data.DiscoveryConfig;
import net.wbmjunior.creativediscovery.data.UnlockStore;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Plays the challenge settings out on a real server with a test player, the way the build server
 * runs it: the player joins over an in-memory connection, gets hurt, falls, is chased by a zombie and a wolf,
 * gets hungry and dies, and each step checks what the game did. Runs only with CD_SELFTEST set.
 *
 * Each step runs once, then the test waits until its check passes or its time runs out.
 */
final class PlayTest {
    private static final String DIRT = "minecraft:dirt";
    private static final String OAK = "minecraft:oak_log";
    private static final String DIAMOND = "minecraft:diamond";
    private static final String EMERALD = "minecraft:emerald";
    private static final String GOLD = "minecraft:gold_ingot";
    private static final String BED = "minecraft:red_bed";
    private static final String NETHERITE = "minecraft:netherite_ingot";
    private static final String BUNDLE = "minecraft:bundle";
    private static final String SHULKER = "minecraft:shulker_box";
    private static final String CROSSBOW = "minecraft:crossbow";
    private static final String FIREWORK = "minecraft:firework_rocket";
    private static final String LAPIS = "minecraft:lapis_lazuli";
    private static final String PIG_EGG = "minecraft:pig_spawn_egg";
    private static final String COW_EGG = "minecraft:cow_spawn_egg";
    private static final String CHEST = "minecraft:chest";
    private static final String FRAME = "minecraft:item_frame";
    private static final String POT = "minecraft:decorated_pot";
    private static final String SHERD = "minecraft:angler_pottery_sherd";
    private static final String NETHERITE_BLOCK = "minecraft:netherite_block";
    private static final String COPPER = "minecraft:copper_ingot";
    private static final String AMETHYST = "minecraft:amethyst_shard";
    /** An item id from a mod that was removed after the player found it. */
    private static final String REMOVED = "removedmod:widget";

    private record Step(String name, Runnable start, BooleanSupplier done, int maxTicks) {}

    private final MinecraftServer server;
    private final List<String> failures;
    private final List<Step> steps = new ArrayList<>();
    private final ServerLevel level;
    private final BlockPos floor;
    private DiscoveryConfig savedConfig;
    private ServerPlayer player;
    /** A second test player who stays in survival, to check the mod leaves survival alone. */
    private ServerPlayer survivor;
    private UUID survivorKey;
    private Mob mob;
    private UUID key;
    private float survivalFallDamage;
    private int index = -1;
    private int ticksInStep;
    private boolean finished;

    PlayTest(MinecraftServer server, List<String> failures) {
        this.server = server;
        this.failures = failures;
        this.level = server.overworld();
        this.floor = new BlockPos(0, 200, 0);
        buildSteps();
    }

    boolean finished() {
        return finished;
    }

    /** Called once per server tick. */
    void tick() {
        if (finished) return;
        if (player != null && !player.isRemoved()) player.doTick();
        if (survivor != null && !survivor.isRemoved()) survivor.doTick();
        try {
            if (index >= 0) {
                Step step = steps.get(index);
                ticksInStep++;
                if (!step.done().getAsBoolean()) {
                    if (ticksInStep < step.maxTicks()) return;
                    failures.add(step.name() + " (gave up after " + step.maxTicks() + " ticks)");
                    CreativeDiscovery.LOG.error("Play test failed: {}. {}", step.name(), describe());
                } else {
                    CreativeDiscovery.LOG.info("Play test passed: {} ({} ticks)", step.name(), ticksInStep);
                }
            }
            index++;
            if (index >= steps.size()) {
                finish();
                return;
            }
            ticksInStep = 0;
            steps.get(index).start().run();
        } catch (Throwable t) {
            CreativeDiscovery.LOG.error("Play test error", t);
            failures.add((index >= 0 && index < steps.size() ? steps.get(index).name() + ": " : "") + t);
            finish();
        }
    }

    /** What the test player and the mob look like right now, for the log when a step fails. */
    private String describe() {
        if (player == null) return "no test player";
        StringBuilder out = new StringBuilder();
        out.append("player health=").append(player.getHealth())
                .append(" food=").append(player.getFoodData().getFoodLevel())
                .append(" fallDistance=").append(player.fallDistance)
                .append(" pos=").append(player.position())
                .append(" creative=").append(player.isCreative())
                .append(" invulnerable=").append(player.getAbilities().invulnerable)
                .append(" mayfly=").append(player.getAbilities().mayfly)
                .append(" flying=").append(player.getAbilities().flying)
                .append(" clientLoaded=").append(player.connection.hasClientLoaded())
                .append(" seenAsEnemy=").append(player.canBeSeenAsEnemy());
        if (mob != null) {
            out.append("; mob=").append(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))
                    .append(" pos=").append(mob.position())
                    .append(" sees player=").append(mob.getSensing().hasLineOfSight(player))
                    .append(" can attack=").append(mob.canAttack(player))
                    .append(" difficulty=").append(level.getDifficulty())
                    .append(" alive=").append(mob.isAlive())
                    .append(" ticks=").append(mob.tickCount)
                    .append(" target=").append(mob.getTargetUnchecked())
                    .append(" valid target=").append(mob.getTarget());
        }
        return out.toString();
    }

    private void finish() {
        finished = true;
        try {
            removeMob();
            if (player != null) server.getPlayerList().remove(player);
            if (survivor != null) server.getPlayerList().remove(survivor);
        } catch (Throwable t) {
            CreativeDiscovery.LOG.warn("Play test clean-up", t);
        }
        if (savedConfig != null) restoreConfig();
    }

    private void step(String name, Runnable start, BooleanSupplier done, int maxTicks) {
        steps.add(new Step(name, start, done, maxTicks));
    }

    /** A step whose check is immediate: it passes or fails right after it runs. */
    private void check(String name, Runnable start, BooleanSupplier done) {
        step(name, start, done, 1);
    }

    private void buildSteps() {
        // Setup: a stone room high above spawn, so nothing else wanders in.
        step("test room and player", () -> {
            savedConfig = copy(UnlockStore.config());
            DiscoveryConfig config = UnlockStore.config();
            config.enabled = true;
            config.sharedDiscoveries = false;
            config.creativeTakesDamage = false;
            config.forgetCarriedOnDeath = false;
            config.forgetOnDeath = 0;
            config.startingItems = new ArrayList<>(List.of(DIRT));
            server.setDifficulty(Difficulty.NORMAL, true);
            level.getChunk(floor);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    level.setBlockAndUpdate(floor.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(floor.offset(x, 4, z), Blocks.STONE.defaultBlockState());
                    for (int y = 0; y < 4; y++) {
                        boolean wall = Math.abs(x) == 5 || Math.abs(z) == 5;
                        level.setBlockAndUpdate(floor.offset(x, y, z),
                                (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState());
                    }
                }
            }
            player = joinTestPlayer();
            key = Discovery.key(player);
            player.setGameMode(GameType.CREATIVE);
            player.teleportTo(level, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, java.util.Set.of(), 0, 0, false);
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }, () -> player.isCreative() && level.isPositionEntityTicking(floor) && player.connection.hasClientLoaded(), 400);

        // Survival baseline: what the same fall and mobs do to a survival player.
        step("survival: a 12-block fall hurts", () -> {
            player.setGameMode(GameType.SURVIVAL);
            heal();
            fall(12);
        }, () -> {
            survivalFallDamage = player.getMaxHealth() - player.getHealth();
            return survivalFallDamage > 0;
        }, 2);
        step("survival: a zombie targets the player", () -> {
            heal();
            spawnMob("minecraft:zombie");
        }, () -> mob.getTarget() == player, 200);
        step("survival: the zombie hurts the player", () -> {}, () -> player.getHealth() < player.getMaxHealth(), 200);
        wolfSteps("survival: a wolf the player hits bites back", () -> {},
                () -> player.getHealth() < player.getMaxHealth(), 200);
        step("back to creative", () -> {
            removeMob();
            heal();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }, () -> player.isCreative(), 2);

        // Rule off: creative is as safe as vanilla.
        step("rule off: creative player is invulnerable", () -> {}, () -> player.getAbilities().invulnerable, 5);
        check("rule off: damage does nothing", () -> {
            heal();
            player.hurtServer(level, level.damageSources().generic(), 5);
        }, () -> player.getHealth() == player.getMaxHealth());
        step("rule off: hunger does nothing", () -> {
            feed();
            player.causeFoodExhaustion(40);
        }, () -> ticksInStep >= 20 && player.getFoodData().getSaturationLevel() == 5.0F
                && player.getFoodData().getFoodLevel() == 20, 21);
        step("rule off: a fall does nothing", () -> {
            heal();
            fall(12);
        }, () -> player.getHealth() == player.getMaxHealth(), 2);
        step("rule off: a zombie leaves the player alone", () -> {
            heal();
            spawnMob("minecraft:zombie");
        }, () -> ticksInStep >= 100 && mob.getTarget() == null && player.getHealth() == player.getMaxHealth(), 101);

        // The creative screen: items that hold other items. A saved hotbar from another world can
        // carry a bundle or shulker box full of items, so what's inside must be discovered too.
        check("creative screen: a discovered item is allowed", () -> {
            UnlockStore.add(key, BUNDLE);
            creativeSlot(stack(BUNDLE));
        }, () -> player.getInventory().getItem(0).is(item(BUNDLE)));
        check("creative screen: an undiscovered item is refused", () -> creativeSlot(stack(NETHERITE)),
                () -> player.getInventory().getItem(0).isEmpty());
        step("creative screen: a bundle holding an undiscovered item is refused",
                () -> creativeSlot(holding(BUNDLE, NETHERITE)),
                () -> ticksInStep >= 3 && player.getInventory().getItem(0).isEmpty()
                        && !UnlockStore.has(key, NETHERITE), 4);
        step("creative screen: a shulker box holding an undiscovered item is refused", () -> {
            UnlockStore.add(key, SHULKER);
            creativeSlot(holding(SHULKER, NETHERITE));
        }, () -> ticksInStep >= 3 && player.getInventory().getItem(0).isEmpty()
                && !UnlockStore.has(key, NETHERITE), 4);
        step("creative screen: a bundle inside a shulker box is checked too", () -> {
            ItemStack inner = holding(BUNDLE, NETHERITE);
            ItemStack outer = stack(SHULKER);
            outer.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(inner)));
            creativeSlot(outer);
        }, () -> ticksInStep >= 3 && player.getInventory().getItem(0).isEmpty()
                && !UnlockStore.has(key, NETHERITE), 4);
        step("creative screen: a crossbow loaded with an undiscovered rocket is refused", () -> {
            UnlockStore.add(key, CROSSBOW);
            creativeSlot(holding(CROSSBOW, FIREWORK));
        }, () -> ticksInStep >= 3 && player.getInventory().getItem(0).isEmpty()
                && !UnlockStore.has(key, FIREWORK), 4);
        check("creative screen: a bundle holding only discovered items is allowed",
                () -> creativeSlot(holding(BUNDLE, DIRT)),
                () -> player.getInventory().getItem(0).is(item(BUNDLE)));
        hiddenItemSteps();
        heldItemSteps();
        check("progress counts only items that still exist", () -> {
            player.getInventory().setItem(0, ItemStack.EMPTY);
            UnlockStore.add(key, REMOVED);
        }, () -> progress() == registeredCount());

        // Rule on.
        step("rule on: creative player can be hurt", () -> {
            removeMob();
            UnlockStore.config().creativeTakesDamage = true;
        }, () -> !player.getAbilities().invulnerable, 5);
        check("rule on: flight and instant building stay", () -> {},
                () -> player.getAbilities().mayfly && player.getAbilities().instabuild && player.isCreative());
        check("rule on: damage hurts", () -> {
            heal();
            player.hurtServer(level, level.damageSources().generic(), 5);
        }, () -> player.getHealth() == player.getMaxHealth() - 5);
        step("rule on: hunger drains food", () -> {
            feed();
            player.causeFoodExhaustion(40);
        }, () -> player.getFoodData().getFoodLevel() < 20, 40);
        waitOutHurtCooldown();
        step("rule on: falling while flying does nothing", () -> {
            heal();
            player.getAbilities().flying = true;
            fall(12);
        }, () -> player.getHealth() == player.getMaxHealth(), 2);
        step("rule on: a 12-block fall hurts as much as in survival", () -> {
            heal();
            player.getAbilities().flying = false;
            fall(12);
        }, () -> player.getMaxHealth() - player.getHealth() == survivalFallDamage, 2);
        step("rule on: a zombie targets the player", () -> {
            heal();
            spawnMob("minecraft:zombie");
        }, () -> mob.getTarget() == player, 200);
        step("rule on: the zombie hurts the player", () -> {}, () -> player.getHealth() < player.getMaxHealth(), 200);
        wolfSteps("rule off: a wolf the player hits leaves them alone",
                () -> UnlockStore.config().creativeTakesDamage = false,
                () -> ticksInStep >= 100 && player.getHealth() == player.getMaxHealth(), 101);
        wolfSteps("rule on: a wolf the player hits bites back",
                () -> UnlockStore.config().creativeTakesDamage = true,
                () -> player.getHealth() < player.getMaxHealth(), 200);

        // Death.
        step("pick up three items", () -> {
            removeMob();
            heal();
            UnlockStore.config().forgetCarriedOnDeath = true;
            player.getInventory().setItem(0, stack(DIRT));
            player.getInventory().setItem(1, stack(OAK));
            player.getInventory().setItem(2, stack(DIAMOND));
            // Left in the 2x2 crafting grid, which the game hands back (or drops) after death.
            UnlockStore.add(key, LAPIS);
            player.inventoryMenu.getCraftSlots().setItem(0, stack(LAPIS));
            // Carried inside a bundle.
            UnlockStore.add(key, AMETHYST);
            player.getInventory().setItem(3, holding(BUNDLE, AMETHYST));
            // Lying in an anvil's screen, which drops it when the player dies.
            UnlockStore.add(key, COPPER);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new AnvilMenu(id, inventory,
                    ContainerLevelAccess.create(level, floor)), Component.literal("Anvil")));
            player.containerMenu.getSlot(0).set(stack(COPPER));
            // A starting item is kept, but not the forgotten items inside it.
            UnlockStore.config().startingItems = new ArrayList<>(List.of(DIRT, CHEST));
            UnlockStore.add(key, CHEST);
            ItemStack chest = stack(CHEST);
            chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(stack(DIAMOND), stack(DIRT))));
            player.getInventory().setItem(4, chest);
        }, () -> UnlockStore.has(key, DIRT) && UnlockStore.has(key, OAK) && UnlockStore.has(key, DIAMOND), 5);
        check("an item found but not carried", () -> UnlockStore.add(key, EMERALD), () -> UnlockStore.has(key, EMERALD));
        check("rule on: ordinary damage kills a creative player", () -> {
                player.hurtServer(level, level.damageSources().generic(), 1000);
        }, () -> player.isDeadOrDying());
        check("death forgets the carried items", () -> {},
                () -> !UnlockStore.has(key, OAK) && !UnlockStore.has(key, DIAMOND));
        check("death forgets items left in the crafting grid", () -> {},
                () -> !UnlockStore.has(key, LAPIS) && player.inventoryMenu.getCraftSlots().isEmpty());
        check("death forgets items carried inside a bundle", () -> {}, () -> !UnlockStore.has(key, AMETHYST));
        check("death keeps starting items and items not carried", () -> {},
                () -> UnlockStore.has(key, DIRT) && UnlockStore.has(key, EMERALD));
        step("forgotten items don't drop, starting items do", () -> {},
                () -> dropped(DIRT) && !dropped(OAK) && !dropped(DIAMOND), 5);
        check("death forgets items lying in an open anvil", () -> {}, () -> !UnlockStore.has(key, COPPER) && !dropped(COPPER));
        check("a starting item drops without the forgotten items inside it", () -> {}, () -> droppedStack(CHEST) != null
                && droppedStack(CHEST).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream()
                        .noneMatch(inside -> inside.is(item(DIAMOND))));

        // Survival: the mod stays out of the way, with every death rule turned up.
        step("survival: a second player joins in survival", () -> {
            clearDrops();
            UnlockStore.config().forgetCarriedOnDeath = true;
            UnlockStore.config().forgetOnDeath = 5;
            survivor = joinTestPlayer();
            survivorKey = Discovery.key(survivor);
            survivor.setGameMode(GameType.SURVIVAL);
            survivor.teleportTo(level, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, java.util.Set.of(), 0, 0, false);
        }, () -> !survivor.isCreative() && survivor.connection.hasClientLoaded(), 400);
        step("survival: holding items doesn't discover them", () -> {
            survivor.getInventory().setItem(0, stack(GOLD));
            survivor.getInventory().setItem(1, stack(BED));
        }, () -> ticksInStep >= 5 && !UnlockStore.has(survivorKey, GOLD) && !UnlockStore.has(survivorKey, BED), 6);
        check("survival: an item found in creative earlier", () -> {
            UnlockStore.add(survivorKey, EMERALD);
            survivor.getInventory().setItem(2, stack(EMERALD));
        }, () -> UnlockStore.has(survivorKey, EMERALD));
        check("survival: ordinary damage kills a survival player", () -> {
            survivor.hurtServer(level, level.damageSources().generic(), 1000);
        }, () -> survivor.isDeadOrDying());
        check("survival: death forgets nothing", () -> {}, () -> UnlockStore.has(survivorKey, EMERALD));
        step("survival: every carried item drops", () -> {},
                () -> dropped(GOLD) && dropped(BED) && dropped(EMERALD), 5);
    }

    /**
     * Items an ordinary-looking item can bring along without showing them: a modified game or a saved hotbar
     * can put any data on a discovered item. Each of these gives the player NETHERITE (or a mob, or loot)
     * once it is placed, eaten or broken, so the creative screen must refuse them all.
     */
    private void hiddenItemSteps() {
        String itemNbt = "{id:\"" + NETHERITE + "\",count:1}";
        check("hidden items: the test player knows the wrappers", () -> {
            for (String known : List.of(CHEST, PIG_EGG, FRAME, POT, "minecraft:mushroom_stew", "minecraft:painting",
                    "minecraft:armor_stand", "minecraft:campfire", "minecraft:beehive", "minecraft:enchanted_book")) UnlockStore.add(key, known);
            for (String unknown : List.of(NETHERITE, NETHERITE_BLOCK, COW_EGG, "minecraft:bowl", SHERD)) UnlockStore.remove(key, unknown);
        }, () -> UnlockStore.has(key, POT) && !UnlockStore.has(key, NETHERITE));
        refused("a chest with items in its block data", () -> blockData(CHEST, "{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"" + NETHERITE + "\",count:1}]}"));
        refused("a chest whose block data leaves out the count", () -> blockData(CHEST, "{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"netherite_ingot\"}]}"));
        refused("a chest that rolls dungeon loot", () -> blockData(CHEST, "{id:\"minecraft:chest\",LootTable:\"minecraft:chests/end_city_treasure\"}"));
        refused("a chest with a loot component", () -> with(CHEST, DataComponents.CONTAINER_LOOT, "{loot_table:\"minecraft:chests/end_city_treasure\"}"));
        refused("an item frame holding an item", () -> entityData(FRAME, "{id:\"minecraft:item_frame\",Item:" + itemNbt + "}"));
        refused("an armor stand holding an item", () -> entityData("minecraft:armor_stand", "{id:\"minecraft:armor_stand\",equipment:{mainhand:" + itemNbt + "}}"));
        refused("a pig egg that makes a cow", () -> entityData(PIG_EGG, "{id:\"minecraft:cow\"}"));
        refused("a pig egg that drops an item", () -> entityData(PIG_EGG, "{id:\"minecraft:item\",Item:" + itemNbt + "}"));
        refused("a pig egg that makes a falling block", () -> entityData(PIG_EGG, "{id:\"minecraft:falling_block\",BlockState:{Name:\"" + NETHERITE_BLOCK + "\"},Time:1}"));
        refused("food that leaves an item behind", () -> with("minecraft:mushroom_stew", DataComponents.USE_REMAINDER, "{id:\"" + NETHERITE + "\"}"));
        refused("a decorated pot made of ingots", () -> pot(NETHERITE));
        refused("a decorated pot with undiscovered sherds", () -> pot(SHERD));
        // What the creative tabs really hold must keep working.
        allowed("a stew whose bowl isn't discovered", () -> stack("minecraft:mushroom_stew"));
        allowed("a painting with its picture set", () -> entityData("minecraft:painting", "{id:\"minecraft:painting\",variant:\"minecraft:kebab\"}"));
        allowed("a plain decorated pot", () -> stack(POT));
        allowed("a decorated pot of bricks", () -> pot("minecraft:brick"));
        allowed("a chest with a discovered item in its block data", () -> blockData(CHEST, "{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"" + DIRT + "\",count:1}]}"));
        allowed("a renamed chest", () -> blockData(CHEST, "{id:\"minecraft:chest\",CustomName:\"minecraft:netherite_ingot\"}"));
    }

    /**
     * Moving an item around inside the creative screen takes it out of one slot and asks for it in another.
     * Something the player really holds must survive that, whatever it carries.
     */
    private void heldItemSteps() {
        check("moving a found shulker box with undiscovered items in it keeps it", () -> {
            player.getInventory().clearContent();
            ItemStack box = holding(SHULKER, NETHERITE);
            player.getInventory().setItem(0, box.copy());
            creativePacket(36, ItemStack.EMPTY);
            creativePacket(37, box.copy());
        }, () -> holdsNetherite(player.getInventory().getItem(1)));
        check("swapping it with another stack keeps both", () -> {
            player.getInventory().setItem(2, stack(DIRT));
            ItemStack box = player.getInventory().getItem(1).copy();
            creativePacket(37, ItemStack.EMPTY);
            creativePacket(38, box);
            creativePacket(37, stack(DIRT));
        }, () -> holdsNetherite(player.getInventory().getItem(2)) && player.getInventory().getItem(1).is(item(DIRT)));
        check("a crossbow the game loaded with a free arrow can be moved", () -> {
            UnlockStore.remove(key, "minecraft:arrow");
            ItemStack bow = holding(CROSSBOW, "minecraft:arrow");
            player.getInventory().setItem(0, bow.copy());
            creativePacket(36, ItemStack.EMPTY);
            creativePacket(39, bow.copy());
        }, () -> player.getInventory().getItem(3).is(item(CROSSBOW)));
        check("throwing it out of the creative screen drops it", () -> {
            clearDrops();
            ItemStack box = player.getInventory().getItem(2).copy();
            creativePacket(38, ItemStack.EMPTY);
            creativePacket(-1, box);
        }, () -> dropped(SHULKER));
        check("a box the player never held is still refused", () -> {
            clearDrops();
            creativePacket(37, holding(SHULKER, NETHERITE_BLOCK));
        }, () -> !player.getInventory().getItem(1).is(item(SHULKER)));
        check("forgetting an item takes it out of a bundle too", () -> {
            player.getInventory().clearContent();
            ItemStack bundle = stack(BUNDLE);
            bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(stack(DIRT)), ItemStackTemplate.fromNonEmptyStack(stack(NETHERITE)))));
            player.getInventory().setItem(0, bundle);
            UnlockStore.add(key, NETHERITE);
            Discovery.forget(server, key, List.of(NETHERITE));
        }, () -> player.getInventory().getItem(0).is(item(BUNDLE))
                && player.getInventory().getItem(0).get(DataComponents.BUNDLE_CONTENTS).size() == 1);
        check("held items: done", () -> player.getInventory().clearContent(), () -> true);
    }

    private void refused(String what, java.util.function.Supplier<ItemStack> made) {
        check("hidden items: " + what + " is refused", () -> creativeSlot(made.get()), () -> player.getInventory().getItem(0).isEmpty());
    }

    private void allowed(String what, java.util.function.Supplier<ItemStack> made) {
        check("hidden items: " + what + " is allowed", () -> creativeSlot(made.get()), () -> !player.getInventory().getItem(0).isEmpty());
    }

    /** An item with one part of its data written the way a command or a saved file has it. */
    private <T> ItemStack with(String id, DataComponentType<T> part, String data) {
        ItemStack stack = stack(id);
        stack.set(part, parse(part, data).getOrThrow());
        return stack;
    }

    private <T> com.mojang.serialization.DataResult<T> parse(DataComponentType<T> part, String data) {
        try {
            return part.codecOrThrow().parse(server.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                    TagParser.parseCompoundFully("{value:" + data + "}").get("value"));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(data, e);
        }
    }

    private ItemStack blockData(String id, String data) {
        return with(id, DataComponents.BLOCK_ENTITY_DATA, data);
    }

    private ItemStack entityData(String id, String data) {
        return with(id, DataComponents.ENTITY_DATA, data);
    }

    /** A decorated pot with the same thing on all four sides. 26.4 names the sides, older versions list them. */
    private ItemStack pot(String part) {
        String side = "\"" + part + "\"";
        ItemStack stack = stack(POT);
        stack.set(DataComponents.POT_DECORATIONS, parse(DataComponents.POT_DECORATIONS, "[" + String.join(",", side, side, side, side) + "]").result()
                .orElseGet(() -> parse(DataComponents.POT_DECORATIONS, "{back:" + side + ",left:" + side + ",right:" + side + ",front:" + side + "}").getOrThrow()));
        return stack;
    }

    private static boolean holdsNetherite(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().anyMatch(inside -> inside.is(item(NETHERITE)));
    }

    private void creativePacket(int slot, ItemStack stack) {
        player.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(slot, stack));
    }

    private @org.jspecify.annotations.Nullable ItemStack droppedStack(String id) {
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(floor).inflate(8))) {
            if (entity.getItem().is(item(id))) return entity.getItem();
        }
        return null;
    }

    /** Takes away the items the creative death dropped, so the survival checks see only their own. */
    private void clearDrops() {
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(floor).inflate(8))) item.discard();
    }

    /**
     * Spawns a wolf and lets it settle for a few ticks before the player hits it: a mob that is
     * hurt on the tick it appears doesn't register who hit it.
     */
    private void wolfSteps(String name, Runnable setup, BooleanSupplier done, int maxTicks) {
        step(name + " (setup)", () -> {
            setup.run();
            heal();
            spawnMob("minecraft:wolf");
        }, () -> ticksInStep >= 5, 6);
        step(name, this::provoke, done, maxTicks);
    }

    /**
     * After a hit, a player only takes the part of the next hit that is bigger, for 10 ticks. Steps
     * that compare damage wait it out so the numbers are whole.
     */
    private void waitOutHurtCooldown() {
        step("wait out the last hit's cooldown", () -> {}, () -> ticksInStep >= 20, 21);
    }

    private ServerPlayer joinTestPlayer() {
        GameProfile profile = new GameProfile(new UUID(0xCD5E1F7E57L, System.nanoTime()), "cd-test-player");
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer joined = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, joined, cookie);
        return joined;
    }

    private void heal() {
        player.setHealth(player.getMaxHealth());
        player.hurtTime = 0;
    }

    private void feed() {
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0F);
    }

    /**
     * Drops the player from a height the way the server sees a fall: the player's game reports
     * each move, and the server adds up the distance and checks for damage on landing.
     */
    private void fall(int blocks) {
        player.resetFallDistance();
        Vec3 start = Vec3.atBottomCenterOf(floor).add(0, blocks, 0);
        player.setPos(start);
        double step = 0.5;
        for (double dropped = step; dropped <= blocks; dropped += step) {
            boolean landed = dropped >= blocks;
            player.setPos(start.subtract(0, dropped, 0));
            reportMove(-step, landed);
        }
    }

    /**
     * The call the server makes for each move the player's game reports. 26.4 renamed it, so it
     * is looked up by name; test code only.
     */
    private void reportMove(double dy, boolean onGround) {
        try {
            try {
                Method move = net.minecraft.world.entity.Entity.class.getMethod(
                        "updateFallDistanceAndCheckFallDamageForClientControlledEntity", Vec3.class, boolean.class);
                move.invoke(player, new Vec3(0, dy, 0), onGround);
            } catch (NoSuchMethodException renamed) {
                Method move = ServerPlayer.class.getMethod(
                        "doCheckFallDamage", double.class, double.class, double.class, boolean.class);
                move.invoke(player, 0.0, dy, 0.0, onGround);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("can't report a move", e);
        }
    }

    /** Puts a mob three blocks from the player, after taking away the last one. */
    private void spawnMob(String id) {
        removeMob();
        // Looked up by id: the class holding the entity type constants moves between versions.
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id));
        if (!(type.create(level, EntitySpawnReason.COMMAND) instanceof Mob created)) {
            throw new IllegalStateException("could not make " + id);
        }
        mob = created;
        mob.snapTo(floor.getX() + 3.5, floor.getY(), floor.getZ() + 0.5, 90, 0);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
    }

    private void removeMob() {
        if (mob != null) mob.discard();
        mob = null;
    }

    /** The player punches the mob once, as a neutral mob's reason to fight back. */
    private void provoke() {
        mob.hurtServer(level, level.damageSources().playerAttack(player), 1);
    }

    private boolean dropped(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        return !level.getEntitiesOfClass(ItemEntity.class, new AABB(floor).inflate(8),
                entity -> entity.getItem().is(item)).isEmpty();
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    /** A container item (bundle, shulker box or crossbow) with one item inside. */
    private static ItemStack holding(String containerId, String insideId) {
        ItemStack container = stack(containerId);
        ItemStack inside = stack(insideId);
        if (container.is(item(BUNDLE))) {
            container.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(inside))));
        } else if (container.is(item(CROSSBOW))) {
            container.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(inside)));
        } else {
            container.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(inside)));
        }
        return container;
    }

    /** What the creative screen sends when the player puts an item in their first hotbar slot. */
    private void creativeSlot(ItemStack stack) {
        player.getInventory().setItem(0, ItemStack.EMPTY);
        player.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(36, stack));
    }

    /** What /discovery progress reports for the test player. */
    private int progress() {
        try {
            var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>();
            net.wbmjunior.creativediscovery.command.DiscoveryCommands.register(dispatcher);
            return dispatcher.execute("discovery", player.createCommandSourceStack().withSuppressedOutput());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int registeredCount() {
        int count = 0;
        for (String id : UnlockStore.view(key)) {
            Identifier parsed = Identifier.tryParse(id);
            if (parsed != null && BuiltInRegistries.ITEM.containsKey(parsed)) count++;
        }
        return count;
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
    }

    private static DiscoveryConfig copy(DiscoveryConfig from) {
        DiscoveryConfig to = new DiscoveryConfig();
        to.enabled = from.enabled;
        to.announceDiscoveries = from.announceDiscoveries;
        to.sharedDiscoveries = from.sharedDiscoveries;
        to.creativeTakesDamage = from.creativeTakesDamage;
        to.forgetCarriedOnDeath = from.forgetCarriedOnDeath;
        to.forgetOnDeath = from.forgetOnDeath;
        to.startingItems = new ArrayList<>(from.startingItems);
        return to;
    }

    private void restoreConfig() {
        DiscoveryConfig config = UnlockStore.config();
        config.enabled = savedConfig.enabled;
        config.announceDiscoveries = savedConfig.announceDiscoveries;
        config.sharedDiscoveries = savedConfig.sharedDiscoveries;
        config.creativeTakesDamage = savedConfig.creativeTakesDamage;
        config.forgetCarriedOnDeath = savedConfig.forgetCarriedOnDeath;
        config.forgetOnDeath = savedConfig.forgetOnDeath;
        config.startingItems = savedConfig.startingItems;
    }
}
