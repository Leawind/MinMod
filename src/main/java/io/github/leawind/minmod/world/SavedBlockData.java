package io.github.leawind.minmod.world;

import com.mojang.serialization.Codec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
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

  public static SavedBlockData getSavedBlockData(Level level) {
    if (level == null) {
      return new SavedBlockData(); // Return a new instance if the level is null.
    }

    if (level instanceof ServerLevel serverLevel) {
      return serverLevel.getDataStorage().computeIfAbsent(TYPE);
    }
    io.github.leawind.minmod.MinMod.LOGGER.warn("Level is not a server level!");
    return new SavedBlockData();
  }
}
