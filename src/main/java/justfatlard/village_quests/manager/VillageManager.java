package justfatlard.village_quests.manager;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.api.Vessels;
import justfatlard.village_quests.util.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VillageManager {
   private static final Logger LOGGER = LoggerFactory.getLogger("VillageQuests");
   private static final String STORAGE_KEY = "village_quests_villages";
   private static final int VILLAGE_SEARCH_RADIUS = 256;
   private static final int BED_CLUSTER_GRID_SIZE = 500;
   private final Map<UUID, Village> villages = new HashMap<>();
   private record PositionKey(ResourceKey<Level> dimension, long packed) {}
   private record CachedPositions(List<BlockPos> positions, long at) {}
   private static final long POSITION_CACHE_TTL_TICKS = 100L;
   private final Map<PositionKey, CachedPositions> bellCache = new HashMap<>();
   private static final long BED_CACHE_DURATION_TICKS = 6000L;
   private static final int BED_REGION_SHIFT = 2;
   private static final int BED_SEARCH_HEIGHT = 16;
   private final Map<PositionKey, CachedPositions> bedClusterCache = new HashMap<>();
   /** Villages whose centre moved while it was unloaded, still to be measured against the new one. */
   private final Set<UUID> movedUnmeasured = new HashSet<>();
   private static final SavedDataType<VillageManager.VillageData> VILLAGE_STATE_TYPE = new SavedDataType<>(
      Identifier.parse(STORAGE_KEY), VillageManager.VillageData::new, VillageManager.VillageData.CODEC, DataFixTypes.LEVEL
   );
   private static final String[] PLAINS_VILLAGE_NAMES = new String[]{
      "Millhaven",
      "Oxbow",
      "Briarfield",
      "Thornbury",
      "Willowmere",
      "Ashford",
      "Barley End",
      "Copperhill",
      "Dunmore",
      "Elm Crossing",
      "Ferndale",
      "Greystone",
      "Hartwell",
      "Ivy Bridge",
      "Kettle Green",
      "Larkspur",
      "Mossy Bank",
      "Netherfield",
      "Old Crossing",
      "Ploughshare",
      "Quiet Hollow",
      "Rowan's Edge",
      "Stillwater",
      "Turnpike",
      "Underhill",
      "Wren's Perch",
      "Yew Hollow",
      "Aldham",
      "Bramley",
      "Crickhollow",
      "Denton",
      "Farrow",
      "Goose Green",
      "Henley",
      "Inkford",
      "Jericho",
      "Kingswell",
      "Linton",
      "Middlemarch",
      "Norbury",
      "Oakhurst",
      "Paddock End",
      "Ringstead",
      "Sutton",
      "Thatcham",
      "Upton",
      "Vicarage Green",
      "Whitstable",
      "Yarrow",
      "Alder Reach",
      "Barton",
      "Chalk Hill",
      "Danesfield",
      "Epping",
      "Foxley",
      "Glebe End",
      "Hayward",
      "Iver",
      "Jessop's Mill",
      "Kempston",
      "Langley",
      "Marsham",
      "Newburgh",
      "Otley",
      "Pickwick",
      "Radcliffe",
      "Shenfield",
      "Tilbury",
      "Wadham",
      "Yeovil",
      "Appleby",
      "Beckford",
      "Compton",
      "Drayton",
      "Evenley",
      "Fulbrook",
      "Grantham",
      "Harrow",
      "Idbury",
      "Kennet"
   };
   private static final String[] DESERT_VILLAGE_NAMES = new String[]{
      "Al-Wahat",
      "Qasr al-Tin",
      "Safir",
      "Dur al-Shams",
      "Thul Qarnayn",
      "Zarqa",
      "Bir Layla",
      "Khandaq",
      "Madinat al-Rimal",
      "Nakhla",
      "Qanat",
      "Sulwan",
      "Wadi Nur",
      "Ain Dhahab",
      "Burj al-Hilal",
      "Darb al-Malik",
      "Fajr",
      "Ghurub",
      "Hamra",
      "Jisr al-Qamar",
      "Khuld",
      "Layl",
      "Mashriq",
      "Najma",
      "Qibla",
      "Rawda",
      "Sarab",
      "Turab",
      "Uyun",
      "Wardiya",
      "Asala",
      "Badr",
      "Dukhan",
      "Falaj",
      "Ghadeer",
      "Hisn",
      "Jabal Nur",
      "Karama",
      "Lutfiya",
      "Munira",
      "Naseem",
      "Qalaat",
      "Rumaylah",
      "Safa",
      "Tayyiba",
      "Umm al-Dhiyab",
      "Waha",
      "Yaqut",
      "Zahira",
      "Ain Samra",
      "Basata",
      "Diyar",
      "Fadila",
      "Ghayda",
      "Hilwa",
      "Jawhar",
      "Khalwa",
      "Lujain",
      "Marjana",
      "Nuha",
      "Qasr Abiad",
      "Rihana",
      "Samha",
      "Thamara",
      "Warsha",
      "Yamama",
      "Zuhra",
      "Ard al-Tawba",
      "Buhayra",
      "Dahliz",
      "Fursa",
      "Ghina",
      "Husn",
      "Izdihar",
      "Kanz"
   };
   private static final String[] TAIGA_VILLAGE_NAMES = new String[]{
      "Frostheim",
      "Birkholt",
      "Snøfjell",
      "Ulvskog",
      "Granhavn",
      "Ismark",
      "Kveldro",
      "Nordvakt",
      "Steinbru",
      "Vinterdal",
      "Askeby",
      "Bjørkstad",
      "Drivholt",
      "Eldmark",
      "Fjellby",
      "Granheim",
      "Havnstad",
      "Iskald",
      "Jernvik",
      "Koldhavn",
      "Lindmark",
      "Mjødby",
      "Nattheim",
      "Ormstad",
      "Plogmark",
      "Rimfrost",
      "Skogheim",
      "Trollvik",
      "Urnheim",
      "Vargstad",
      "Asholt",
      "Brevik",
      "Dalheim",
      "Eikholt",
      "Furuly",
      "Gråberg",
      "Haugstad",
      "Ildholt",
      "Jokul",
      "Krossvik",
      "Ljosheim",
      "Myrholt",
      "Nesvik",
      "Ospheim",
      "Pilegard",
      "Ravnheim",
      "Solvang",
      "Tjørnstad",
      "Ulfheim",
      "Vindstad",
      "Alvheim",
      "Birkeli",
      "Djupvik",
      "Eidsvoll",
      "Fjelldal",
      "Grindheim",
      "Holmstad",
      "Isberg",
      "Jarnstad",
      "Kveldsro",
      "Lysheim",
      "Moberg",
      "Nordheim",
      "Odinsholt",
      "Pinetop",
      "Raudheim",
      "Skistad",
      "Torheim",
      "Urdal",
      "Vinterby",
      "Akerheim",
      "Blåfjell",
      "Dagheim",
      "Erikstad",
      "Fimbul"
   };
   private static final String[] JUNGLE_VILLAGE_NAMES = new String[]{
      "Río Verde",
      "Cielo Bajo",
      "La Ceiba",
      "Piedra Alta",
      "Aguas Claras",
      "Buen Paso",
      "Camino Real",
      "Dos Ríos",
      "El Refugio",
      "Flor de Selva",
      "Guayacán",
      "Hoja Verde",
      "Iguazú",
      "Jadeíta",
      "La Cumbre",
      "Mariposa",
      "Neblina",
      "Orchidea",
      "Palma Sola",
      "Quetzal",
      "Raíz Vieja",
      "Santa Loma",
      "Tierra Firme",
      "Uva Silvestre",
      "Verdecampo",
      "Aldea Bonita",
      "Brisa",
      "Cascabel",
      "Dulce Nombre",
      "Esperanza",
      "Flor Alta",
      "Guanábana",
      "Herencia",
      "Indigo",
      "Jaguar",
      "Kopak",
      "Lirio",
      "Monte Claro",
      "Nido",
      "Oropéndola",
      "Plumeria",
      "Quebrada",
      "Remanso",
      "Sombra",
      "Tucán",
      "Última Vuelta",
      "Vainilla",
      "Ximbal",
      "Yuca Vieja",
      "Zapote",
      "Agua Dulce",
      "Bahía Escondida",
      "Cedrón",
      "El Amanecer",
      "Fuente Clara",
      "Guarida",
      "Hamaca",
      "Isleta",
      "Jícara",
      "La Quietud",
      "Manantial",
      "Nogal",
      "Ojoche",
      "Peñascal",
      "Rosario",
      "Sabaneta",
      "Tamarindo",
      "Uvita",
      "Vega Llana",
      "Yarumo",
      "Arrayán",
      "Bocana",
      "Colibrí",
      "Damasco",
      "El Sosiego"
   };
   private static final String[] SAVANNA_VILLAGE_NAMES = new String[]{
      "Baobab",
      "Kijani",
      "Mwanga",
      "Serengeti's Edge",
      "Ufukoni",
      "Amani",
      "Boma",
      "Changala",
      "Duma",
      "Enzi",
      "Furaha",
      "Giza",
      "Harambee",
      "Imara",
      "Jambo",
      "Kasuku",
      "Lulu",
      "Malaika",
      "Ndoto",
      "Oloololo",
      "Pumzika",
      "Rafiki",
      "Salama",
      "Tembo",
      "Ujamaa",
      "Vumbi",
      "Wakati",
      "Zawadi",
      "Asante",
      "Baridi",
      "Cheza",
      "Dhahabu",
      "Elimu",
      "Fahari",
      "Gwiji",
      "Hodari",
      "Ishara",
      "Jasiri",
      "Karibu",
      "Limbika",
      "Mapema",
      "Nuru",
      "Omba",
      "Pahali",
      "Radi",
      "Simama",
      "Tafiti",
      "Uhuru",
      "Vizuri",
      "Wema",
      "Zindua",
      "Amkeni",
      "Busara",
      "Chambuzi",
      "Daraja",
      "Eneo",
      "Faraja",
      "Gunia",
      "Hazina",
      "Ikulu",
      "Jembe",
      "Kijiji",
      "Lango",
      "Mahali",
      "Neema",
      "Ondoka",
      "Pambana",
      "Ridhaa",
      "Sifa",
      "Tulia",
      "Umoja",
      "Vyema",
      "Wingu",
      "Yashira",
      "Zuia"
   };
   private static final String[] SWAMP_VILLAGE_NAMES = new String[]{
      "Blackwater",
      "Cypress Bend",
      "Drowned Elm",
      "Eudora's Landing",
      "Fog Bottom",
      "Gator Creek",
      "Heron's Rest",
      "Ibis Hollow",
      "Jug Handle",
      "Kettle Marsh",
      "Livery",
      "Mudlark",
      "Nightshade",
      "Old Palmetto",
      "Picaroon",
      "Quagmire",
      "Root's End",
      "Siltweed",
      "Tupelo",
      "Undertow",
      "Voodoo Bayou",
      "Wisteria",
      "Yazoo",
      "Zephyr Landing",
      "Alligator Bend",
      "Bogwater",
      "Crawdad",
      "Driftwood",
      "Egret Point",
      "Fiddler's Reach",
      "Greenmoss",
      "Hammock",
      "Iron Lily",
      "Jasmine Row",
      "Kudzu",
      "Lonesome Pine",
      "Magnolia Bend",
      "Nutria",
      "Okra Hollow",
      "Panther Slough",
      "Resurrection Fern",
      "Sassafras",
      "Tidewater",
      "Umbra",
      "Venus Landing",
      "Whiskey Bend",
      "Cattail",
      "Sawgrass",
      "Copperhead",
      "Sulfur Springs",
      "Bald Cypress",
      "Canebrake",
      "Deepwater",
      "Elbow Bayou",
      "Foxfire",
      "Gallberry",
      "Haw Creek",
      "Indigo Marsh",
      "Juniper Flat",
      "Kingfisher",
      "Lily Pad",
      "Moss Point",
      "Needlerush",
      "Otter Slide",
      "Palmetto Row",
      "Rusty Nail",
      "Spanish Moss",
      "Tallow",
      "Muscadine",
      "Wiregrass",
      "Armadillo Bend",
      "Bulrush",
      "Crawfish Hole",
      "Duck Blind",
      "Frogmore"
   };
   private static final String[] DEFAULT_VILLAGE_NAMES = new String[]{
      "Crossroads",
      "Milltown",
      "Bridgewater",
      "Stonehaven",
      "Fairfield",
      "Clearwater",
      "Shelter",
      "Lantern Hill",
      "Waypoint",
      "Halfway",
      "Marker's Rest",
      "Borderland",
      "Dusty Road",
      "Evenfall",
      "Far Reach",
      "Gatehouse",
      "Hearthstone",
      "Ironwell",
      "Junction",
      "Keystone",
      "Lamplight",
      "Merestone",
      "Nightfall",
      "Outskirt",
      "Prospect",
      "Quarry Hill",
      "Redoubt",
      "Sentry",
      "Trailhead",
      "Unity",
      "Vanguard",
      "Watchtower",
      "Yonder",
      "Anchorage",
      "Beacon",
      "Cairn",
      "Daybreak",
      "Ember",
      "Forge",
      "Granite",
      "Holdfast",
      "Ironside",
      "Kindling",
      "Lodestone",
      "Midway",
      "Newstead",
      "Overlook",
      "Pilgrim's Rest",
      "Remnant",
      "Sandal",
      "Threshold",
      "Upland",
      "Venture",
      "Windbreak",
      "Cornerstone",
      "Arbor",
      "Brickyard",
      "Coppice",
      "Dell",
      "Esker",
      "Foothill",
      "Gulch",
      "Hamlet",
      "Inlet",
      "Jetty",
      "Knoll",
      "Lea",
      "Moorside",
      "Narrows",
      "Orchard",
      "Pasture",
      "Ridge",
      "Spinney",
      "Terrace",
      "Weald"
   };

   private VillageManager.VillageData getVillageData(ServerLevel world) {
      SavedDataStorage manager = world.getDataStorage();
      return (VillageManager.VillageData)manager.computeIfAbsent(VILLAGE_STATE_TYPE);
   }

   public Village findNearestVillage(ServerLevel world, BlockPos pos) {
      BlockPos nearestBell = this.findNearestBell(world, pos);
      if (nearestBell != null) {
         Village village = this.resolveOrCreateVillage(world, nearestBell);
         return village;
      } else {
         BlockPos nearestBedCluster = this.findNearestBedCluster(world, pos);
         return nearestBedCluster != null ? this.resolveOrCreateVillage(world, nearestBedCluster) : null;
      }
   }

   private Village resolveOrCreateVillage(ServerLevel world, BlockPos detectedCenter) {
      Village existing = this.villageForBell(world, detectedCenter);
      if (existing != null) {
         boolean moved = !existing.getCenter().equals(detectedCenter);
         if (moved) {
            existing.updateCenter(detectedCenter);
            this.movedUnmeasured.add(existing.getId());
         }

         // Re-measure when the centre moves (the extent it was measured against
         // moved with it) and when it has never been measured at all, which is
         // every village saved before villages had a size.
         boolean resized = false;
         if ((this.movedUnmeasured.contains(existing.getId()) || existing.needsSizing()) && Land.here(world, existing.getCenter())) {
            this.movedUnmeasured.remove(existing.getId());
            resized = this.sizeToBuildings(world, existing);
         }

         boolean renamed = this.askVessel(world, existing);
         if (moved || resized || renamed) {
            VillageManager.VillageData data = this.getVillageData(world);
            data.syncFromRegistry(this.villages.values());
            data.setDirty();
         }

         existing.setLastSeen(world.getGameTime());
         return existing;
      } else {
         VillageManager.VillageData data = this.getVillageData(world);
         String name = data.getVillageName(detectedCenter);
         if (name == null) {
            Holder<Biome> biomeEntry = world.getBiome(detectedCenter);
            Identifier biomeId = biomeEntry.unwrapKey().map(key -> key.identifier()).orElse(null);
            name = this.generateVillageName(biomeId);
         }

         Holder<Biome> biomeForClassify = world.getBiome(detectedCenter);
         Identifier biomeIdForClassify = biomeForClassify.unwrapKey().map(key -> key.identifier()).orElse(null);
         String biomeType = Village.classifyBiome(biomeIdForClassify);
         Village village = Village.discover(detectedCenter, name, biomeType);
         this.sizeToBuildings(world, village);
         this.askVessel(world, village);
         village.setLastSeen(world.getGameTime());
         this.villages.put(village.getId(), village);
         data.syncFromRegistry(this.villages.values());
         data.setDirty();
         return village;
      }
   }

   /**
    * Whether this village is a ship another mod sailed in, asked once its bell's chunk is loaded.
    * A ship goes by its own name, and keeps it in the save so the name outlives an unloaded ship.
    *
    * @return true if the village's name changed and the caller should persist
    */
   private boolean askVessel(ServerLevel world, Village village) {
      if (village.vesselAsked() || !Land.here(world, village.getCenter())) {
         return false;
      }

      Vessels.Vessel vessel = Vessels.at(world, village.getCenter());
      village.setVessel(vessel);
      if (vessel == null || vessel.name().equals(village.getName())) {
         return false;
      }

      village.setName(vessel.name());
      return true;
   }

   public Village getVillageById(UUID id) {
      return this.villages.get(id);
   }

   /**
    * Size a village to the structure it grew from, so its reach covers its
    * buildings instead of a fixed distance from its bell.
    *
    * <p>The village structure's bounding box is the right measure because
    * anything attached after jigsaw assembly is inside it: village-castles adds
    * its castle and grounds as pieces of the same start, and the pieces builder
    * recomputes the box from the live piece list, so an attached castle is
    * already accounted for by the time this reads it.
    *
    * <p>A village with no structure behind it (hand-built, or one whose centre
    * drifted off the structure) is measured at the {@link Village#MIN_RADIUS}
    * floor, once, rather than shrinking to nothing or being asked again on
    * every lookup.
    *
    * <p>Measured only while the centre's chunk is loaded: the structure lookup
    * would otherwise load it on the spot. A village left unmeasured, or whose
    * centre moved, is measured the next time it is resolved with its centre loaded.
    *
    * @return true if the radius changed and the caller should persist
    */
   private boolean sizeToBuildings(ServerLevel world, Village village) {
      if (!Land.here(world, village.getCenter())) {
         return false;
      }

      StructureStart start = world.structureManager()
         .getStructureWithPieceAt(village.getCenter(), StructureTags.VILLAGE);
      if (start == null) {
         return village.growRadiusTo(Village.MIN_RADIUS);
      }

      BoundingBox box = start.getBoundingBox();
      BlockPos center = village.getCenter();
      int reach = Math.max(
         Math.max(center.getX() - box.minX(), box.maxX() - center.getX()),
         Math.max(center.getZ() - box.minZ(), box.maxZ() - center.getZ()));

      return village.growRadiusTo(reach);
   }

   /**
    * The village a bell belongs to: the one centred on it, or else one near enough to have moved its
    * bell here. A ship's bell never joins a village on land, nor a land bell a ship: a tradeship anchored
    * off a coastal village would otherwise drag the village's centre onto its deck and its name with it.
    */
   private Village villageForBell(ServerLevel world, BlockPos bell) {
      for (Village village : this.villages.values()) {
         if (village.getCenter().equals(bell)) {
            return village;
         }
      }

      Boolean shipsBell = null;
      for (Village village : this.villages.values()) {
         if (!village.isNearby(bell)) continue;
         if (shipsBell == null) {
            shipsBell = Land.here(world, bell) && Vessels.at(world, bell) != null;
         }
         if (shipsBell == village.isVessel()) {
            return village;
         }
      }

      return null;
   }

   public Village getVillageAtPosition(BlockPos center) {
      for (Village village : this.villages.values()) {
         if (village.isNearby(center)) {
            return village;
         }
      }

      return null;
   }

   /** {@link #getVillageAtPosition} before anything else has had the saved villages read in. */
   public Village getVillageAtPosition(ServerLevel world, BlockPos center) {
      this.ensureRegistryLoaded(world);
      return this.getVillageAtPosition(center);
   }

   private void ensureRegistryLoaded(ServerLevel world) {
      if (this.villages.isEmpty()) {
         VillageManager.VillageData data = this.getVillageData(world);

         for (Village village : data.getLoadedVillages()) {
            this.villages.put(village.getId(), village);
         }
      }
   }

   private BlockPos findNearestBell(ServerLevel world, BlockPos pos) {
      this.ensureRegistryLoaded(world);

      List<BlockPos> bells = this.bellsAround(world, pos);
      BlockPos nearest = null;
      double nearestDistSqr = Double.MAX_VALUE;
      for (BlockPos bell : bells) {
         if (!bell.closerThan(pos, 128.0)) continue;
         double distSqr = bell.distSqr(pos);
         if (distSqr < nearestDistSqr) {
            nearestDistSqr = distSqr;
            nearest = bell;
         }
      }
      return nearest;
   }

   /**
    * Every bell that could be the nearest to anywhere in {@code pos}'s chunk,
    * remembered per chunk for {@link #POSITION_CACHE_TTL_TICKS}.
    *
    * <p>The village lookup is asked from about ninety places, most of them every
    * few seconds and several per player, and the POI scan behind it walks a
    * 128-block square that can wait on disk. Asking once per chunk and answering
    * each position from the list gives every caller the answer they would have
    * got, at most a few seconds old.
    */
   private List<BlockPos> bellsAround(ServerLevel world, BlockPos pos) {
      long now = world.getGameTime();
      PositionKey key = new PositionKey(world.dimension(), ChunkPos.pack(pos));
      CachedPositions cached = this.bellCache.get(key);
      if (cached != null && now - cached.at() < POSITION_CACHE_TTL_TICKS) {
         return cached.positions();
      }

      List<BlockPos> bells;
      try {
         ChunkPos chunk = ChunkPos.containing(pos);
         BlockPos chunkMiddle = new BlockPos(chunk.getMiddleBlockX(), pos.getY(), chunk.getMiddleBlockZ());
         // Reaches 128 blocks past every column of the chunk, not just its middle.
         bells = world.getPoiManager()
            .getInSquare(entry -> entry.is(PoiTypes.MEETING), chunkMiddle, 128 + 16, Occupancy.ANY)
            .map(PoiRecord::getPos)
            .toList();
      } catch (Exception var4) {
         LOGGER.warn("Failed to find bell POI: {}", var4.getMessage());
         bells = List.of();
      }

      remember(this.bellCache, key, new CachedPositions(bells, now), POSITION_CACHE_TTL_TICKS);
      return bells;
   }

   private BlockPos findNearestBedCluster(ServerLevel world, BlockPos pos) {
      List<BlockPos> clusters = this.getCachedBedClusters(world, pos);
      BlockPos nearest = null;
      double nearestDistSqr = Double.MAX_VALUE;
      for (BlockPos cluster : clusters) {
         if (Math.abs(cluster.getY() - pos.getY()) > BED_SEARCH_HEIGHT || !cluster.closerThan(pos, 256.0)) continue;
         double distSqr = cluster.distSqr(pos);
         if (distSqr < nearestDistSqr) {
            nearestDistSqr = distSqr;
            nearest = cluster;
         }
      }
      return nearest;
   }

   /**
    * Groups of three or more beds near {@code searchCenter}, for a village with
    * no bell. Read from the home POIs every bed registers, in loaded chunks only,
    * and remembered per region four chunks a side, so each part of the world is
    * asked about on its own.
    */
   private List<BlockPos> getCachedBedClusters(ServerLevel world, BlockPos searchCenter) {
      long now = world.getGameTime();
      int regionX = (searchCenter.getX() >> 4) >> BED_REGION_SHIFT;
      int regionZ = (searchCenter.getZ() >> 4) >> BED_REGION_SHIFT;
      PositionKey key = new PositionKey(world.dimension(), ChunkPos.pack(regionX, regionZ));
      CachedPositions cached = this.bedClusterCache.get(key);
      if (cached != null && now - cached.at() < BED_CACHE_DURATION_TICKS) {
         return cached.positions();
      }

      // Covers 256 blocks past every corner of the region.
      int reachChunks = 256 / 16 + 1;
      int minChunkX = (regionX << BED_REGION_SHIFT) - reachChunks;
      int maxChunkX = ((regionX + 1) << BED_REGION_SHIFT) - 1 + reachChunks;
      int minChunkZ = (regionZ << BED_REGION_SHIFT) - reachChunks;
      int maxChunkZ = ((regionZ + 1) << BED_REGION_SHIFT) - 1 + reachChunks;

      Map<BlockPos, Integer> bedClusters = new HashMap<>();
      PoiManager pois = world.getPoiManager();
      for (int cx = minChunkX; cx <= maxChunkX; cx++) {
         for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
            // Unloaded chunks are skipped: asking about one reads its POIs from disk.
            if (world.getChunkSource().getChunkNow(cx, cz) == null) continue;
            pois.getInChunk(entry -> entry.is(PoiTypes.HOME), new ChunkPos(cx, cz), Occupancy.ANY).forEach(record -> {
               BlockPos bed = record.getPos();
               BlockPos clusterCenter = new BlockPos(bed.getX() / BED_CLUSTER_GRID_SIZE * BED_CLUSTER_GRID_SIZE, bed.getY(),
                  bed.getZ() / BED_CLUSTER_GRID_SIZE * BED_CLUSTER_GRID_SIZE);
               bedClusters.merge(clusterCenter, 1, Integer::sum);
            });
         }
      }

      List<BlockPos> result = bedClusters.entrySet().stream().filter(e -> e.getValue() >= 3).map(Entry::getKey).toList();
      remember(this.bedClusterCache, key, new CachedPositions(result, now), BED_CACHE_DURATION_TICKS);
      return result;
   }

   /** Store an answer, dropping expired ones now and then so the map holds only recent places. */
   private static void remember(Map<PositionKey, CachedPositions> cache, PositionKey key, CachedPositions value, long ttl) {
      cache.put(key, value);
      if (cache.size() > 256) {
         long now = value.at();
         cache.values().removeIf(v -> now - v.at() >= ttl);
      }
   }

   public String getVillageName(ServerLevel world, BlockPos villageCenter) {
      if (villageCenter == null) {
         return null;
      } else {
         Village village = this.getVillageAtPosition(villageCenter);
         if (village != null) {
            return village.getName();
         } else {
            VillageManager.VillageData data = this.getVillageData(world);
            String existingName = data.getVillageName(villageCenter);
            if (existingName != null) {
               return existingName;
            } else {
               Holder<Biome> biomeEntry = world.getBiome(villageCenter);
               Identifier biomeId = biomeEntry.unwrapKey().map(key -> key.identifier()).orElse(null);
               String newName = this.generateVillageName(biomeId);
               data.setVillageName(villageCenter, newName);
               data.setDirty();
               return newName;
            }
         }
      }
   }

   private String generateVillageName(Identifier biomeId) {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      String[] pool = this.getVillageNamePool(biomeId);
      Set<String> taken = new HashSet<>();

      for (Village v : this.villages.values()) {
         taken.add(v.getName());
      }

      List<String> shuffled = new ArrayList<>(Arrays.asList(pool));
      Collections.shuffle(shuffled, (Random)random);

      for (String candidate : shuffled) {
         if (!taken.contains(candidate)) {
            return candidate;
         }
      }

      String base = pool[random.nextInt(pool.length)];
      String[] qualifiers = new String[]{"Upper", "Lower", "East", "West", "North", "South", "Old", "New"};

      for (String q : qualifiers) {
         String qualified = q + " " + base;
         if (!taken.contains(qualified)) {
            return qualified;
         }
      }

      return base;
   }

   private String[] getVillageNamePool(Identifier biomeId) {
      if (biomeId == null) {
         return DEFAULT_VILLAGE_NAMES;
      } else {
         String path = biomeId.getPath();
         if (path.contains("desert")) {
            return DESERT_VILLAGE_NAMES;
         } else if (path.contains("taiga") || path.contains("snowy") || path.contains("ice") || path.contains("frozen")) {
            return TAIGA_VILLAGE_NAMES;
         } else if (path.contains("jungle") || path.contains("bamboo")) {
            return JUNGLE_VILLAGE_NAMES;
         } else if (path.contains("savanna")) {
            return SAVANNA_VILLAGE_NAMES;
         } else if (path.contains("swamp") || path.contains("mangrove")) {
            return SWAMP_VILLAGE_NAMES;
         } else {
            return !path.contains("plains") && !path.contains("meadow") && !path.contains("forest") && !path.contains("birch") && !path.contains("cherry")
               ? DEFAULT_VILLAGE_NAMES
               : PLAINS_VILLAGE_NAMES;
         }
      }
   }

   public void onServerStopping() {
      this.villages.clear();
      this.bellCache.clear();
      this.bedClusterCache.clear();
      this.movedUnmeasured.clear();
   }

   public Collection<Village> getAllVillages() {
      return Collections.unmodifiableCollection(this.villages.values());
   }

   static class VillageData extends SavedData {
      public static final Codec<VillageManager.VillageData> CODEC = Codec.PASSTHROUGH.xmap(dynamic -> {
         CompoundTag nbt = (CompoundTag)dynamic.convert(NbtOps.INSTANCE).getValue();
         return fromNbt(nbt);
      }, data -> {
         CompoundTag nbt = new CompoundTag();
         data.writeNbt(nbt, null);
         return new Dynamic(NbtOps.INSTANCE, nbt);
      });
      private final Map<BlockPos, String> villageNames = new HashMap<>();
      private final List<Village> loadedVillages = new ArrayList<>();

      public VillageData() {
      }

      public String getVillageName(BlockPos villageCenter) {
         return this.villageNames.get(villageCenter);
      }

      public void setVillageName(BlockPos villageCenter, String name) {
         this.villageNames.put(villageCenter, name);
      }

      public List<Village> getLoadedVillages() {
         return this.loadedVillages;
      }

      public void syncFromRegistry(Collection<Village> registryVillages) {
         this.loadedVillages.clear();
         this.loadedVillages.addAll(registryVillages);
         this.villageNames.clear();

         for (Village v : registryVillages) {
            this.villageNames.put(v.getCenter(), v.getName());
         }
      }

      public CompoundTag writeNbt(CompoundTag nbt, Provider lookup) {
         ListTag villageList = new ListTag();

         for (Entry<BlockPos, String> entry : this.villageNames.entrySet()) {
            CompoundTag villageNbt = new CompoundTag();
            BlockPos pos = entry.getKey();
            villageNbt.putInt("X", pos.getX());
            villageNbt.putInt("Y", pos.getY());
            villageNbt.putInt("Z", pos.getZ());
            villageNbt.putString("Name", entry.getValue());
            villageList.add(villageNbt);
         }

         nbt.put("Villages", villageList);
         ListTag registryList = new ListTag();

         for (Village village : this.loadedVillages) {
            CompoundTag vNbt = new CompoundTag();
            vNbt.putLong("UUIDMost", village.getId().getMostSignificantBits());
            vNbt.putLong("UUIDLeast", village.getId().getLeastSignificantBits());
            vNbt.putInt("X", village.getCenter().getX());
            vNbt.putInt("Y", village.getCenter().getY());
            vNbt.putInt("Z", village.getCenter().getZ());
            vNbt.putString("Name", village.getName());
            vNbt.putString("BiomeType", village.getBiomeType());
            vNbt.putLong("LastSeen", village.getLastSeen());
            vNbt.putInt("ConsecutiveEmptyDays", village.getConsecutiveEmptyDays());
            vNbt.putBoolean("Depopulated", village.isDepopulated());
            vNbt.putInt("Radius", village.getRadius());
            registryList.add(vNbt);
         }

         nbt.put("VillageRegistry", registryList);
         return nbt;
      }

      public static VillageManager.VillageData fromNbt(CompoundTag nbt) {
         VillageManager.VillageData data = new VillageManager.VillageData();
         ListTag villageList = nbt.getList("Villages").orElse(new ListTag());

         for (int i = 0; i < villageList.size(); i++) {
            CompoundTag villageNbt = villageList.getCompound(i).orElse(new CompoundTag());
            BlockPos pos = new BlockPos(villageNbt.getIntOr("X", 0), villageNbt.getIntOr("Y", 0), villageNbt.getIntOr("Z", 0));
            String name = villageNbt.getStringOr("Name", "");
            if (!name.isEmpty()) {
               data.setVillageName(pos, name);
            }
         }

         ListTag registryList = nbt.getList("VillageRegistry").orElse(new ListTag());
         if (!registryList.isEmpty()) {
            for (int ix = 0; ix < registryList.size(); ix++) {
               CompoundTag vNbt = registryList.getCompound(ix).orElse(new CompoundTag());
               long uuidMost = vNbt.getLongOr("UUIDMost", 0L);
               long uuidLeast = vNbt.getLongOr("UUIDLeast", 0L);
               UUID id = new UUID(uuidMost, uuidLeast);
               BlockPos center = new BlockPos(vNbt.getIntOr("X", 0), vNbt.getIntOr("Y", 0), vNbt.getIntOr("Z", 0));
               String name = vNbt.getStringOr("Name", "Unknown Village");
               long lastSeen = vNbt.getLongOr("LastSeen", 0L);
               Village village = new Village(id, center, name);
               village.setBiomeType(vNbt.getStringOr("BiomeType", "plains"));
               village.setLastSeen(lastSeen);
               village.setConsecutiveEmptyDays(vNbt.getIntOr("ConsecutiveEmptyDays", 0));
               village.setDepopulated(vNbt.getBooleanOr("Depopulated", false));
               // 0 for anything saved before villages were sized; resolveOrCreateVillage
               // measures those the next time the player is near one.
               village.setRadius(vNbt.getIntOr("Radius", 0));
               data.loadedVillages.add(village);
            }
         } else if (!data.villageNames.isEmpty()) {
            for (Entry<BlockPos, String> entry : data.villageNames.entrySet()) {
               Village village = Village.discover(entry.getKey(), entry.getValue());
               data.loadedVillages.add(village);
            }
         }

         return data;
      }
   }
}
