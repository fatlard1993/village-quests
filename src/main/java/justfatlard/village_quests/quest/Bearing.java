package justfatlard.village_quests.quest;

import net.minecraft.core.BlockPos;

/** Which way one place lies from another, and roughly how far, in the words a villager would use. */
record Bearing(String way, int blocks) {
   private static final String[] WAYS = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};

   static Bearing from(BlockPos here, BlockPos there) {
      int dx = there.getX() - here.getX();
      int dz = there.getZ() - here.getZ();
      double eighths = Math.atan2(-dx, dz) / (Math.PI / 4);
      double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
      int step = distance < 100 ? 10 : 50;
      return new Bearing(WAYS[Math.floorMod((int) Math.round(eighths), 8)], (int) Math.max(step, Math.round(distance / step) * step));
   }

   static boolean within(BlockPos here, BlockPos there, int blocks) {
      double dx = there.getX() - here.getX();
      double dz = there.getZ() - here.getZ();
      return dx * dx + dz * dz <= (double) blocks * blocks;
   }

   /** "about 300 blocks north-east" */
   @Override
   public String toString() {
      return "about " + this.blocks + " blocks " + this.way;
   }
}
