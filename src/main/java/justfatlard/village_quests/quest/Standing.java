package justfatlard.village_quests.quest;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** The blocks of one kind standing around a village, against how many stood there when the work was taken on. */
final class Standing {
   static final int REACH = 48;
   private static final int BELOW = 24;
   private static final int ABOVE = 64;

   /** One for a bed, though it is two blocks. */
   static final Predicate<BlockState> BEDS = state ->
      state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD;
   /** One for a tall flower, though it is two blocks; none for blossoming leaves, which come with a tree. */
   static final Predicate<BlockState> FLOWERS = state ->
      state.is(BlockTags.FLOWERS) && !state.is(BlockTags.LEAVES)
         && !(state.hasProperty(DoublePlantBlock.HALF) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER);
   static final Predicate<BlockState> LIT_CAMPFIRES = CampfireBlock::isLitCampfire;

   private final BlockPos min;
   private final BlockPos max;
   private final Predicate<BlockState> kind;
   private int before;

   Standing(BlockPos village, Predicate<BlockState> kind) {
      this(village, -BELOW, kind);
   }

   /** Only what stands at least this far above the middle of the village. */
   Standing(BlockPos village, int fromHeight, Predicate<BlockState> kind) {
      this.min = village.offset(-REACH, fromHeight, -REACH);
      this.max = village.offset(REACH, ABOVE, REACH);
      this.kind = kind;
   }

   void startFrom(ServerLevel world) {
      this.before = this.count(world);
   }

   int added(ServerLevel world) {
      return Math.max(0, this.count(world) - this.before);
   }

   private int count(ServerLevel world) {
      int found = 0;
      for (int chunkX = SectionPos.blockToSectionCoord(this.min.getX()); chunkX <= SectionPos.blockToSectionCoord(this.max.getX()); chunkX++) {
         for (int chunkZ = SectionPos.blockToSectionCoord(this.min.getZ()); chunkZ <= SectionPos.blockToSectionCoord(this.max.getZ()); chunkZ++) {
            LevelChunk chunk = world.getChunkSource().getChunkNow(chunkX, chunkZ);
            if (chunk == null) continue;
            for (int index = 0; index < chunk.getSections().length; index++) {
               LevelChunkSection section = chunk.getSections()[index];
               if (section.hasOnlyAir() || !section.maybeHas(this.kind)) continue;
               found += this.countIn(section, SectionPos.of(chunk.getPos(), chunk.getSectionYFromSectionIndex(index)));
            }
         }
      }
      return found;
   }

   private int countIn(LevelChunkSection section, SectionPos at) {
      int found = 0;
      for (int x = Math.max(0, this.min.getX() - at.minBlockX()); x <= Math.min(15, this.max.getX() - at.minBlockX()); x++) {
         for (int y = Math.max(0, this.min.getY() - at.minBlockY()); y <= Math.min(15, this.max.getY() - at.minBlockY()); y++) {
            for (int z = Math.max(0, this.min.getZ() - at.minBlockZ()); z <= Math.min(15, this.max.getZ() - at.minBlockZ()); z++) {
               if (this.kind.test(section.getBlockState(x, y, z))) found++;
            }
         }
      }
      return found;
   }
}
