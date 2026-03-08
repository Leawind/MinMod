package io.github.leawind.minmod.world;

import com.mojang.serialization.Codec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class SavedBlockData extends SavedData {
  private static final Codec<SavedBlockData> CODEC =
      Codec.INT.xmap(
          SavedBlockData::new, // Create a new 'SavedBlockData' from the stored number.
          SavedBlockData
              ::getBlocksBroken // Return the number from the 'SavedBlockData' to be saved/
          );

  private static final SavedDataType<SavedBlockData> TYPE =
      new SavedDataType<>(
          "saved_block_data", // The unique name for this saved data.
          SavedBlockData::new, // If there's no 'SavedBlockData', yet create one and refresh fields.
          CODEC, // The codec used for serialization/deserialization.
          null // A data fixer, which is not needed here.
          );

  private int blocksBroken;

  public SavedBlockData() {
    this(0);
  }

  public SavedBlockData(int count) {
    blocksBroken = count;
  }

  public int getBlocksBroken() {
    return blocksBroken;
  }

  public void incrementBlocksBroken() {
    blocksBroken++;

    // If saved data is not marked dirty, nothing will be saved when Minecraft closes.
    setDirty();
  }

  public static SavedBlockData getSavedBlockData(MinecraftServer server) {
    // This could be either the overworld or another dimension.
    ServerLevel level = server.getLevel(ServerLevel.OVERWORLD);

    if (level == null) {
      return new SavedBlockData(); // Return a new instance if the level is null.
    }

    // The first time the following 'computeIfAbsent' function is called, it creates a new
    // 'SavedBlockData'
    // instance and stores it inside the 'DimensionDataStorage'.
    // Subsequent calls to 'computeIfAbsent' returns the saved 'SavedBlockData' NBT on disk to the
    // Codec in our type,
    // using the Codec to decode the NBT into our saved data.
    return level.getDataStorage().computeIfAbsent(TYPE);
  }
}
