package com.blanoir.tempos.client.module.impl.combat.silentaura.legacy;

import com.blanoir.tempos.client.manager.combat.ClickScheduler;
import com.blanoir.tempos.client.manager.input.CombatInputController;
import com.blanoir.tempos.client.module.impl.combat.Displace;
import com.blanoir.tempos.client.module.impl.combat.HitSelect;
import com.blanoir.tempos.client.module.impl.combat.critical.Critical;
import com.blanoir.tempos.client.module.impl.combat.silentaura.SilentAuraAttackRay;
import com.blanoir.tempos.client.module.impl.combat.silentaura.SilentAuraConfig;
import com.blanoir.tempos.client.module.impl.combat.silentaura.SilentAuraRuntime;
import com.blanoir.tempos.client.render.animation.Animations;

import net.minecraft.client.Minecraft;

/** CPS and block phases are independent of Latest's cooldown and Critical reservations. */
public final class LegacyCombat {
    private static final ClickScheduler CLICKS = new ClickScheduler();

    private LegacyCombat() {}

    public static String tick(Minecraft client) {
        var ray = SilentAuraAttackRay.find(client);
        if (ray.target() == null) return ray.gate();
        if (HitSelect.INSTANCE.shouldDelay(client, ray.target()))
            return "hitselect " + HitSelect.INSTANCE.statusTag();
        if (!CLICKS.ready(System.nanoTime())) return "cps";
        if (!LegacyBlock.beforeAttack(client)) return "unblocking";
        if (client.player.isUsingItem()) return "using item";
        // Use the installed client's native attack -> swing path before its movement packet.
        // Selecting Legacy changes combat timing, never the wire protocol or packet order.
        boolean attacked = Displace.INSTANCE.attackAura(client, ray.hit(), fresh -> {
            if (Displace.INSTANCE.isDispatching()
                    && (!CLICKS.ready(System.nanoTime()) || client.player.isUsingItem()
                            || HitSelect.INSTANCE.shouldDelay(client, ray.target())
                            || !LegacyBlock.beforeAttack(client))) return false;
            boolean completed = Critical.INSTANCE.withoutSilentAuraCritical(
                    () -> CombatInputController.attackTargetNow(client, fresh, true));
            completed = Displace.INSTANCE.completedAttack(completed);
            if (completed) {
                CLICKS.clicked(System.nanoTime(), SilentAuraConfig.minCps(), SilentAuraConfig.maxCps(),
                        SilentAuraConfig.clickRandomization());
                LegacyBlock.afterAttack(client);
                Animations.onAttack();
                SilentAuraRuntime.onSuccessfulAttack(client, ray.target());
            }
            return completed;
        });
        return attacked ? "attack" : "attack dispatch";
    }

    public static void reset() {
        CLICKS.reset();
    }
}
