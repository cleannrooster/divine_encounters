package com.cleannrooster.divineencounters.worldgen;

import com.cleannrooster.divineencounters.encounter.vessel.DivineVessels;
import com.cleannrooster.divineencounters.encounter.vessel.VesselSummon;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/// Standalone verification of the worldgen route to both bosses, run from the `worldgenCheck`
/// Gradle task.
///
/// Everything this checks fails *silently*. Worldgen JSON is a chain of ids — a structure set names a
/// structure, which names a template pool, which names one or more `.nbt` files — and a single broken
/// link anywhere along it produces no error and no structure. "I flew around for an hour and never
/// found one" is not a diagnosis, so the links are asserted here instead.
///
/// The template checks are the interesting half. Both structures have a specific brief — the arena is
/// a terracotta pedestal cased in granite with glazed streaks converging on a vessel; a dead tree is a
/// continuous trunk with a vessel on it low enough to break by hand — and both are editable in game
/// with a structure block, which is a feature worth keeping. So those properties are re-checked
/// against the *shipped files* rather than trusted from the generators that wrote them.
public final class WorldgenCheck {
    private static final String DATA = "/data/divine_encounters/";
    private static final String ASSETS = "/assets/divine_encounters/";
    private static final String LANG = ASSETS + "lang/en_us.json";

    private static final String TERRACOTTA = "minecraft:terracotta";
    private static final String GRANITE = "minecraft:polished_granite";
    private static final String STREAK = "minecraft:yellow_glazed_terracotta";
    private static final String GROUND = "minecraft:coarse_dirt";

    /// The band a Vessel of Malice has to sit in: high enough to be up the tree, low enough to break
    /// from the ground by hand. Mirrors the same constants in `tools/gen_dead_trees.py`.
    private static final int MIN_TREE_VESSEL_Y = 3;
    private static final int MAX_TREE_VESSEL_Y = 6;

    private static int failures;

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        checkShapesAgainstVanilla();
        checkStructure("war_arenas", DivineWorldgen.WAR_ARENA, true, 64);
        checkStructure("dead_trees", DivineWorldgen.DEAD_TREE, false, 0);
        checkBiomeTag("war_arena_sites");
        checkBiomeTag("dead_tree_sites");
        checkVessels();
        checkArenaTemplate();
        checkDeadTreeTemplates();

        System.out.println(failures == 0 ? "ALL WORLDGEN CHECKS PASSED"
                : failures + " CHECK(S) FAILED");
        if (failures > 0) {
            System.exit(1);
        }
    }

    // --- shapes ----------------------------------------------------------------------------------

    /// Compare each of our worldgen files against the equivalent vanilla file, field for field.
    ///
    /// Worth doing because the codecs cannot be run here: decoding a `Structure` needs a registry
    /// lookup containing *our* biome tag and template pool, which only exists inside a loaded game.
    /// What is available is better than a remembered schema — the real 1.20.1 files ship inside the
    /// Minecraft jar, and the jar is on this harness's classpath. So the reference is the game's own
    /// data rather than anybody's recollection of the format, and it stays correct across a version
    /// change instead of quietly describing the previous one.
    ///
    /// A missing required field throws on world load; a *misspelled* one is worse, because the codec
    /// silently substitutes the default. `use_expansion_hack` spelled wrong is a structure that
    /// generates slightly differently forever.
    private static void checkShapesAgainstVanilla() {
        for (var structure : List.of("war_arena", "dead_tree")) {
            compareShape("worldgen/structure/" + structure + ".json",
                    "worldgen/structure/village_plains.json", structure + " structure");
            compareShape("worldgen/template_pool/" + structure + ".json",
                    "worldgen/template_pool/village/plains/town_centers.json",
                    structure + " template pool");
        }
        for (var set : List.of("war_arenas", "dead_trees")) {
            compareShape("worldgen/structure_set/" + set + ".json",
                    "worldgen/structure_set/villages.json", set + " structure set");
        }
    }

    private static void compareShape(String ours, String vanilla, String kind) {
        var mine = read(DATA + ours);
        var reference = read("/data/minecraft/" + vanilla);
        if (mine == null || reference == null) {
            return;
        }
        var missing = new ArrayList<String>();
        for (var key : reference.keySet()) {
            if (!mine.has(key)) {
                missing.add(key);
            }
        }
        var extra = new ArrayList<String>();
        for (var key : mine.keySet()) {
            if (!reference.has(key)) {
                extra.add(key);
            }
        }
        expect(kind + " declares every field vanilla's does"
                + (missing.isEmpty() ? "" : " — missing " + missing), missing.isEmpty());
        // Extra fields are usually a typo of a real one rather than a deliberate addition, so they
        // are worth reporting even though a codec would ignore them. `spread_type` is a genuine
        // optional that vanilla's villages leave at its default.
        extra.remove("spread_type");
        expect(kind + " has no fields vanilla does not recognise"
                + (extra.isEmpty() ? "" : " — unexpected " + extra), extra.isEmpty());
    }

    // --- the id chains ---------------------------------------------------------------------------

    /// structure_set -> structure -> template_pool -> the templates themselves.
    ///
    /// @param adaptsTerrain whether this structure should reshape the ground it lands on. True for the
    ///                      arena, which is a building; false for a dead tree, which is a tree.
    /// @param minSpacing    0 to skip. Non-zero locks in a deliberate rarity: the arena is meant to be
    ///                      a landmark you go looking for, and spacing is the only number that says so.
    private static void checkStructure(String setName, ResourceKey<Structure> expected,
                                       boolean adaptsTerrain, int minSpacing) {
        var set = read(DATA + "worldgen/structure_set/" + setName + ".json");
        if (set == null) {
            return;
        }
        var structures = set.getAsJsonArray("structures");
        expect(setName + " is not empty", structures != null && !structures.isEmpty());
        if (structures == null) {
            return;
        }

        var named = new LinkedHashSet<ResourceLocation>();
        for (var entry : structures) {
            named.add(id(entry.getAsJsonObject().get("structure").getAsString()));
        }
        expect(setName + " contains the structure the code names — " + expected.location(),
                named.contains(expected.location()));

        var placement = set.getAsJsonObject("placement");
        var spacing = placement.get("spacing").getAsInt();
        var separation = placement.get("separation").getAsInt();
        // Not a style rule: RandomSpreadStructurePlacement validates this and refuses to load
        // otherwise, and the failure is a world that will not open at all.
        expect(setName + " separation is below its spacing — " + separation + " < " + spacing,
                separation < spacing);
        if (minSpacing > 0) {
            expect(setName + " stays rare — spacing " + spacing + " >= " + minSpacing,
                    spacing >= minSpacing);
        }

        for (var location : named) {
            var structure = read(DATA + "worldgen/structure/" + location.getPath() + ".json");
            expect(location + " names a structure that exists", structure != null);
            if (structure == null) {
                continue;
            }
            expect(location + " is a jigsaw structure",
                    "minecraft:jigsaw".equals(structure.get("type").getAsString()));

            // A jigsaw whose start pool is missing throws on world load rather than generating
            // nothing, but it throws from deep inside chunk generation where the message names the
            // pool and not the structure.
            var pool = id(structure.get("start_pool").getAsString());
            var poolJson = read(DATA + "worldgen/template_pool/" + pool.getPath() + ".json");
            expect(location + " start pool " + pool + " exists", poolJson != null);
            if (poolJson != null) {
                for (var element : poolTemplates(poolJson)) {
                    // 1.20.1 reads structure templates from `structures` (plural). The singular
                    // directory is 1.21+, and a template filed there is simply never found.
                    expect("pool element " + element + " names a template that exists",
                            resource(DATA + "structures/" + element.getPath() + ".nbt"));
                }
            }

            var biomes = structure.get("biomes").getAsString();
            expect(location + " restricts itself to a biome tag that exists",
                    biomes.startsWith("#") && resource(DATA + "tags/worldgen/biome/"
                            + id(biomes.substring(1)).getPath() + ".json"));

            var adaptation = structure.get("terrain_adaptation");
            expect(location + " declares a terrain adaptation", adaptation != null);
            if (adaptation != null) {
                var adapts = !"none".equals(adaptation.getAsString());
                // Both directions matter. A building placed on a slope without adaptation floats or
                // buries its own steps; a *tree* given adaptation grows a plinth of packed dirt.
                expect(location + " adapts the terrain: " + adapts + " (wanted " + adaptsTerrain + ")",
                        adapts == adaptsTerrain);
            }
        }
    }

    private static List<ResourceLocation> poolTemplates(JsonObject poolJson) {
        var out = new ArrayList<ResourceLocation>();
        var elements = poolJson.getAsJsonArray("elements");
        expect("template pool has elements", elements != null && !elements.isEmpty());
        if (elements == null) {
            return out;
        }
        for (var element : elements) {
            var inner = element.getAsJsonObject().getAsJsonObject("element");
            out.add(id(inner.get("location").getAsString()));
        }
        return out;
    }

    /// Biome tags are pure text: a mistyped biome id is dropped on load with nothing said, and a tag
    /// whose every entry was dropped is indistinguishable from a structure that does not work.
    ///
    /// Optional entries — the `c:` and `forge:` generic tags, which only exist on one loader each —
    /// are skipped, since being absent is the whole point of marking them optional.
    private static void checkBiomeTag(String name) {
        var tag = read(DATA + "tags/worldgen/biome/" + name + ".json");
        if (tag == null) {
            return;
        }
        var known = vanillaKeys(Biomes.class, ResourceKey.class);
        var knownTags = vanillaKeys(BiomeTags.class, TagKey.class);
        var unknown = new ArrayList<String>();
        var optional = 0;
        var counted = 0;
        for (var value : tag.getAsJsonArray("values")) {
            String entry;
            if (value.isJsonObject()) {
                var object = value.getAsJsonObject();
                if (object.has("required") && !object.get("required").getAsBoolean()) {
                    optional++;
                    continue;
                }
                entry = object.get("id").getAsString();
            } else {
                entry = value.getAsString();
            }
            var id = id(entry.startsWith("#") ? entry.substring(1) : entry);
            if (!"minecraft".equals(id.getNamespace())) {
                continue;
            }
            counted++;
            if (!(entry.startsWith("#") ? knownTags : known).contains(id)) {
                unknown.add(entry);
            }
        }
        expect(name + " names " + counted + " vanilla biomes or biome tags, all of which exist"
                + (unknown.isEmpty() ? "" : " — unknown " + unknown), unknown.isEmpty());
        // A tag of nothing but optional cross-loader entries would generate on neither loader if both
        // of those mods were absent, which is a structure that exists and never appears.
        expect(name + " does not rely only on optional entries — " + counted + " required, "
                + optional + " optional", counted > 0);
    }

    // --- the vessels -----------------------------------------------------------------------------

    /// Each vessel needs a registered block, a model chain, a texture, and four lang keys. None of
    /// those failing is loud: a missing blockstate renders a purple cube, a missing translation
    /// renders the raw key, and a missing announcement key renders the raw key mid-fight.
    private static void checkVessels() {
        var lang = read(LANG);
        var registered = registeredNames("registry/ModBlocks.java",
                "BLOCKS\\.register\\(\"([a-z_]+)\"");
        var items = registeredNames("registry/ModItems.java", "ITEMS\\.register\\(\"([a-z_]+)\"");

        for (var summon : List.of(DivineVessels.WAR, DivineVessels.MALICE)) {
            var path = summon.id().getPath();
            expect("ModBlocks registers a block called " + path, registered.contains(path));
            expect("ModItems registers a block item for " + path, items.contains(path));
            expect(path + " has a blockstate", resource(ASSETS + "blockstates/" + path + ".json"));
            expect(path + " has an item model", resource(ASSETS + "models/item/" + path + ".json"));
            checkBlockModel(path);
            if (lang != null) {
                checkLang(lang, summon, path);
            }
            expect(path + " arrives on the ground or in the air, never nowhere",
                    summon.arrival() != null);
        }
    }

    /// Follow a block model's own texture references rather than assuming the naming convention: a
    /// model that points at a texture which does not exist renders as missing-texture pink, and the
    /// log line for it is a single warning among hundreds.
    private static void checkBlockModel(String path) {
        var model = read(ASSETS + "models/block/" + path + ".json");
        expect(path + " has a block model", model != null);
        if (model == null) {
            return;
        }
        var textures = model.getAsJsonObject("textures");
        expect(path + " model declares textures", textures != null);
        if (textures == null) {
            return;
        }
        var missing = new ArrayList<String>();
        for (var entry : textures.entrySet()) {
            var reference = entry.getValue().getAsString();
            if (reference.startsWith("#")) {
                continue;
            }
            var texture = id(reference);
            if (!"divine_encounters".equals(texture.getNamespace())) {
                continue;
            }
            if (!resource(ASSETS + "textures/" + texture.getPath() + ".png")) {
                missing.add(reference);
            }
        }
        expect(path + " model's textures all exist" + (missing.isEmpty() ? "" : " — missing " + missing),
                missing.isEmpty());
    }

    private static void checkLang(JsonObject lang, VesselSummon summon, String path) {
        for (var key : List.of("block.divine_encounters." + path,
                "item.divine_encounters." + path,
                summon.shatterKey(),
                summon.probeKey())) {
            expect("translated: " + key, lang.has(key));
        }
    }

    // --- the templates ---------------------------------------------------------------------------

    private static void checkArenaTemplate() {
        var pool = read(DATA + "worldgen/template_pool/war_arena.json");
        if (pool == null) {
            return;
        }
        var templates = poolTemplates(pool);
        if (templates.isEmpty()) {
            return;
        }
        var template = readTemplate(templates.get(0));
        if (template == null) {
            return;
        }

        // The Visage fights in a 41-block circle and needs it. A shrunken arena is playable right up
        // until she starts repositioning, at which point half her arcs land outside the floor.
        expect("the arena is at least 45 blocks across — " + template.width + "x" + template.depth,
                template.width >= 45 && template.depth >= 45);
        for (var required : List.of(TERRACOTTA, GRANITE, STREAK)) {
            expect("the arena is built from " + required, template.palette.contains(required));
        }

        var centreX = (template.width - 1) / 2;
        var centreZ = (template.depth - 1) / 2;
        var vesselId = DivineVessels.WAR.id().toString();
        var vessels = template.positionsOf(vesselId);

        expect("exactly one Vessel of War in the template — found " + vessels.size(),
                vessels.size() == 1);
        if (vessels.size() != 1) {
            return;
        }
        var vessel = vessels.get(0);
        expect("the vessel stands at the centre of the arena — (" + vessel[0] + "," + vessel[2]
                        + ") against (" + centreX + "," + centreZ + ")",
                vessel[0] == centreX && vessel[2] == centreZ);
        expect("the vessel is the highest thing in the arena", vessel[1] == template.topY());
        expect("streaks converge on the centre — " + template.positionsOf(STREAK).size()
                + " glazed blocks", template.positionsOf(STREAK).size() > 100);

        // The plateau is the level just below the altar course. Granite up here would mean the
        // casing has been laid over the fighting surface instead of stopping at its rim.
        var plateauY = vessel[1] - 2;
        var radius = Math.min(centreX, centreZ);
        var onFloor = 0;
        for (var position : template.positionsOf(GRANITE)) {
            if (position[1] == plateauY
                    && Math.hypot(position[0] - centreX, position[2] - centreZ) < radius - 6.5) {
                onFloor++;
            }
        }
        expect("the granite casing does not cover the fighting surface — " + onFloor
                + " granite blocks inside the rim", onFloor == 0);

        var roof = 0;
        for (var position : template.blocks.keySet()) {
            if (position[1] > plateauY
                    && Math.hypot(position[0] - centreX, position[2] - centreZ) > 2.5) {
                roof++;
            }
        }
        // A roof over an arena whose boss flies would make most of her moveset unusable, and it is
        // exactly the kind of thing an in-game edit adds without meaning to.
        expect("the arena is open to the sky — " + roof + " blocks above the floor away from the altar",
                roof == 0);
    }

    /// Every dead tree variant, checked for the four things that make it work as a boss trigger
    /// rather than as scenery.
    private static void checkDeadTreeTemplates() {
        var pool = read(DATA + "worldgen/template_pool/dead_tree.json");
        if (pool == null) {
            return;
        }
        var templates = poolTemplates(pool);
        // One variant would place the same tree everywhere; the pool is the only source of variety
        // now that this is a structure rather than a procedural feature.
        expect("there are several dead tree variants — " + templates.size(), templates.size() >= 3);

        var vesselId = DivineVessels.MALICE.id().toString();
        for (var location : templates) {
            var template = readTemplate(location);
            if (template == null) {
                continue;
            }
            var name = location.getPath();
            var vessels = template.positionsOf(vesselId);
            expect(name + " carries exactly one Vessel of Malice — found " + vessels.size(),
                    vessels.size() == 1);
            if (vessels.size() != 1) {
                continue;
            }
            var vessel = vessels.get(0);
            expect(name + "'s vessel rests on something",
                    template.at(vessel[0], vessel[1] - 1, vessel[2]) != null);
            expect(name + "'s vessel is reachable from the ground — y=" + vessel[1],
                    vessel[1] >= MIN_TREE_VESSEL_Y && vessel[1] <= MAX_TREE_VESSEL_Y);

            // Placement offsets a template by a ground level delta of 1, so y=0 lands inside the
            // ground. A log down there is a tree buried to its neck.
            var buried = new ArrayList<String>();
            for (var entry : template.blocks.entrySet()) {
                if (entry.getKey()[1] == 0 && !GROUND.equals(entry.getValue())) {
                    buried.add(entry.getValue());
                }
            }
            expect(name + "'s buried course is soil only"
                    + (buried.isEmpty() ? "" : " — also contains " + buried), buried.isEmpty());

            // A gap in the trunk is a floating tree.
            var trunkX = (template.width - 1) / 2;
            var trunkZ = (template.depth - 1) / 2;
            var gaps = new ArrayList<Integer>();
            for (var y = 1; y <= template.topY(); y++) {
                if (template.at(trunkX, y, trunkZ) == null) {
                    gaps.add(y);
                }
            }
            expect(name + "'s trunk is continuous from the ground up"
                    + (gaps.isEmpty() ? "" : " — gaps at y=" + gaps), gaps.isEmpty());
        }
    }

    // --- plumbing --------------------------------------------------------------------------------

    /// A loaded structure template, flattened to positions and block names.
    private static final class Template {
        private final int width;
        private final int depth;
        private final List<String> palette;
        private final Map<String, String> byKey = new HashMap<>();
        private final Map<int[], String> blocks = new HashMap<>();

        private Template(int width, int depth, List<String> palette) {
            this.width = width;
            this.depth = depth;
            this.palette = palette;
        }

        private void add(int x, int y, int z, String name) {
            this.blocks.put(new int[]{x, y, z}, name);
            this.byKey.put(key(x, y, z), name);
        }

        private static String key(int x, int y, int z) {
            return x + "," + y + "," + z;
        }

        private String at(int x, int y, int z) {
            return this.byKey.get(key(x, y, z));
        }

        private List<int[]> positionsOf(String name) {
            var out = new ArrayList<int[]>();
            for (var entry : this.blocks.entrySet()) {
                if (entry.getValue().equals(name)) {
                    out.add(entry.getKey());
                }
            }
            return out;
        }

        private int topY() {
            var top = 0;
            for (var position : this.blocks.keySet()) {
                top = Math.max(top, position[1]);
            }
            return top;
        }
    }

    private static Template readTemplate(ResourceLocation location) {
        CompoundTag tag;
        var path = DATA + "structures/" + location.getPath() + ".nbt";
        try (var stream = WorldgenCheck.class.getResourceAsStream(path)) {
            if (stream == null) {
                expect("template is present: " + location, false);
                return null;
            }
            tag = NbtIo.readCompressed(stream, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        } catch (Exception exception) {
            expect("template parses: " + location + " — " + exception, false);
            return null;
        }

        var size = tag.getList("size", 3);
        var palette = new ArrayList<String>();
        for (var element : tag.getList("palette", 10)) {
            palette.add(((CompoundTag) element).getString("Name"));
        }
        var template = new Template(size.getInt(0), size.getInt(2), palette);
        for (var element : tag.getList("blocks", 10)) {
            var block = (CompoundTag) element;
            var position = block.getList("pos", 3);
            template.add(position.getInt(0), position.getInt(1), position.getInt(2),
                    palette.get(block.getInt("state")));
        }
        return template;
    }

    /// Registry names read from source rather than by loading the registry class, which would need
    /// Architectury's deferred registers initialised. Same approach, and the same reason, as
    /// SoundCheck's registry agreement pass — the thing being checked is a textual agreement anyway.
    private static LinkedHashSet<String> registeredNames(String sourcePath, String pattern) {
        var found = new LinkedHashSet<String>();
        String source;
        try {
            source = Files.readString(Path.of("src", "main", "java", "com", "cleannrooster",
                    "divineencounters").resolve(sourcePath), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            expect(sourcePath + " is readable", false);
            return found;
        }
        var matcher = Pattern.compile(pattern).matcher(source);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    /// Every `ResourceLocation` named by the constants of a vanilla holder class such as `Biomes` or
    /// `BiomeTags`, so tag contents can be checked against what the game actually has.
    private static LinkedHashSet<ResourceLocation> vanillaKeys(Class<?> holder, Class<?> type) {
        var out = new LinkedHashSet<ResourceLocation>();
        for (var field : holder.getFields()) {
            if (!type.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                var value = field.get(null);
                if (value instanceof ResourceKey<?> key) {
                    out.add(key.location());
                } else if (value instanceof TagKey<?> tag) {
                    out.add(tag.location());
                }
            } catch (IllegalAccessException ignored) {
                // A holder constant we cannot read is not worth failing the run over.
            }
        }
        return out;
    }

    private static ResourceLocation id(String raw) {
        var parsed = ResourceLocation.tryParse(raw);
        if (parsed == null) {
            expect("parses as an id: " + raw, false);
            return ResourceLocation.fromNamespaceAndPath("minecraft", "air");
        }
        return parsed;
    }

    private static boolean resource(String path) {
        try (var stream = WorldgenCheck.class.getResourceAsStream(path)) {
            return stream != null;
        } catch (Exception exception) {
            return false;
        }
    }

    private static JsonObject read(String path) {
        var stream = WorldgenCheck.class.getResourceAsStream(path);
        if (stream == null) {
            expect("resource is present: " + path, false);
            return null;
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var element = JsonParser.parseReader(reader);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (Exception exception) {
            expect("resource parses: " + path, false);
            return null;
        }
    }

    private static void expect(String what, boolean condition) {
        if (!condition) {
            failures++;
            System.out.println("FAIL: " + what);
        } else {
            System.out.println("ok:   " + what);
        }
    }

    private WorldgenCheck() {
    }
}
