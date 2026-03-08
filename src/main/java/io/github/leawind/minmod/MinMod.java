package io.github.leawind.minmod;

import com.mojang.logging.LogUtils;
import io.github.leawind.minmod.world.SavedBlockData;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

@SuppressWarnings("unused")
public class MinMod implements ModInitializer {
  public static final String MOD_ID = "minmod";
  public static final String MOD_NAME = "MinMod";

  public static final Logger LOGGER = LogUtils.getLogger();

  private static int blocksBroken = 0; // keeps track of the number of blocks broken

  private static final boolean USE_SAVED_DATA = true;

  @Override
  public void onInitialize() {
    LOGGER.info("Hello from {} ({})", MOD_NAME, MOD_ID);
    if (USE_SAVED_DATA) {

      PlayerBlockBreakEvents.AFTER.register(
          (level, player, pos, state, blockEntity) -> {
            MinecraftServer server = level.getServer();

            if (server == null) {
              return;
            }

            // Retrieve the saved block data from the server.
            SavedBlockData savedData = SavedBlockData.getSavedBlockData(server);

            savedData.incrementBlocksBroken(); // Increment the counter each time a block is broken.
            player.displayClientMessage(
                Component.literal("Blocks broken: " + savedData.getBlocksBroken()), false);
          });

    } else {

      PlayerBlockBreakEvents.AFTER.register(
          (level, player, pos, state, blockEntity) -> {
            blocksBroken++; // increment the counter each time a block is broken
            player.displayClientMessage(Component.literal("Blocks broken: " + blocksBroken), false);
          });
    }
  }
}
