package io.github.leawind.minmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.leawind.inventory.event.SimpleEventEmitter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

public class GameClientApi {
  public static final List<AABB> aabbList = new ArrayList<>();

  public static final SimpleEventEmitter<Void> ON_GAME_RENDERER_CLOSE = new SimpleEventEmitter<>();

  public static final class RenderContext {
    public LevelRenderState renderState;
    public PoseStack matrices;

    public void prepare(LevelRenderState renderState, PoseStack matrices) {
      this.renderState = renderState;
      this.matrices = matrices;
    }

    public boolean isPresent() {
      return renderState == null || matrices == null;
    }
  }

  public static final SimpleEventEmitter<RenderContext> ON_BEFORE_TRANSLUCENT =
      new SimpleEventEmitter<>();
  public static final SimpleEventEmitter<RenderContext> ON_BEFORE_DEBUG_RENDER =
      new SimpleEventEmitter<>();

  static {
    {
      GameClientApi.aabbList.clear();
      Random random = new Random();
      final int range = 100;
      final int maxSize = 10;
      for (int i = 0; i < 1000; i++) {
        var corner1 =
            new Vec3i(random.nextInt(range), random.nextInt(range), random.nextInt(range));
        var size =
            new Vec3i(random.nextInt(maxSize), random.nextInt(maxSize), random.nextInt(maxSize));
        var corner2 = corner1.offset(size);
        GameClientApi.aabbList.add(AABB.of(BoundingBox.fromCorners(corner1, corner2)));
      }
    }

    ON_GAME_RENDERER_CLOSE.on(() -> CustomRenderPipeline.getInstance().close());

    ON_BEFORE_TRANSLUCENT.on(
        (context) -> {
          if (context.isPresent()) {
            return;
          }
          CustomRenderPipeline.getInstance().extractAndDrawWaypoint(context);
        });
  }
}
