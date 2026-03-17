package io.github.leawind.minmod.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.leawind.minmod.client.GameClientApi;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
  @Shadow @Final private LevelRenderState levelRenderState;

  @Unique GameClientApi.RenderContext context = new GameClientApi.RenderContext();

  @Inject(
      method = "method_62214",
      at =
          @At(
              value = "INVOKE_STRING",
              target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V",
              args = "ldc=translucent"))
  private void beforeTranslucentRender(CallbackInfo ci, @Local PoseStack matrices) {
    context.prepare(levelRenderState, matrices);
    GameClientApi.ON_BEFORE_TRANSLUCENT.emit(context);
  }
}
