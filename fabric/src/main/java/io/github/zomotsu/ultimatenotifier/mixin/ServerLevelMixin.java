package io.github.zomotsu.ultimatenotifier.mixin;

import io.github.zomotsu.ultimatenotifier.NotifierFabric;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fabric API has no event that tells a new entity from one loaded with its chunk (NeoForge's
 * EntityJoinLevelEvent#loadedFromDisk). Every newly added entity passes through ServerLevel#addEntity;
 * entities read from a chunk go another way.
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "addEntity", at = @At("RETURN"))
    private void cobblemonUltimateNotifier$onAddEntity(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            NotifierFabric.onNewEntity(entity, (ServerLevel) (Object) this);
        }
    }
}
