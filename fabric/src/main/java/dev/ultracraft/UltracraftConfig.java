package dev.ultracraft;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import net.fabricmc.loader.api.FabricLoader;

/**
 * config/ultracraft.properties, written with defaults on first start (and missing settings added later). Most of it
 * is set from the Ultracraft settings screen (pause menu or Options, the "Ultracraft" button).
 */
public final class UltracraftConfig {
	/**
	 * Height ULTRAKILL renders V1's layer at, scaled up to fill Minecraft's window (0 = Minecraft's full size).
	 * Every frame crosses from one game to the other, so this is the big framerate knob; 720 matches ULTRAKILL's
	 * own chunky look and is about 4x less work than 1440p.
	 */
	public static int v1Height = 720;
	/** Become V1 as soon as ULTRAKILL is ready (no F8 needed). */
	public static boolean autoV1 = true;
	/** ULTRAKILL's enemies spawn in the dark like Minecraft's monsters (also switched on a shop's Sandbox page). */
	public static boolean ukSpawns = true;
	/** Minecraft's monsters spawn (bosses like the Ender Dragon and the Wither always do). */
	public static boolean mcMobs = true;
	/** Using a shop's screen, ULTRAKILL draws at Minecraft's full size, so SmileOS's small text is sharp. */
	public static boolean sharpShop = true;
	/** ULTRAKILL's bosses come for V1 now and then (with a warning first). */
	public static boolean bosses = true;
	/** About how many minutes of play between bosses. */
	public static int bossMinutes = 20;
	/** Bosses' difficulty: 0 = by how many bosses V1 has beaten, 1-5 = always EASY ... V1 MUST DIE. */
	public static int bossDifficulty = 0;
	/** The chance (percent) a boss brings traits (modifiers); about a quarter of those bring two. */
	public static int traitChance = 55;
	/** How long the warning gives V1 to get ready. */
	public static int bossWarnSeconds = 30;
	/**
	 * A boss makes its entrance (title card, voice, the way ULTRAKILL brings it in), held still and unhurtable meanwhile:
	 * 0 off, 1 short (a few seconds), 2 full (the whole of what ULTRAKILL has it say, the Primes' monologues too).
	 */
	public static int bossIntros = 1;
	/** A beaten boss goes out as ULTRAKILL ends its fight (the Primes' and Gabriel's last words, their outro). */
	public static boolean bossDeaths = true;
	/** A boss takes V1 to its own arena (after the room ULTRAKILL fights it in) for the fight, and back after. */
	public static boolean bossArenas = false;
	/** Every weapon, variant and arm without buying them (the shop still takes P for custom colours). */
	public static boolean allGear = false;
	/** V1's weapons break blocks. */
	public static boolean playerBlockDamage = true;
	/** ULTRAKILL's enemies (their shots, beams, blasts and fire) break blocks. */
	public static boolean enemyBlockDamage = true;
	/**
	 * V1's explosions extinguish flames: nearby fires are put out and craters are not ignited.
	 * Operates independently of block damage settings.
	 */
	public static boolean blastFireOut = false;
	/** V1's blasts and the Knuckleblaster's punch count as the Feedbacker, as the old version did: a blast can kill
	 *  an Idol the way a punch does, and the red fist parries a mob's swing. Off: blasts arrive as explosions and
	 *  only the blue fist parries. */
	public static boolean nukesHitAsMelee = true;
	/** How long ULTRAKILL's impact frames (hitstop) last, 0.1x to 3x. */
	public static float impactFrames = 1f;
	/** Starting Minecraft starts ULTRAKILL too (through Steam), and closing Minecraft closes it. */
	public static boolean launchUltrakill = true;
	/** The OP Shop: Power goes on to 1500% and blast sizes to 1500% (more levels on the Upgrades page). */
	public static boolean opShop = false;
	/** Back as Steve, ULTRAKILL's enemies stay (drawn from Steve's camera, still fighting); off: they wait, frozen. */
	public static boolean steveEnemies = true;
	/**
	 * ULTRAKILL's frame rate cap (it shares the graphics card with Minecraft); 0 = match Minecraft: Minecraft draws
	 * its world from ULTRAKILL's frames, so the view is only as smooth as ULTRAKILL's frame rate.
	 */
	public static int ukFps = 0;
	/**
	 * ULTRAKILL's own settings as Ultracraft plays it (mouse sensitivity, field of view...): applied while it runs,
	 * never written into ULTRAKILL's own settings files. Key = ULTRAKILL's pref name.
	 */
	public static final Map<String, String> ukPrefs = new TreeMap<>();
	/** ULTRAKILL's controls rebound (UcKeybindsScreen): action -> GLFW key, or -1 - mouse button. */
	public static final Map<String, Integer> ukBinds = new TreeMap<>();
	/** Keys adopted from ULTRAKILL by the page's Sync button. Kept apart from ukBinds so that "which Minecraft
	 *  controls must step aside" (reboundKeys) still means only the keys the player set here on purpose. */
	public static final Map<String, Integer> syncedBinds = new TreeMap<>();
	/** The ULTRAKILL song for fights: "off", "random", or a song of its soundtrack ("Levels/Act 1/Limbo/Versus.asset"). */
	public static String fightMusic = "random";
	/** Where ULTRAKILL is, when Ultracraft can't find it through Steam (empty: found by itself). */
	public static String ultrakillDir = "";
	/** The player agreed to Ultracraft setting ULTRAKILL up (BepInEx, the UltraBridge plugin); asked once, on the title screen. */
	public static boolean setupUltrakill = false;
	/** The other players' names and health over ULTRAKILL's view (Teammates). */
	public static boolean teammateMarkers = true;
	/** Bosses (and arenas) bring their own ULTRAKILL song where they have one. */
	public static boolean bossThemes = true;
	/** Between fights the song's calm version plays (where ULTRAKILL has one); otherwise ULTRAKILL's music is quiet. */
	public static boolean calmMusic = false;
	/** Minecraft's own music pauses while ULTRAKILL's fight music plays. */
	public static boolean hushMcMusic = true;
	/** ULTRAKILL's fight music also plays in Minecraft's world, for the ULTRAKILL enemies that come out there. Off: only the Cyber Grind and bosses have it. */
	public static boolean worldMusic = true;
	/** Fight Music at random: songs left out of the draw (song key -> true). Only used when the pick is random. */
	public static final Map<String, Boolean> musicMuted = new TreeMap<>();
	/** Kills at the top style ranks pay extra: experience, loot, and more for a streak of them. */
	public static boolean styleRewards = true;
	/** Display the style streak counter above the hotbar on S+ kills; styleStreakTitle enables the title banner every 5th kill. */
	public static boolean styleStreakText = true;
	public static boolean styleStreakTitle = true;
	/** ULTRAKILL arenas generate in new parts of the world, each with a boss waiting. */
	public static boolean arenas = true;
	/** The Cyber Grind takes V1 through its own arenas (GrindArenas) instead of fighting round the shop. */
	public static boolean grindArenas = true;
	/** Falling off the Cyber Grind's arenas kills (V1 like a pit, its enemies too), instead of being lifted back. */
	public static boolean grindVoidDeath = false;
	/** Split waves: a wave's enemies come in parts instead of all at once (the whole wave pays out once its last part is cleared). Off: every wave comes in one go. */
	public static boolean grindSubWaves = false;
	/** The Cyber Grind's looks in a new order each run rather than in ULTRAKILL's own. Off: they come in its order. */
	public static boolean grindShuffle = true;
	/** Cyber Grind looks the run may take on, by look index (over its layer's). */
	public static final Map<String, Boolean> grindLooks = new TreeMap<>();
	/** Cyber Grind skies the run may pick, by material address (over its layer's). */
	public static final Map<String, Boolean> grindSkies = new TreeMap<>();
	/** Cyber Grind layers whose looks and skies are on, by layer name. */
	public static final Map<String, Boolean> grindLayers = new TreeMap<>();
	/** Extra Blood Counts as Health Cap: Absorption hearts increase V1's maximum health and can be refilled by fresh blood. Off: absorption acts as a non-refillable shield. */
	public static boolean absorbCeiling = true;
	/** Holding the sneak key in midair stops V1 dead (the old ledge rule, which could not tell air from an edge).
	 * Off: sneak does nothing in the air, as in Minecraft. */
	public static boolean airSneakHold = false;
	/** One blue punch parries everything in reach in that frame, not just the first target ULTRAKILL's
	 * collider order happened to reach (a sawblade and an enemy's parryable blow would otherwise swallow
	 * each other). Off: ULTRAKILL's own order, one parry per punch. */
	public static boolean parryEverything = true;
	/** Mobs flung by a slam shockwave, an explosion or a punch take fall damage when they land.
	 * Off: ULTRAKILL's own rule, nothing hurts them until they are back on the ground. */
	public static boolean knockFallDamage = true;
	/** V1 does not drown: its breath never runs out, so the bubbles never appear and the water never hurts.
	 * Off: Minecraft's own rule, as V1 has always had it. */
	public static boolean noDrown = true;
	/** Mob Damage Filter: defines which Minecraft mobs ULTRAKILL weapons, enemies, Whiplash, and explosions can interact with. Excluded mobs are completely ignored. */
	public static boolean dmgHostile = true;
	public static boolean dmgNeutral = true;
	public static boolean dmgPassive = true;
	public static boolean dmgOther = true;
	/** Mob Damage Filter: a mob's own setting (entity id -> allowed), over its group's. */
	public static final Map<String, Boolean> dmgMobs = new TreeMap<>();
	/** Enemy Spawn Filter: ULTRAKILL enemies left out of the spawn tables (EnemyType name -> banned). */
	public static final Map<String, Boolean> spawnBanned = new TreeMap<>();
	/** Boss Trait Filter: traits a boss is never given at random (trait key -> left out). */
	public static final Map<String, Boolean> traitOff = new TreeMap<>();
	/** Minecraft waits for each of ULTRAKILL's frames (while ULTRAKILL keeps up), so the two stay in step. */
	public static boolean lockStep = true;
	/** Low-Latency Frames: ULTRAKILL hands each frame over as soon as it's drawn (less delay, a little less throughput). */
	public static boolean lowLatency = true;
	/** Effects Quality: 2 High (ULTRAKILL's own), 1 Medium, 0 Low (ULTRAKILL's simpler explosions, fire, spawns, less gore). */
	public static int effects = 2;
	/** How many of ULTRAKILL's blood stains Minecraft keeps drawn on its blocks (0: none). */
	public static int stainCap = BloodStains.MAX;
	/** Ultracraft's extra blood on every death (sprays and bursts on top of ULTRAKILL's own). */
	public static boolean extraGore = true;
	/** How far (blocks) Minecraft's terrain goes to ULTRAKILL for its walls and floors (beyond: no collision, no hiding). */
	public static int terrainRange = 128;
	/** Cheats (UcCheats) switched on: id -> on. */
	public static final Map<String, Boolean> cheats = new TreeMap<>();
	/** Boss Music: a boss's song (a soundtrack key, or "off"); missing: its own (default). */
	public static final Map<String, String> bossSongs = new TreeMap<>();
	/** Boss Music & Intros: which of its entrances a boss makes (an alternate's id); missing: its own (default). */
	public static final Map<String, String> bossIntroAlts = new TreeMap<>();
	/** Entrances a boss makes unless another is picked: the Apostate's rematch taunts ("YOU'RE GETTING RUSTY, MACHINE!"). */
	public static final Map<String, String> BOSS_INTRO_DEFAULTS = Map.of("gabriel2", "rematch");

	/** The entrance a boss makes (an alternate's id), or null for its standard entrance. A boss with a default
	 * alternate plays it from the second fight onwards ("first": never beaten yet, plays standard entrance). */
	public static String bossIntroAlt(String boss, boolean first) {
		String pick = bossIntroAlts.getOrDefault(boss, first ? null : BOSS_INTRO_DEFAULTS.get(boss));
		return pick == null || pick.isEmpty() || pick.equals("-") ? null : pick;
	}
	/** Boss Setup (BossSetup): "boss.option" -> value. */
	public static final Map<String, String> bossSets = new TreeMap<>();

	private static final String[] KEYS = {"v1Height", "autoV1", "ukSpawns", "mcMobs", "sharpShop", "bosses", "bossMinutes", "bossDifficulty", "traitChance", "bossWarnSeconds", "bossIntros", "bossDeaths", "bossArenas",
		"allGear", "playerBlockDamage", "enemyBlockDamage", "blastFireOut", "nukesHitAsMelee", "impactFrames", "launchUltrakill", "opShop", "ukFpsCap", "steveEnemies", "fightMusic", "bossThemes",
		"calmMusic", "hushMcMusic", "worldMusic", "styleRewards", "styleStreakText", "styleStreakTitle", "arenas", "grindArenas", "grindVoidDeath", "grindSubWaves", "grindShuffle", "lockStep", "lowLatency",
		"effects", "stainCap", "extraGore", "terrainRange", "ultrakillDir", "setupUltrakill", "teammateMarkers", "absorbCeiling", "airSneakHold", "parryEverything", "knockFallDamage", "noDrown",
		"dmgHostile", "dmgNeutral", "dmgPassive", "dmgOther"};

	private static final String COMMENT = "Ultracraft (most of this is on the Ultracraft settings screen): v1Height = ULTRAKILL render height (0 = full window, lower = faster);"
		+ " autoV1 = become V1 automatically; ukSpawns = ULTRAKILL's enemies spawn in the dark; mcMobs = Minecraft's monsters spawn;"
		+ " sharpShop = full resolution at a shop's screen; bosses = ULTRAKILL's bosses come now and then;"
		+ " bossMinutes = minutes of play between them; bossDifficulty = 0 by bosses beaten, 1-5 EASY to V1 MUST DIE; traitChance = percent of bosses with traits; bossWarnSeconds = warning before one arrives; allGear = every weapon without buying it;"
		+ " playerBlockDamage / enemyBlockDamage = V1's / enemies' attacks break blocks; blastFireOut = explosions extinguish nearby fire and leave craters unlit; nukesHitAsMelee = V1's explosions count as a fist hit in ULTRAKILL; impactFrames = hitstop length (0.1 to 3);"
		+ " launchUltrakill = start ULTRAKILL with Minecraft; opShop = upgrades go to 1500%; uk.* = ULTRAKILL settings used while playing Ultracraft;"
		+ " fightMusic = off, random or a song of ULTRAKILL's soundtrack; muteSong.<song key> = left out of the random draw; worldMusic = ULTRAKILL's fight music in Minecraft's world too (off: only the Cyber Grind and bosses); cheat.* = cheats on; arenas = ULTRAKILL arenas generate in new chunks; grindArenas = the Cyber Grind runs through its own 50 arenas; lockStep = Minecraft waits for ULTRAKILL's frames; absorbCeiling = absorption hearts raise V1's max health and refill with blood (0: shield only); airSneakHold = the sneak key stops V1 dead in midair (a quirk of the old ledge rule; off: nothing happens, as in Minecraft); parryEverything = one blue punch parries every target in reach that frame (off: ULTRAKILL's own order, one per punch);"
		+ " styleStreakText = streak count above hotbar, styleStreakTitle = title banner on every 5th kill (both off: hidden);"
		+ " effects = 2 high, 1 medium, 0 low; stainCap = blood stains kept on blocks (0 none); extraGore = Ultracraft's extra death blood; terrainRange = blocks of terrain sent to ULTRAKILL (64-128);"
		+ " ultrakillDir = ULTRAKILL's folder, only if Ultracraft can't find it through Steam (it sets up BepInEx and the UltraBridge plugin there); setupUltrakill = you let Ultracraft set ULTRAKILL up (and keep its plugin up to date); teammateMarkers = the other players' names and health over ULTRAKILL's view;"
		+ " dmgHostile / dmgNeutral / dmgPassive / dmgOther = allow ULTRAKILL to interact with hostile, neutral, passive, or other mobs (excluded mobs are completely immune); dmg.<entity id> = per-mob override;"
		+ " spawn.<EnemyType> = false leaves that ULTRAKILL enemy out of the spawn tables (Enemy Spawn Filter);"
		+ " noDrown = V1 never runs out of breath";

	private UltracraftConfig() {}

	/**
	 * -Dultracraft.instance=N: a second (third...) Minecraft on the same computer, paired with an ULTRAKILL started
	 * with -ucinstance N (testing multiplayer alone): its own port and shared files.
	 */
	public static int instance() {
		try {
			return Math.max(1, Integer.parseInt(System.getProperty("ultracraft.instance", "1")));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	public static String instanceSuffix() {
		return instance() > 1 ? "_" + instance() : "";
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("ultracraft.properties");
	}

	public static void load() {
		Path file = file();
		Properties p = new Properties();
		try {
			String rawDir = null;
			if (Files.exists(file)) {
				try (Reader r = Files.newBufferedReader(file)) {
					p.load(r);
				}
				// Properties.load eats single backslashes in a hand-written Windows path (C:\Games\ULTRAKILL),
				// whereas save() writes forward slashes and Properties.store escapes ':' as '\:'. Keep the raw line
				// only when it contains unescaped Windows path backslashes; otherwise let Properties unescape it.
				for (String line : Files.readAllLines(file)) {
					String t = line.strip();
					if (t.startsWith("ultrakillDir=")) {
						String raw = t.substring("ultrakillDir=".length()).strip();
						if (isRawWindowsPath(raw)) rawDir = raw;
						break;
					}
				}
			}
			boolean complete = true;
			for (String key : KEYS) {
				if (!p.containsKey(key)) complete = false;
			}
			v1Height = i(p, "v1Height", v1Height);
			autoV1 = bool(p, "autoV1", autoV1);
			ukSpawns = bool(p, "ukSpawns", ukSpawns);
			mcMobs = bool(p, "mcMobs", mcMobs);
			sharpShop = bool(p, "sharpShop", sharpShop);
			bosses = bool(p, "bosses", bosses);
			bossMinutes = i(p, "bossMinutes", bossMinutes);
			bossDifficulty = Math.max(0, Math.min(5, i(p, "bossDifficulty", bossDifficulty)));
			traitChance = Math.max(0, Math.min(100, i(p, "traitChance", traitChance)));
			bossWarnSeconds = i(p, "bossWarnSeconds", bossWarnSeconds);
			String bi = p.getProperty("bossIntros", Integer.toString(bossIntros)).trim();
			try {
				bossIntros = bi.equals("true") ? 1 : bi.equals("false") ? 0 : Math.max(0, Math.min(2, Integer.parseInt(bi)));
			} catch (RuntimeException e) {
				logBad("bossIntros", bi, e);
			}
			bossArenas = bool(p, "bossArenas", bossArenas);
			bossDeaths = bool(p, "bossDeaths", bossDeaths);
			allGear = bool(p, "allGear", allGear);
			playerBlockDamage = bool(p, "playerBlockDamage", playerBlockDamage);
			enemyBlockDamage = bool(p, "enemyBlockDamage", enemyBlockDamage);
			blastFireOut = bool(p, "blastFireOut", blastFireOut);
			nukesHitAsMelee = bool(p, "nukesHitAsMelee", nukesHitAsMelee);
			impactFrames = Math.max(0.1f, Math.min(3f, f(p, "impactFrames", impactFrames)));
			launchUltrakill = bool(p, "launchUltrakill", launchUltrakill);
			opShop = bool(p, "opShop", opShop);
			steveEnemies = bool(p, "steveEnemies", steveEnemies);
			// (ukFps was a plain cap, 120 by default: ukFpsCap starts again at "match Minecraft")
			ukFps = i(p, "ukFpsCap", ukFps);
			if (ukFps != 0) ukFps = Math.max(30, Math.min(240, ukFps));
			fightMusic = p.getProperty("fightMusic", fightMusic).trim();
			ultrakillDir = rawDir != null ? rawDir : p.getProperty("ultrakillDir", ultrakillDir).trim();
			setupUltrakill = bool(p, "setupUltrakill", setupUltrakill);
			teammateMarkers = bool(p, "teammateMarkers", teammateMarkers);
			bossThemes = bool(p, "bossThemes", bossThemes);
			calmMusic = bool(p, "calmMusic", calmMusic);
			hushMcMusic = bool(p, "hushMcMusic", hushMcMusic);
			worldMusic = bool(p, "worldMusic", worldMusic);
			styleRewards = bool(p, "styleRewards", styleRewards);
			styleStreakText = bool(p, "styleStreakText", styleStreakText);
			styleStreakTitle = bool(p, "styleStreakTitle", styleStreakTitle);
			arenas = bool(p, "arenas", arenas);
			grindArenas = bool(p, "grindArenas", grindArenas);
			grindVoidDeath = bool(p, "grindVoidDeath", grindVoidDeath);
			grindSubWaves = bool(p, "grindSubWaves", grindSubWaves);
			grindShuffle = bool(p, "grindShuffle", grindShuffle);
			absorbCeiling = bool(p, "absorbCeiling", absorbCeiling);
			airSneakHold = bool(p, "airSneakHold", airSneakHold);
			parryEverything = bool(p, "parryEverything", parryEverything);
			knockFallDamage = bool(p, "knockFallDamage", knockFallDamage);
			noDrown = bool(p, "noDrown", noDrown);
			dmgHostile = bool(p, "dmgHostile", dmgHostile);
			dmgNeutral = bool(p, "dmgNeutral", dmgNeutral);
			dmgPassive = bool(p, "dmgPassive", dmgPassive);
			dmgOther = bool(p, "dmgOther", dmgOther);
			lockStep = bool(p, "lockStep", lockStep);
			lowLatency = bool(p, "lowLatency", lowLatency);
			effects = Math.max(0, Math.min(2, i(p, "effects", effects)));
			stainCap = Math.max(0, Math.min(BloodStains.MAX, i(p, "stainCap", stainCap)));
			extraGore = bool(p, "extraGore", extraGore);
			terrainRange = Math.max(64, Math.min(128, i(p, "terrainRange", terrainRange)));
			ukPrefs.clear();
			for (String k : p.stringPropertyNames()) {
				if (k.startsWith("uk.")) ukPrefs.put(k.substring(3), p.getProperty(k).trim());
				if (k.startsWith("sync.")) {
					try {
						syncedBinds.put(k.substring(5), Integer.parseInt(p.getProperty(k).trim()));
					} catch (RuntimeException e) {
						logBad(k, p.getProperty(k), e);
					}
				}
				if (k.startsWith("bind.")) {
					try {
						ukBinds.put(k.substring(5), Integer.parseInt(p.getProperty(k).trim()));
					} catch (RuntimeException e) {
						logBad(k, p.getProperty(k), e);
					}
				}
				if (k.startsWith("cheat.")) cheats.put(k.substring(6), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("dmg.")) dmgMobs.put(k.substring(4), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("spawn.")) spawnBanned.put(k.substring(6), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("traitOff.")) traitOff.put(k.substring(9), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("muteSong.")) musicMuted.put(k.substring(9), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("look.")) grindLooks.put(k.substring(5), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("sky.")) grindSkies.put(k.substring(4), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("layer.")) grindLayers.put(k.substring(6), Boolean.parseBoolean(p.getProperty(k).trim()));
				if (k.startsWith("bossSong.")) bossSongs.put(k.substring(9), p.getProperty(k).trim());
				if (k.startsWith("bossIntro.")) bossIntroAlts.put(k.substring(10), p.getProperty(k).trim());
				// the old shared Encounter setting of a pair of fights: dropped, and the file written back without it
				if (k.startsWith("bossSet.") && k.endsWith(".encounter")) {
					complete = false;
					continue;
				}
				if (k.startsWith("bossSet.")) bossSets.put(k.substring(8), p.getProperty(k).trim());
			}
			if (!complete) save();
		} catch (Exception e) {
			System.err.println("[Ultracraft] config: " + e);
		}
	}

	private static boolean bool(Properties p, String key, boolean def) {
		return Boolean.parseBoolean(p.getProperty(key, Boolean.toString(def)).trim());
	}

	/** One setting, its own default if the file has something that is not a number: a typo in one key must not throw
	 * the whole load away (and leave every other setting at its default, to be written back over the file). */
	private static int i(Properties p, String key, int def) {
		try {
			return Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim());
		} catch (RuntimeException e) {
			logBad(key, p.getProperty(key), e);
			return def;
		}
	}

	private static float f(Properties p, String key, float def) {
		try {
			return Float.parseFloat(p.getProperty(key, Float.toString(def)).trim());
		} catch (RuntimeException e) {
			logBad(key, p.getProperty(key), e);
			return def;
		}
	}

	private static void logBad(String key, String value, RuntimeException e) {
		System.err.println("[Ultracraft] config " + key + "=" + value + ": " + e);
	}

	/** True when a raw ultrakillDir line has unescaped Windows path separators rather than Properties.store escapes. */
	private static boolean isRawWindowsPath(String raw) {
		if (raw.length() >= 3 && raw.charAt(1) == ':' && raw.charAt(2) == '\\' && (raw.length() == 3 || raw.charAt(3) != '\\')) return true;
		for (int k = 0; k < raw.length(); k++) {
			if (raw.charAt(k) != '\\') continue;
			if (k + 1 >= raw.length()) return true;
			char next = raw.charAt(k + 1);
			if (next == '\\') { k++; continue; }
			if (next != ':' && next != '=' && next != '#' && next != '!' && next != ' ') return true;
		}
		return false;
	}

	/** Write the settings back (the settings screen, a shop's Sandbox page, a Cyber Grind run that went further). */
	public static void save() {
		Properties p = new Properties();
		p.setProperty("v1Height", Integer.toString(v1Height));
		p.setProperty("autoV1", Boolean.toString(autoV1));
		p.setProperty("ukSpawns", Boolean.toString(ukSpawns));
		p.setProperty("mcMobs", Boolean.toString(mcMobs));
		p.setProperty("sharpShop", Boolean.toString(sharpShop));
		p.setProperty("bosses", Boolean.toString(bosses));
		p.setProperty("bossMinutes", Integer.toString(bossMinutes));
		p.setProperty("bossDifficulty", Integer.toString(bossDifficulty));
		p.setProperty("traitChance", Integer.toString(traitChance));
		p.setProperty("bossWarnSeconds", Integer.toString(bossWarnSeconds));
		p.setProperty("bossIntros", Integer.toString(bossIntros));
		p.setProperty("bossArenas", Boolean.toString(bossArenas));
		p.setProperty("bossDeaths", Boolean.toString(bossDeaths));
		p.setProperty("allGear", Boolean.toString(allGear));
		p.setProperty("playerBlockDamage", Boolean.toString(playerBlockDamage));
		p.setProperty("enemyBlockDamage", Boolean.toString(enemyBlockDamage));
		p.setProperty("blastFireOut", Boolean.toString(blastFireOut));
		p.setProperty("nukesHitAsMelee", Boolean.toString(nukesHitAsMelee));
		p.setProperty("impactFrames", String.format(Locale.ROOT, "%.1f", impactFrames));
		p.setProperty("launchUltrakill", Boolean.toString(launchUltrakill));
		p.setProperty("opShop", Boolean.toString(opShop));
		p.setProperty("steveEnemies", Boolean.toString(steveEnemies));
		p.setProperty("ukFpsCap", Integer.toString(ukFps));
		p.setProperty("fightMusic", fightMusic);
		// forward slashes: Properties.load would take a backslash as an escape and read the path back without them
		p.setProperty("ultrakillDir", ultrakillDir.replace('\\', '/'));
		p.setProperty("setupUltrakill", Boolean.toString(setupUltrakill));
		p.setProperty("teammateMarkers", Boolean.toString(teammateMarkers));
		p.setProperty("bossThemes", Boolean.toString(bossThemes));
		p.setProperty("calmMusic", Boolean.toString(calmMusic));
		p.setProperty("hushMcMusic", Boolean.toString(hushMcMusic));
		p.setProperty("worldMusic", Boolean.toString(worldMusic));
		p.setProperty("styleRewards", Boolean.toString(styleRewards));
		p.setProperty("styleStreakText", Boolean.toString(styleStreakText));
		p.setProperty("styleStreakTitle", Boolean.toString(styleStreakTitle));
		p.setProperty("arenas", Boolean.toString(arenas));
		p.setProperty("grindArenas", Boolean.toString(grindArenas));
		p.setProperty("grindVoidDeath", Boolean.toString(grindVoidDeath));
		p.setProperty("grindSubWaves", Boolean.toString(grindSubWaves));
		p.setProperty("grindShuffle", Boolean.toString(grindShuffle));
		p.setProperty("absorbCeiling", Boolean.toString(absorbCeiling));
		p.setProperty("airSneakHold", Boolean.toString(airSneakHold));
		p.setProperty("parryEverything", Boolean.toString(parryEverything));
		p.setProperty("knockFallDamage", Boolean.toString(knockFallDamage));
		p.setProperty("noDrown", Boolean.toString(noDrown));
		p.setProperty("dmgHostile", Boolean.toString(dmgHostile));
		p.setProperty("dmgNeutral", Boolean.toString(dmgNeutral));
		p.setProperty("dmgPassive", Boolean.toString(dmgPassive));
		p.setProperty("dmgOther", Boolean.toString(dmgOther));
		p.setProperty("lockStep", Boolean.toString(lockStep));
		p.setProperty("lowLatency", Boolean.toString(lowLatency));
		p.setProperty("effects", Integer.toString(effects));
		p.setProperty("stainCap", Integer.toString(stainCap));
		p.setProperty("extraGore", Boolean.toString(extraGore));
		p.setProperty("terrainRange", Integer.toString(terrainRange));
		for (var e : cheats.entrySet()) p.setProperty("cheat." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : dmgMobs.entrySet()) p.setProperty("dmg." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : spawnBanned.entrySet()) p.setProperty("spawn." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : traitOff.entrySet()) p.setProperty("traitOff." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : musicMuted.entrySet()) p.setProperty("muteSong." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : grindLooks.entrySet()) p.setProperty("look." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : grindSkies.entrySet()) p.setProperty("sky." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : grindLayers.entrySet()) p.setProperty("layer." + e.getKey(), Boolean.toString(e.getValue()));
		for (var e : bossSongs.entrySet()) p.setProperty("bossSong." + e.getKey(), e.getValue());
		for (var e : bossIntroAlts.entrySet()) p.setProperty("bossIntro." + e.getKey(), e.getValue());
		for (var e : bossSets.entrySet()) p.setProperty("bossSet." + e.getKey(), e.getValue());
		for (var e : ukPrefs.entrySet()) p.setProperty("uk." + e.getKey(), e.getValue());
		for (var e : ukBinds.entrySet()) p.setProperty("bind." + e.getKey(), Integer.toString(e.getValue()));
		for (var e : syncedBinds.entrySet()) p.setProperty("sync." + e.getKey(), Integer.toString(e.getValue()));
		try {
			Path file = file();
			Files.createDirectories(file.getParent());
			try (Writer w = Files.newBufferedWriter(file)) {
				p.store(w, COMMENT);
			}
		} catch (Exception e) {
			System.err.println("[Ultracraft] config: " + e);
		}
	}

	/**
	 * ULTRAKILL's frame rate cap now: the set one, or Minecraft's own limit (its frame limit, or the monitor's
	 * refresh rate with VSync).
	 */
	public static int ukFpsNow() {
		if (ukFps > 0) return ukFps;
		var mc = net.minecraft.client.Minecraft.getInstance();
		int limit = 240;
		try {
			int cap = mc.options.framerateLimit().get();
			if (cap < 260) limit = cap;
			if (mc.options.enableVsync().get() && mc.getWindow().getRefreshRate() > 0) limit = Math.min(limit, mc.getWindow().getRefreshRate());
		} catch (RuntimeException ignored) {
		}
		// Minecraft waits for each of ULTRAKILL's frames (UkFrame.waitForNext), so this is the rate both run at
		return Math.max(30, Math.min(240, limit));
	}

	/** What ULTRAKILL needs to know of these: OPTS key=value ... (sent on connecting and after every change). */
	public static void sendOpts() {
		UkLink.send(String.format(Locale.ROOT, "OPTS impact=%.2f fps=%d playerBlocks=%d enemyBlocks=%d lowlat=%d fx=%d gore=%d stains=%d pool=%d nukeMelee=%d", impactFrames, ukFpsNow(),
			playerBlockDamage ? 1 : 0, enemyBlockDamage ? 1 : 0, lowLatency ? 1 : 0, effects, extraGore ? 1 : 0, stainCap > 0 ? 1 : 0,
			absorbCeiling ? 1 : 0, nukesHitAsMelee ? 1 : 0)
			+ " airSneakHold=" + (airSneakHold ? 1 : 0)
			+ " parryEverything=" + (parryEverything ? 1 : 0));
		BloodStains.setCap(stainCap);
		for (var e : ukPrefs.entrySet()) UkLink.send("UKPREF " + e.getKey() + " " + e.getValue());
		for (var e : ukBinds.entrySet()) if (!UcKeybindsScreen.isGun(e.getKey())) UkLink.send("UKBIND " + e.getKey() + " " + e.getValue());
		sendMusic();
		UcCheats.sendAll();
	}

	/** Low-End PC: everything on the Performance page at its cheapest that still plays well. */
	public static void lowEndPreset() {
		v1Height = 480;
		ukFps = 0;
		effects = 0;
		stainCap = 1500;
		extraGore = false;
		terrainRange = 64;
		lowLatency = false;
	}

	/** The Performance page's defaults. */
	public static void performanceDefaults() {
		v1Height = 720;
		ukFps = 0;
		effects = 2;
		stainCap = BloodStains.MAX;
		extraGore = true;
		terrainRange = 128;
		lockStep = true;
		lowLatency = true;
	}

	/** The fight music, to ULTRAKILL: MUSICOPTS calm=0/1 world=0/1, MUSICMUTE song;song..., YOURS name\u0001file;...,
	 * MUSIC off|random|song key. */
	public static void sendMusic() {
		StringBuilder muted = new StringBuilder();
		for (var e : musicMuted.entrySet()) {
			if (!e.getValue()) continue;
			if (muted.length() > 0) muted.append(';');
			muted.append(e.getKey());
		}
		// the player's own songs, so a random draw can land on one: its name as the picker shows it, and the file
		StringBuilder own = new StringBuilder();
		for (String key : UcMusicScreen.own()) {
			if (own.length() > 0) own.append(';');
			own.append(key).append('\u0001').append(UcMusicScreen.wire(key));
		}
		UkLink.send("MUSICOPTS calm=" + (calmMusic ? 1 : 0) + " world=" + (worldMusic ? 1 : 0));
		UkLink.send("MUSICMUTE " + muted);
		UkLink.send("YOURS " + own);
		UkLink.send("MUSIC " + UcMusicScreen.wire(fightMusic));
	}
}
