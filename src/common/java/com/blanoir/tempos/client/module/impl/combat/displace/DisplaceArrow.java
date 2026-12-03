package com.blanoir.tempos.client.module.impl.combat.displace;

import com.blanoir.tempos.client.access.MinecraftClientAccess;
import com.blanoir.tempos.client.event.frame.WorldRenderEvent;
import com.blanoir.tempos.client.render.WorldOverlayRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A short-lived direction marker using the existing world overlay resources. */
public final class DisplaceArrow {
    private final List<WorldOverlayRenderer.ColoredBox> boxes = new ArrayList<>(24);
    private Vec3 origin;
    private Vec3 direction;
    private long shownAt;

    public void show(Vec3 position, float yaw) {
        origin = position.add(0, 1.2, 0);
        direction = Vec3.directionFromRotation(0, yaw);
        shownAt = System.nanoTime();
    }

    public void clear() {
        origin = direction = null;
        boxes.clear();
    }

    public void render(Minecraft client, WorldRenderEvent event) {
        if (origin == null || client.player == null || MinecraftClientAccess.isHudHidden(client)) return;
        double age = (System.nanoTime() - shownAt) / 1_000_000D;
        if (age < 0 || age > 600) {
            clear();
            return;
        }
        float alpha = (float) Math.min(1, Math.min(age / 100, (600 - age) / 100));
        Vec3 camera = MinecraftClientAccess.camera(client).position();
        Vec3 start = origin.subtract(camera).add(direction.scale(.6 + Math.min(age / 450, 1) * .5));
        Vec3 end = start.add(direction.scale(.65));
        Vec3 across = new Vec3(-direction.z, 0, direction.x);
        boxes.clear();
        segment(start, end, 9, alpha);
        segment(end, end.subtract(direction.scale(.25)).add(across.scale(.2)), 5, alpha);
        segment(end, end.subtract(direction.scale(.25)).subtract(across.scale(.2)), 5, alpha);
        WorldOverlayRenderer.render(client, event.poseStack(), boxes, "Displace direction");
    }

    private void segment(Vec3 from, Vec3 to, int count, float alpha) {
        for (int i = 0; i < count; i++) {
            Vec3 point = from.lerp(to, i / (double) (count - 1));
            float x = (float) point.x, y = (float) point.y, z = (float) point.z;
            boxes.add(new WorldOverlayRenderer.ColoredBox(
                    x - .025F, y - .025F, z - .025F, x + .025F, y + .025F, z + .025F,
                    1, 1, 1, alpha));
        }
    }
}
