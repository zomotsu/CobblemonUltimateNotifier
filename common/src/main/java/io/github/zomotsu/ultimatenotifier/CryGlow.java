package io.github.zomotsu.ultimatenotifier;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Arrays;

/** Draws the glow of a cry at the edge of the screen. It follows the Pokemon's side as the player turns. Client only. */
final class CryGlow {
    static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "cry_glow");

    private static final float STRENGTH = 0.6F;
    private static final float REPEAT_STRENGTH = 0.35F;
    /** How far the glow reaches from the edge to the middle of the screen. */
    private static final float DEPTH = 0.3F;
    private static final int RINGS = 5;
    private static final int STEPS = 72;

    private record Glow(Vec3 source, boolean directional, float strength, int rgb) {
    }

    private static @Nullable Glow current;
    private static long startedAt;

    private CryGlow() {
    }

    static void show(GlowPayload glow) {
        if (NotifierClientConfig.wants(glow.kind())) {
            begin(glow.source(), glow.directional(), glow.isRepeat() ? REPEAT_STRENGTH : STRENGTH,
                    NotifierClientConfig.nameColor(glow.kind()));
        }
    }

    /** For a Pokemon of the player's own list. */
    static void show(Vec3 source, boolean directional, ChatFormatting color) {
        begin(source, directional, STRENGTH, color);
    }

    private static void begin(Vec3 source, boolean directional, float strength, ChatFormatting color) {
        if (NotifierClientConfig.NOTIFY_ME.get() && NotifierClientConfig.CRY_GLOW.get()) {
            Integer rgb = color.getColor();
            current = new Glow(source, directional, strength, rgb == null ? 0xFFFFFF : rgb);
            startedAt = Util.getMillis();
        }
    }

    static void clear() {
        current = null;
    }

    static void render(GuiGraphics gfx, DeltaTracker delta) {
        Glow glow = current;
        if (glow == null) {
            return;
        }
        long age = Util.getMillis() - startedAt;
        if (age >= GlowPayload.MILLIS) {
            current = null;
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null) {
            return;
        }
        var camera = minecraft.gameRenderer.getMainCamera();
        Vec3 viewer = camera.getPosition();
        // Right above or below there is no side to show.
        boolean side = glow.directional() && viewer.subtract(glow.source()).horizontalDistanceSqr() > 4;
        float bearing = side ? GlowPayload.bearing(viewer, camera.getYRot(), glow.source()) : 0F;
        float alpha = GlowPayload.brightness(age) * glow.strength();
        draw(gfx, gfx.guiWidth(), gfx.guiHeight(), glow.rgb(), alpha, side, bearing);
    }

    /** The glow on the small screen of the settings, from the right, {@code age} milliseconds after the cry. */
    static void preview(GuiGraphics gfx, int width, int height, long age, ChatFormatting color) {
        Integer rgb = color.getColor();
        draw(gfx, width, height, rgb == null ? 0xFFFFFF : rgb, GlowPayload.brightness(age) * STRENGTH, true, 90F);
    }

    private static void draw(GuiGraphics gfx, int width, int height, int rgb, float alpha, boolean side, float bearing) {
        float w = width / 2F;
        float h = height / 2F;
        float corner = (float) Math.toDegrees(Math.atan2(w, h));
        // Even steps around the screen, and the corners themselves, so that they are not cut off.
        float[] angles = new float[STEPS + 5];
        for (int i = 0; i <= STEPS; i++) {
            angles[i] = i * 360F / STEPS;
        }
        angles[STEPS + 1] = corner;
        angles[STEPS + 2] = 180F - corner;
        angles[STEPS + 3] = 180F + corner;
        angles[STEPS + 4] = 360F - corner;
        Arrays.sort(angles);

        Matrix4f matrix = gfx.pose().last().pose();
        VertexConsumer buffer = gfx.bufferSource().getBuffer(RenderType.gui());
        for (int i = 1; i < angles.length; i++) {
            float a = angles[i - 1];
            float b = angles[i];
            float alphaA = alpha * (side ? GlowPayload.spread(a - bearing) : 0.6F);
            float alphaB = alpha * (side ? GlowPayload.spread(b - bearing) : 0.6F);
            for (int ring = 0; ring < RINGS; ring++) {
                float out = (float) ring / RINGS;
                float in = (float) (ring + 1) / RINGS;
                // Counterclockwise on the screen, as GuiGraphics.fill does: the other side is not drawn.
                vertex(buffer, matrix, w, h, a, out, rgb, alphaA);
                vertex(buffer, matrix, w, h, a, in, rgb, alphaA);
                vertex(buffer, matrix, w, h, b, in, rgb, alphaB);
                vertex(buffer, matrix, w, h, b, out, rgb, alphaB);
            }
        }
        gfx.flush();
    }

    /** A point on the ray from the middle of the screen to its edge; {@code depth} 0 is the edge, 1 the end of the glow. */
    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float w, float h, float degrees, float depth,
                               int rgb, float alpha) {
        float dx = Mth.sin(degrees * Mth.DEG_TO_RAD);
        float dy = -Mth.cos(degrees * Mth.DEG_TO_RAD);
        float reach = Math.min(Math.abs(dx) < 1.0E-4F ? Float.MAX_VALUE : w / Math.abs(dx),
                Math.abs(dy) < 1.0E-4F ? Float.MAX_VALUE : h / Math.abs(dy)) * (1F - DEPTH * depth);
        float fade = (1F - depth) * (1F - depth);
        buffer.addVertex(matrix, w + dx * reach, h + dy * reach, 0F)
                .setColor(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, (int) (alpha * fade * 255F));
    }
}
