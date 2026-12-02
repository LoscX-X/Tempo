package com.blanoir.tempos.client.module.impl.player;

import com.blanoir.tempos.client.access.GameAccess;
import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.config.settings.BooleanSetting;
import com.blanoir.tempos.client.input.PhysicalInput;
import com.blanoir.tempos.client.module.framework.ClientFeature;
import com.blanoir.tempos.client.module.framework.ModuleCategory;
import com.blanoir.tempos.client.module.framework.ModuleInfo;
import com.blanoir.tempos.client.module.framework.ModuleModel.Setting;
import com.blanoir.tempos.client.module.impl.misc.Freecam;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

@ModuleInfo(
        category = ModuleCategory.PLAYER,
        description = "Uses physical movement keys in selected inventory screens; pauses for recipe search.")
public final class InvWalk extends ClientFeature {
    public static final InvWalk INSTANCE = new InvWalk();

    private final BooleanSetting enabled = bool("enabled", false);
    private final BooleanSetting inventory = bool("inventory", true);
    private final BooleanSetting container = bool("container", true);
    private final BooleanSetting shulker = bool("shulker", true);
    private final BooleanSetting jump = bool("jump", false);
    private final BooleanSetting sneak = bool("sneak", false);
    private final BooleanSetting sprint = bool("sprint", false);
    private final BooleanSetting groundOnly = bool("groundOnly", false);

    private InvWalk() {
        super("invwalk", "InvWalk");
    }

    @Override
    public boolean isEnabled() {
        return enabled.get();
    }

    @Override
    public int setEnabled(Minecraft client, boolean value) {
        enabled.set(value);
        return 1;
    }

    /** Called at KeyboardInput RETURN, before Scaffold filtering and MoveFix capture. */
    public void applyInput(Minecraft client, KeyboardInput keyboard) {
        if (!enabled.get() || client == null || keyboard == null
                || client.player == null || client.level == null || client.gameMode == null
                || !client.isWindowActive() || client.player.isDeadOrDying()
                || client.player.isSpectator() || Freecam.INSTANCE.isActive()
                || groundOnly.get() && !client.player.onGround()) return;
        Screen screen = MinecraftClientAccess.screen(client);
        if (!allows(screen) || hasTextInput(screen)) return;

        boolean forward = down(client, client.options.keyUp);
        boolean backward = down(client, client.options.keyDown);
        boolean left = down(client, client.options.keyLeft);
        boolean right = down(client, client.options.keyRight);
        boolean shift = sneak.get() && down(client, client.options.keyShift);
        keyboard.keyPresses = new Input(
                forward, backward, left, right,
                jump.get() && down(client, client.options.keyJump), shift,
                sprint.get() && forward && !backward && !shift
                        && down(client, client.options.keySprint));
        GameAccess.moveVector(
                keyboard,
                new Vec2(impulse(left, right), impulse(forward, backward)).normalized());
    }

    private boolean allows(Screen screen) {
        if (screen == null) return false;
        if (screen.getClass() == ContainerScreen.class) return container.get();
        if (screen.getClass() == ShulkerBoxScreen.class) return shulker.get();
        if (screen.getClass() != InventoryScreen.class || !inventory.get()) return false;
        // Older recipe books hide their private search box from the focus tree.
        // All four versions expose the component itself as a direct screen child.
        boolean foundRecipeBook = false;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof RecipeBookComponent<?> book) {
                foundRecipeBook = true;
                if (book.isVisible()) return false;
            }
        }
        return foundRecipeBook;
    }

    private static boolean hasTextInput(GuiEventListener listener) {
        if (listener instanceof RecipeBookComponent<?> book && !book.isVisible()) return false;
        if (listener instanceof EditBox edit && edit.isVisible() && edit.canConsumeInput()) return true;
        if (listener instanceof ContainerEventHandler container) {
            for (GuiEventListener child : container.children()) {
                if (hasTextInput(child)) return true;
            }
        }
        return false;
    }

    private static boolean down(Minecraft client, KeyMapping key) {
        return key != null && PhysicalInput.isDown(client, GameAccess.boundKey(key));
    }

    private static float impulse(boolean positive, boolean negative) {
        return positive == negative ? 0 : positive ? 1 : -1;
    }

    @Override
    protected Setting[] defineSettings() {
        return new Setting[] {
            toggle(inventory, "inventory", "Inventory (recipe book closed)"),
            toggle(container, "container", "Containers"),
            toggle(shulker, "shulker", "Shulker boxes"),
            toggle(jump, "jump", "Jump key"),
            toggle(sneak, "sneak", "Sneak key"),
            toggle(sprint, "sprint", "Sprint key"),
            toggle(groundOnly, "ground_only", "Only on ground")
        };
    }

    private static Setting toggle(BooleanSetting setting, String id, String label) {
        return setting.describe(id, label, (client, value) -> {
            setting.set(value);
            return 1;
        });
    }

    private static BooleanSetting bool(String name, boolean fallback) {
        return new BooleanSetting.Builder().name("invwalk." + name).defaultValue(fallback).build();
    }
}
