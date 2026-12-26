package justfatlard.village_quests.quest;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import justfatlard.village_quests.Village;
import justfatlard.village_quests.VillageQuests;
import justfatlard.village_quests.api.LessonApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Any quest, this mod's or another's, written down field by field and put back the same, without a
 * constructor run. A transient field is one a quest has no more use for once taken on, and comes back
 * null. A quest that holds what cannot be written down, or whose mod is gone, is not put back.
 */
public final class QuestSaver {
   private static final String OURS = "justfatlard.village_quests.";
   private static final Map<Class<?>, Boolean> KEPT = new ConcurrentHashMap<>();

   private QuestSaver() {}

   public static boolean keeps(VillagerQuest quest) {
      return !(quest instanceof MobEventQuest) && !quest.keptByItsMod() && KEPT.computeIfAbsent(quest.getClass(), type -> unsaveable(type).isEmpty());
   }

   public static CompoundTag write(VillagerQuest quest, HolderLookup.Provider registries) {
      CompoundTag tag = writeObject(quest, registries);
      tag.putString("quest", quest.getClass().getName());
      return tag;
   }

   /** Empty when the quest was saved by a version that kept it differently. */
   public static Optional<VillagerQuest> read(CompoundTag tag, HolderLookup.Provider registries) {
      try {
         Class<?> type = Class.forName(tag.getString("quest").orElse(""));
         if (!VillagerQuest.class.isAssignableFrom(type)) return Optional.empty();
         return Optional.of((VillagerQuest) readObject(type, tag, registries));
      } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
         org.slf4j.LoggerFactory.getLogger(QuestSaver.class).warn("A saved quest could not be put back: {}", e.toString());
         return Optional.empty();
      }
   }

   /** What a quest class holds that cannot be written down; empty for one that can be saved. */
   public static List<String> unsaveable(Class<?> type) {
      return unsaveable(type, new HashSet<>());
   }

   private static List<String> unsaveable(Class<?> type, Set<Class<?>> seen) {
      List<String> bad = new ArrayList<>();
      if (!seen.add(type)) return bad;
      for (Field field : fieldsOf(type)) {
         checkType(field.getGenericType(), type.getSimpleName() + "." + field.getName(), bad, seen);
      }
      return bad;
   }

   private static void checkType(Type type, String where, List<String> bad, Set<Class<?>> seen) {
      Class<?> raw = rawOf(type);
      if (raw == null) {
         bad.add(where);
      } else if (isCollection(raw) || raw == Map.class) {
         for (Type part : partsOf(type)) checkType(part, where, bad, seen);
      } else if (raw.isArray()) {
         checkType(raw.getComponentType(), where, bad, seen);
      } else if (isStructure(raw)) {
         bad.addAll(unsaveable(raw, seen));
      } else if (!isSimple(raw)) {
         bad.add(where + " (" + type.getTypeName() + ")");
      }
   }

   private static boolean isSimple(Class<?> raw) {
      return raw.isPrimitive() || raw.isEnum() || Number.class.isAssignableFrom(raw) || raw == Boolean.class || raw == String.class || raw == UUID.class
         || raw == BlockPos.class || raw == GlobalPos.class || raw == ResourceKey.class || raw == ItemStack.class || raw == Village.class || raw == BlockState.class || raw == LessonApi.Craft.class || registryOf(raw) != null;
   }

   private static boolean isStructure(Class<?> raw) {
      return (raw.getName().startsWith(OURS) || raw.isRecord() && !raw.getName().startsWith("java.") && !raw.getName().startsWith("net.minecraft.")) && raw != Village.class && raw != LessonApi.Craft.class && !raw.isEnum() && !raw.isInterface() && !Modifier.isAbstract(raw.getModifiers());
   }

   private static boolean isCollection(Class<?> raw) {
      return raw == List.class || raw == Set.class;
   }

   private static Registry<?> registryOf(Class<?> raw) {
      if (raw == Item.class) return BuiltInRegistries.ITEM;
      if (raw == Block.class) return BuiltInRegistries.BLOCK;
      return raw == EntityType.class ? BuiltInRegistries.ENTITY_TYPE : null;
   }

   private static Class<?> rawOf(Type type) {
      if (type instanceof Class<?> plain) return plain;
      return type instanceof ParameterizedType generic ? (Class<?>) generic.getRawType() : null;
   }

   private static Type[] partsOf(Type type) {
      if (type instanceof ParameterizedType generic) return generic.getActualTypeArguments();
      throw new IllegalStateException(type + " does not say what it holds");
   }

   private static List<Field> fieldsOf(Class<?> type) {
      List<Field> fields = new ArrayList<>();
      for (Class<?> at = type; at != null && at != Object.class && at != Record.class; at = at.getSuperclass()) {
         for (Field field : at.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())) continue;
            field.setAccessible(true);
            fields.add(field);
         }
      }
      return fields;
   }

   private static String keyOf(Field field) {
      return field.getDeclaringClass().getSimpleName() + "." + field.getName();
   }

   private static String shapeOf(List<Field> fields) {
      return fields.stream().map(field -> keyOf(field) + ":" + field.getGenericType().getTypeName()).sorted().collect(Collectors.joining(","));
   }

   private static CompoundTag writeObject(Object value, HolderLookup.Provider registries) {
      CompoundTag tag = new CompoundTag();
      List<Field> fields = fieldsOf(value.getClass());
      tag.putString("shape", shapeOf(fields));
      CompoundTag held = new CompoundTag();
      for (Field field : fields) {
         try {
            Object at = field.get(value);
            if (at != null) held.put(keyOf(field), writeValue(field.getGenericType(), at, registries));
         } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
         }
      }
      tag.put("held", held);
      return tag;
   }

   private static Object readObject(Class<?> type, CompoundTag tag, HolderLookup.Provider registries) {
      List<Field> fields = fieldsOf(type);
      if (!shapeOf(fields).equals(tag.getString("shape").orElse(""))) throw new IllegalStateException(type.getSimpleName() + " has changed since");
      CompoundTag held = tag.getCompound("held").orElseThrow();
      try {
         if (type.isRecord()) {
            RecordComponent[] parts = type.getRecordComponents();
            Class<?>[] wanted = new Class<?>[parts.length];
            Object[] values = new Object[parts.length];
            for (int i = 0; i < parts.length; i++) {
               wanted[i] = parts[i].getType();
               Tag at = held.get(type.getSimpleName() + "." + parts[i].getName());
               values[i] = at == null ? null : readValue(parts[i].getGenericType(), at, registries);
            }
            Constructor<?> made = type.getDeclaredConstructor(wanted);
            made.setAccessible(true);
            return made.newInstance(values);
         }
         Object made = sun.reflect.ReflectionFactory.getReflectionFactory()
            .newConstructorForSerialization(type, Object.class.getDeclaredConstructor()).newInstance();
         for (Field field : fields) {
            Tag at = held.get(keyOf(field));
            if (at != null) field.set(made, readValue(field.getGenericType(), at, registries));
         }
         return made;
      } catch (ReflectiveOperationException e) {
         throw new IllegalStateException(e);
      }
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static Tag writeValue(Type type, Object value, HolderLookup.Provider registries) {
      Class<?> raw = rawOf(type);
      if (raw == Map.class) {
         ListTag list = new ListTag();
         Type[] parts = partsOf(type);
         for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
            CompoundTag pair = new CompoundTag();
            pair.put("key", writeValue(parts[0], entry.getKey(), registries));
            pair.put("value", writeValue(parts[1], entry.getValue(), registries));
            list.add(pair);
         }
         return list;
      }
      if (isCollection(raw)) {
         ListTag list = new ListTag();
         for (Object at : (Collection<?>) value) list.add(boxed(partsOf(type)[0], at, registries));
         return list;
      }
      if (raw.isArray()) {
         ListTag list = new ListTag();
         for (int i = 0; i < Array.getLength(value); i++) list.add(boxed(raw.getComponentType(), Array.get(value, i), registries));
         return list;
      }
      if (value instanceof Boolean flag) return LongTag.valueOf(flag ? 1L : 0L);
      if (value instanceof Float || value instanceof Double) return DoubleTag.valueOf(((Number) value).doubleValue());
      if (value instanceof Number number) return LongTag.valueOf(number.longValue());
      if (value instanceof Enum<?> choice) return StringTag.valueOf(choice.name());
      if (value instanceof String || value instanceof UUID) return StringTag.valueOf(value.toString());
      if (value instanceof BlockPos pos) return LongTag.valueOf(pos.asLong());
      if (value instanceof GlobalPos pos) return GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).getOrThrow();
      if (value instanceof ResourceKey<?> key) return StringTag.valueOf(key.identifier().toString());
      if (value instanceof BlockState state) return BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
      if (value instanceof LessonApi.Craft craft) return StringTag.valueOf(craft.key());
      if (value instanceof Village village) return StringTag.valueOf(village.getId().toString());
      if (value instanceof ItemStack stack) return ItemStack.OPTIONAL_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
      Registry registry = registryOf(raw);
      if (registry != null) return StringTag.valueOf(registry.getKey(value).toString());
      if (isStructure(raw)) return writeObject(value, registries);
      throw new IllegalStateException("cannot write down a " + type.getTypeName());
   }

   /** One of several, which may be null where a field would just be left out. */
   private static CompoundTag boxed(Type type, Object value, HolderLookup.Provider registries) {
      CompoundTag box = new CompoundTag();
      if (value != null) box.put("at", writeValue(type, value, registries));
      return box;
   }

   private static Object unboxed(Type type, Tag tag, HolderLookup.Provider registries) {
      Tag at = ((CompoundTag) tag).get("at");
      return at == null ? null : readValue(type, at, registries);
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static Object readValue(Type type, Tag tag, HolderLookup.Provider registries) {
      Class<?> raw = rawOf(type);
      if (raw == Map.class) {
         Type[] parts = partsOf(type);
         Map<Object, Object> map = new ConcurrentHashMap<>();
         for (Tag at : (ListTag) tag) {
            CompoundTag pair = (CompoundTag) at;
            map.put(readValue(parts[0], pair.get("key"), registries), readValue(parts[1], pair.get("value"), registries));
         }
         return map;
      }
      if (isCollection(raw)) {
         Collection<Object> all = raw == Set.class ? new HashSet<>() : new ArrayList<>();
         for (Tag at : (ListTag) tag) all.add(unboxed(partsOf(type)[0], at, registries));
         return all;
      }
      if (raw.isArray()) {
         ListTag list = (ListTag) tag;
         Object array = Array.newInstance(raw.getComponentType(), list.size());
         for (int i = 0; i < list.size(); i++) Array.set(array, i, unboxed(raw.getComponentType(), list.get(i), registries));
         return array;
      }
      if (raw == boolean.class || raw == Boolean.class) return tag.asLong().orElseThrow() != 0L;
      if (raw == int.class || raw == Integer.class) return tag.asInt().orElseThrow();
      if (raw == long.class || raw == Long.class) return tag.asLong().orElseThrow();
      if (raw == float.class || raw == Float.class) return tag.asFloat().orElseThrow();
      if (raw == double.class || raw == Double.class) return tag.asDouble().orElseThrow();
      if (raw == BlockPos.class) return BlockPos.of(tag.asLong().orElseThrow());
      if (raw == GlobalPos.class) return GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
      if (raw == ItemStack.class) return ItemStack.OPTIONAL_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).getOrThrow();
      if (raw == BlockState.class) return BlockState.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
      if (isStructure(raw)) return readObject(raw, (CompoundTag) tag, registries);
      String text = tag.asString().orElseThrow();
      if (raw.isEnum()) return Enum.valueOf((Class) raw, text);
      if (raw == String.class) return text;
      if (raw == UUID.class) return UUID.fromString(text);
      if (raw == Village.class) return VillageQuests.getVillageManager().getVillageById(UUID.fromString(text));
      if (raw == LessonApi.Craft.class) return LessonApi.registered().stream().filter(craft -> craft.key().equals(text)).findFirst().orElseThrow();
      if (raw == ResourceKey.class) return ResourceKey.create(Registries.DIMENSION, Identifier.parse(text));
      Registry<?> registry = registryOf(raw);
      if (registry != null) return registry.getOptional(Identifier.parse(text)).orElseThrow();
      throw new IllegalStateException("cannot read back a " + type.getTypeName());
   }
}
