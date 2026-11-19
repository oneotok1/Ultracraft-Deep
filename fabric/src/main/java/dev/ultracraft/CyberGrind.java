package dev.ultracraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Cyber Grind, started from a shop's screen: instead of ULTRAKILL's own arena, waves of ULTRAKILL's enemies come
 * for V1, each wave bigger and nastier than the last. A wave is cleared when its last enemy dies; the next comes a few
 * seconds later. With Cyber Grind Arenas on, V1 (and the other V1s by the shop) are taken into the Grind's own arenas
 * (GrindArenas): a few waves in each, then on to the next once it's cleared; the temporary shop in each is the way out.
 * Otherwise the waves come round the shop it was started from. The run ends when V1 dies, leaves (80 blocks from the
 * shop, or the arenas), turns back into Steve, or presses Leave on a shop's screen. The best wave is kept. Runs on the server thread (ULTRAKILL's messages come
 * in on the client thread and are handed over).
 */
final class CyberGrind {
	/** An enemy, what it costs out of a wave's budget, the first wave it can come in, whether it flies. */
	private record Kind(String type, int cost, int from, boolean flies) {
		/** ULTRAKILL puts these on a pattern's p tiles (ranged), the rest on its n tiles (melee). */
		boolean ranged() {
			return switch (type) {
				case "Stray", "Schism", "Soldier", "Drone", "Virtue", "MaliciousFace", "Mindflayer", "Turret", "Providence", "Power" -> true;
				default -> false;
			};
		}
	}

	private static final List<Kind> KINDS = List.of(
		new Kind("Filth", 1, 1, false), new Kind("Stray", 2, 1, false), new Kind("Drone", 2, 2, true), new Kind("Schism", 3, 3, false),
		new Kind("Soldier", 3, 4, false), new Kind("Streetcleaner", 5, 5, false), new Kind("Mannequin", 4, 6, false), new Kind("Virtue", 6, 7, true),
		new Kind("Cerberus", 7, 8, false), new Kind("Swordsmachine", 8, 9, false), new Kind("MaliciousFace", 8, 10, true), new Kind("Stalker", 6, 12, false),
		new Kind("Mindflayer", 12, 14, false), new Kind("Gutterman", 12, 16, false), new Kind("Idol", 10, 18, false), new Kind("Power", 18, 22, false));

	private static final double LEAVE = 80.0;
	/** Waves in each arena before the run moves on to the next; every so many waves is a boss. */
	private static final int WAVES_PER_ARENA = 5, BOSS_EVERY = 15;
	/** This wave is a boss (UkBosses' arena fight): it's cleared when the boss is beaten. */
	private static boolean bossWave;
	/** Split waves: how many parts this wave comes in, and which one is on (0 before its first). */
	private static int parts = 1, part;
	/** Split waves: what the whole wave's enemies are worth together, and the experience a whole wave pays (each part
	 * takes a share of both, so parts add up to what one wave would have given). */
	private static int waveBudget, waveXp, waveXpPaid;
	/** Split waves: the option as it stood when this run started, so a change made mid-run waits for the next one. */
	private static boolean splitWaves;

	static volatile boolean running;
	static volatile int wave;
	private static Vec3 center = Vec3.ZERO;
	private static long shopId;
	private static int left;
	/** Ticks until the next wave comes (after one is cleared), or -1 while a wave is on. */
	private static int countdown = -1;
	/** Ticks since the wave started (a wave whose enemies never arrived, or wandered off, is called after a while). */
	private static int waveTicks;
	/** The player who started it (their ULTRAKILL runs the waves; the others see them and can join in). */
	private static java.util.UUID runner;
	private static net.minecraft.server.MinecraftServer server;

	/** In the Grind's own arenas: which one, how many of its waves are cleared, and whether the next is due. */
	private static boolean arenaMode, nextArenaDue;
	private static int arenaIndex, wavesHere;
	private static GrindArenas.Built arena;
	/** The wave's jump pads went to the party's ULTRAKILLs (they're sent once the columns stop moving). */
	private static boolean padsSent;
	/** What a cleared wave hands out half a second later: the heal lands once the wave's last enemy is really gone,
	 * so it is not undone by whatever was still in the air when it died. */
	private static final Map<UUID, Integer> healAt = new HashMap<>();

	/** This run's arenas, shuffled: each run starts somewhere new and goes through all of them before any comes back. */
	private static final List<Integer> order = new ArrayList<>();
	private static int orderPos;
	/** Who came along, and where each goes back to. */
	private record Return(ResourceKey<Level> level, Vec3 at, float yaw, float pitch) {}
	private static final Map<UUID, Return> party = new HashMap<>();
	/** Where a run round a shop is (its dimension). */
	private static ResourceKey<Level> runLevel = Level.OVERWORLD;

	private CyberGrind() {}

	static boolean isRunner(ServerPlayer sp) {
		return running && runner != null && runner.equals(sp.getUUID());
	}

	/** Where a downed player's revive marker goes when they fell off the arenas: the arena's spawn, so the marker (and
	 * whoever comes back after a wipe) lands inside the Grind, not at the bottom of the fall. */
	static Vec3 markerSpot(ServerPlayer sp) {
		if (!running || !arenaMode || arena == null || sp.level().dimension() != GrindArenas.DIMENSION) return null;
		return GrindArenas.standing(arena.spawn());
	}

	/** The runner died alone, went back to Steve, or left the arenas: someone else carries the run on, or it ends. */
	static void stopIfRunner(ServerPlayer sp, String why) {
		if (isRunner(sp) && !handOff(sp, why)) stop(sp, why);
	}

	/** The runner left the game: someone else carries the run on, or it ends. */
	static void runnerLeft(ServerPlayer sp) {
		if (!isRunner(sp)) return;
		party.remove(sp.getUUID());
		if (!handOff(sp, sp.getName().getString() + " left")) stop(null, "the player left");
	}

	/**
	 * The waves live in the runner's ULTRAKILL: with the runner gone, another V1 of the party takes over, and the wave
	 * that was on starts over from theirs. Returns false if nobody can.
	 */
	private static boolean handOff(ServerPlayer old, String why) {
		if (!running || !arenaMode || server == null) return false;
		ServerPlayer next = null;
		for (UUID id : party.keySet()) {
			if (id.equals(old.getUUID())) continue;
			ServerPlayer o = server.getPlayerList().getPlayer(id);
			if (o != null && o.isAlive() && UcNet.isV1(o) && !BossParty.isDown(o) && o.level().dimension() == GrindArenas.DIMENSION) {
				next = o;
				break;
			}
		}
		if (next == null) return false;
		// the old runner's enemies (and a boss wave's boss) went with them
		if (server.getPlayerList().getPlayer(old.getUUID()) != null) UcNet.send(old, "GRINDCLEAR");
		if (bossWave) {
			bossWave = false;
			if (UkBosses.busy()) UkBosses.stop(old, "the Cyber Grind moved on");
		}
		runner = next.getUUID();
		// the wave starts over from theirs: its parts come again from the first
		if (countdown < 0) wave = Math.max(0, wave - 1);
		// part = parts: the countdown goes to startWave (a whole wave from its first part, with its budget worked
		// out for this runner), not to spawnPart, which would bring a part of the old runner's split wave instead
		part = 1;
		parts = 1;
		left = 0;
		countdown = 100;
		hud(next.getName().getString() + " CARRIES THE RUN ON");
		org.slf4j.LoggerFactory.getLogger("ultracraft").info("Cyber Grind: {} ({}), {} runs it now", why, old.getName().getString(), next.getName().getString());
		sendState();
		return true;
	}

	/** Whether this player is in the run going on: its party in the arenas, or a V1 fighting by its shop. */
	static boolean inRun(ServerPlayer sp) {
		if (!running) return false;
		if (arenaMode) return party.containsKey(sp.getUUID()) && sp.level().dimension() == GrindArenas.DIMENSION;
		return UcNet.isV1(sp) && sp.level().dimension() == runLevel && sp.position().distanceTo(center) < LEAVE;
	}

	/** Whether the run going on is in the Grind's own arenas (anyone can join it from anywhere). */
	static boolean inArenas() {
		return running && arenaMode;
	}

	/** Whether this player is in a run in the Grind's own arenas (dying there ends the run, it doesn't kill). */
	static boolean inArenaRun(ServerPlayer sp) {
		return arenaMode && inRun(sp);
	}

	/** How many of the run's V1s are on their feet (the waves grow with them). */
	private static int fighters() {
		if (server == null) return 1;
		int n = 0;
		for (ServerPlayer o : server.getPlayerList().getPlayers()) if (inRun(o) && o.isAlive() && UcNet.isV1(o) && !BossParty.isDown(o)) n++;
		return Math.max(1, n);
	}

	/**
	 * Everyone in an arena run is down (the last one just died): nobody dies for it, the run is over and they all go
	 * back where they came from.
	 */
	static void wipe(ServerPlayer last) {
		BossParty.standAll(last.level().getServer());
		UcNet.send(last, "RESPAWN");
		last.setHealth(last.getMaxHealth());
		stop(null, "everyone went down");
	}

	/** Shop: someone not in the arena run goes in, with them, from where they stand. */
	static void join(ServerPlayer sp) {
		ServerLevel level = GrindArenas.level(server);
		if (level == null || arena == null) return;
		if (!UcNet.isV1(sp)) {
			sp.displayClientMessage(Component.translatable("Become V1 to join the Cyber Grind."), true);
			return;
		}
		party.put(sp.getUUID(), new Return(sp.level().dimension(), sp.position(), sp.getYRot(), sp.getXRot()));
		Vec3 to = arena.spawn();
		sp.teleportTo(level, to.x, to.y, to.z, Set.of(), sp.getYRot(), 0f, true);
		sp.fallDistance = 0;
		UcNet.send(sp, "SKY " + GrindArenas.sky(arenaIndex, server.overworld().getRandom()));
		sp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 15));
		sp.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("WAVE " + wave + "  -  " + arena.def().title()).withStyle(ChatFormatting.GRAY)));
		sp.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("THE CYBER GRIND").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
		UcNet.send(sp, GrindArenas.padsMessage());
		hud(sp.getName().getString() + " JOINED THE RUN");
		sendState();
	}

	/** Shop: a party member (not the runner) leaves on their own; the run goes on without them. */
	/**
	 * /uc grind leave: out of the run, back where they came from. The runner hands it on to someone still in it (or,
	 * alone, ends it).
	 */
	static boolean leaveRun(ServerPlayer sp) {
		if (!running || !arenaMode || !party.containsKey(sp.getUUID())) return false;
		if (isRunner(sp) && !handOff(sp, "left")) stop(sp, "left");
		else leave(sp);
		return true;
	}

	private static void leave(ServerPlayer sp) {
		// down in it: up again on the way out
		BossParty.standUp(sp);
		Return r = party.remove(sp.getUUID());
		UcNet.send(sp, "SKY -");
		UcNet.send(sp, "PADS");
		// out of the arenas: the Grind's music is theirs no longer, whether or not the run goes on for the others
		UcNet.send(sp, "GRINDMUSIC 0");
		if (r != null && server != null) {
			ServerLevel back = server.getLevel(r.level());
			if (back == null) back = server.overworld();
			sp.teleportTo(back, r.at().x, r.at().y, r.at().z, Set.of(), r.yaw(), r.pitch(), true);
			sp.fallDistance = 0;
		}
		sp.displayClientMessage(Component.translatable("You left the Cyber Grind at wave %s; it goes on without you.", wave), false);
		hud(sp.getName().getString() + " LEFT THE RUN");
		sendState();
	}

	/** For the debug commands: the run as the server has it. */
	static String debugInfo() {
		ServerPlayer r = runnerPlayer();
		StringBuilder sb = new StringBuilder("running=" + running + " arenas=" + arenaMode + " wave=" + wave + " left=" + left + " countdown=" + countdown
			+ " runner=" + (r != null ? r.getName().getString() : "-") + " fighters=" + fighters() + " party=");
		if (server != null)
			for (ServerPlayer o : server.getPlayerList().getPlayers())
				if (party.containsKey(o.getUUID())) sb.append(o.getName().getString()).append(BossParty.isDown(o) ? "(down)" : "").append(',');
		return sb.toString();
	}

	/** Every server tick: the heals a cleared wave put off, once their moment comes. */
	static void flushHeals() {
		if (healAt.isEmpty()) return;
		int now = ServerOps.ticks();
		for (java.util.Iterator<Map.Entry<UUID, Integer>> it = healAt.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<UUID, Integer> e = it.next();
			if (e.getValue() > now) continue;
			it.remove();
			ServerPlayer o = server != null ? server.getPlayerList().getPlayer(e.getKey()) : null;
			if (o == null || !o.isAlive()) continue;
			o.setHealth(o.getMaxHealth());
			UcNet.send(o, "FULLHEAL");
			UcNet.send(o, "GRINDRESTORE");
		}
	}

	/** The world closed. */
	static void reset() {
		// before the server goes: the music ends with the run
		sendParty("GRINDMUSIC 0");
		healAt.clear();
		running = false;
		runner = null;
		server = null;
		arenaMode = false;
		nextArenaDue = false;
		bossWave = false;
		arena = null;
		// the split-wave state goes with the run: a countdown or a part left over would start the next run mid-wave
		part = 1;
		parts = 1;
		countdown = -1;
		padsSent = false;
		GrindArenas.stopped();
		party.clear();
	}

	/** One message to every V1 in the run. */
	private static void sendParty(String msg) {
		if (server == null) return;
		for (UUID id : party.keySet()) {
			ServerPlayer o = server.getPlayerList().getPlayer(id);
			if (o != null) UcNet.send(o, msg);
		}
	}

	private static ServerPlayer runnerPlayer() {
		return server == null || runner == null ? null : server.getPlayerList().getPlayer(runner);
	}

	/**
	 * GRIND id from a shop's screen: start a run around that shop, or, with one going on: the runner ends it, someone
	 * else in it leaves it, someone not in it joins it.
	 */
	static void toggle(ServerPlayer sp, long id) {
		if (running) {
			if (isRunner(sp)) stop(sp, "left");
			else if (arenaMode && party.containsKey(sp.getUUID())) leave(sp);
			else if (arenaMode) join(sp);
			else sp.displayClientMessage(Component.translatable("The Cyber Grind is on around a shop: fight there with them."), true);
			return;
		}
		if (UkBosses.busy()) {
			sp.displayClientMessage(Component.translatable("Not now: a boss is coming for you."), true);
			return;
		}
		BlockPos anchor = BlockPos.of(id);
		var state = sp.level().getBlockState(anchor);
		if (!state.is(UltracraftCommon.UK_SHOP)) return;
		Direction f = state.getValue(UkShopBlock.FACING), right = UkShopBlock.right(f);
		// the arena: the open ground in front of the screen
		center = new Vec3(anchor.getX() + 0.5 + 0.5 * right.getStepX() + f.getStepX() * 6, anchor.getY(), anchor.getZ() + 0.5 + 0.5 * right.getStepZ() + f.getStepZ() * 6);
		shopId = id;
		runner = sp.getUUID();
		server = sp.level().getServer();
		runLevel = sp.level().dimension();
		running = true;
		splitWaves = UltracraftConfig.grindSubWaves;
		wave = 0;
		left = 0;
		countdown = 60;
		arenaMode = false;
		nextArenaDue = false;
		party.clear();
		if (UltracraftConfig.grindArenas && sp.level().dimension() != GrindArenas.DIMENSION && GrindArenas.level(server) != null) {
			// into the Grind's own arenas, with every V1 standing by the shop
			arenaMode = true;
			for (ServerPlayer o : server.getPlayerList().getPlayers()) {
				if (o == sp || (UcNet.isV1(o) && o.level() == sp.level() && o.position().distanceTo(center) < 16)) {
					party.put(o.getUUID(), new Return(o.level().dimension(), o.position(), o.getYRot(), o.getXRot()));
				}
			}
			hud("THE CYBER GRIND");
			shuffle(0);
			enterArena(order.get(0));
			sendState();
			return;
		}
		hud("THE CYBER GRIND");
		sp.displayClientMessage(Component.translatable("The Cyber Grind: waves of enemies around this shop. Dying or leaving ends it."), true);
		sendState();
	}

	/** /uc grind start or arena n: a run in the Grind's arenas from arena index on (-1: any), for this V1 alone. */
	static boolean startArenas(ServerPlayer sp, int index) {
		return startArenas(sp, index, 0);
	}

	/**
	 * The same, from a wave on: the run starts there instead of at the first wave (the waves before it pay nothing,
	 * so a run jumped into the middle of is not worth more than one fought up to there).
	 */
	static boolean startArenas(ServerPlayer sp, int index, int fromWave) {
		if (running || !UcNet.isV1(sp)) return false;
		// the same refusal the shop gives: a boss on its way would fight the run's own waves
		if (UkBosses.busy()) {
			sp.displayClientMessage(Component.translatable("Not now: a boss is coming for you."), true);
			return false;
		}
		server = sp.level().getServer();
		if (GrindArenas.level(server) == null) return false;
		runner = sp.getUUID();
		runLevel = GrindArenas.DIMENSION;
		running = true;
		splitWaves = UltracraftConfig.grindSubWaves;
		wave = Math.max(0, fromWave - 1);
		left = 0;
		arenaMode = true;
		nextArenaDue = false;
		party.clear();
		party.put(sp.getUUID(), new Return(sp.level().dimension(), sp.position(), sp.getYRot(), sp.getXRot()));
		hud("THE CYBER GRIND");
		// the Cyber Grind's own look first, as ULTRAKILL has it (or the one asked for)
		shuffle(index < 0 ? 0 : Math.floorMod(index, GrindArenas.ARENAS.size()));
		enterArena(order.get(0));
		sendState();
		return true;
	}

	/** A new order of arenas for the run, first first (or any, for -1). */
	private static void shuffle(int first) {
		order.clear();
		// only the looks the player left on, in ULTRAKILL's own order; a shuffled run takes them in any order
		order.addAll(GrindStyleRules.looksOn());
		if (UltracraftConfig.grindShuffle)
			java.util.Collections.shuffle(order, new java.util.Random(server.overworld().getRandom().nextLong()));
		if (first >= 0) {
			order.remove(Integer.valueOf(first));
			order.add(0, first);
		}
		orderPos = 0;
	}

	/** The arena after this one: the next in the order, or, once all have been, a new order (not this one again). */
	private static int nextArena(boolean take) {
		if (orderPos + 1 < order.size()) {
			if (take) orderPos++;
			return order.get(take ? orderPos : orderPos + 1);
		}
		if (!take) return -1;
		int last = arenaIndex;
		shuffle(-1);
		if (order.get(0) == last) java.util.Collections.swap(order, 0, order.size() - 1);
		return order.get(0);
	}

	/**
	 * Look index on the grid: the first time in a run the grid is built fresh with the party on it; after that it only
	 * takes on the new look (its blocks and sky), the party staying where they are. Its next wave after a few seconds.
	 */
	private static void enterArena(int index) {
		ServerLevel level = GrindArenas.level(server);
		if (level == null) return;
		boolean first = arena == null;
		arenaIndex = index;
		wavesHere = 0;
		RandomSource random = server.overworld().getRandom();
		arena = first ? GrindArenas.build(level, index, random.nextLong()) : GrindArenas.retheme(index);
		// the music from the moment the grid takes its new shape, as ULTRAKILL opens a level with its song;
		// a later arena keeps the run's song going, only the first arena starts it
		if (first) sendParty("GRINDMUSIC 1");
		center = arena.center();
		shopId = arena.shop() != null ? arena.shop().asLong() : 0L;
		countdown = 100;
		Vec3 to = arena.spawn();
		float yaw = (float) Math.toDegrees(Math.atan2(-(center.x - to.x), center.z - to.z));
		for (UUID id : party.keySet()) {
			ServerPlayer o = server.getPlayerList().getPlayer(id);
			if (o == null || !o.isAlive()) continue;
			if (first) {
				o.teleportTo(level, to.x, to.y, to.z, Set.of(), yaw, 0f, true);
				o.fallDistance = 0;
			}
			// the arena's name, big, as ULTRAKILL opens a level
			o.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 15));
			o.connection.send(new ClientboundSetSubtitleTextPacket(first ? Component.translatable("THE CYBER GRIND") : Component.translatable("WAVE %s", wave + 1)
				.withStyle(ChatFormatting.GRAY)));
			o.connection.send(new ClientboundSetTitleTextPacket(Component.literal(arena.def().title()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
			if (first) o.displayClientMessage(Component.translatable("Every wave the grid shifts to a new pattern. Leave the Cyber Grind from its shop, on the ledge to the %s (under the column of lights).", GrindArenas.direction(arena)).withStyle(ChatFormatting.GRAY), false);
		}
		hud(arena.def().title());
		// ULTRAKILL's own sky over it
		String sky = "SKY " + GrindArenas.sky(index, random);
		for (UUID id : party.keySet()) {
			ServerPlayer o = server.getPlayerList().getPlayer(id);
			if (o != null) UcNet.send(o, sky);
		}
		org.slf4j.LoggerFactory.getLogger("ultracraft").info("Cyber Grind arena {} ({}), shop at {}", index + 1, arena.def().title(), arena.shop());
	}

	/** Every 10 ticks while V1 is active. */
	static void tick(ServerPlayer sp) {
		if (!running) return;
		if (arenaMode) {
			if (sp.level().dimension() != GrindArenas.DIMENSION) {
				stopIfRunner(sp, "left the arenas");
				return;
			}
			// off the edge: with void death on, falling kills like one of ULTRAKILL's pits (the marker goes to the
			// arena, not the fall); otherwise back onto the arena, as ULTRAKILL puts V1 back after a fall
			boolean voidDeath = UltracraftConfig.grindVoidDeath;
			for (UUID id : party.keySet()) {
				ServerPlayer o = server.getPlayerList().getPlayer(id);
				if (o != null && o.isAlive() && o.level().dimension() == GrindArenas.DIMENSION && o.getY() < GrindArenas.voidY()) {
					if (voidDeath) {
						UcNet.send(o, "HURT 0 void");
					} else {
						Vec3 to = GrindArenas.standing(arena.spawn());
						o.teleportTo(o.level(), to.x, to.y, to.z, Set.of(), o.getYRot(), o.getXRot(), true);
						o.fallDistance = 0;
					}
				}
			}
		} else if (sp.position().distanceTo(center) > LEAVE || !sp.level().getBlockState(BlockPos.of(shopId)).is(UltracraftCommon.UK_SHOP)) {
			stop(sp, "left");
			return;
		}
		// the wave's jump pads, once the columns are where they're going
		if (arenaMode && !padsSent && !GrindArenas.moving()) {
			padsSent = true;
			sendParty(GrindArenas.padsMessage());
		}
		if (countdown >= 0) {
			// the next wave waits for the grid to settle
			if (arenaMode && GrindArenas.moving() && countdown <= 10) return;
			countdown -= 10;
			if (countdown < 0) {
				if (nextArenaDue) {
					// this arena is done: on to the next
					nextArenaDue = false;
					enterArena(nextArena(true));
				} else if (part < parts) {
					// a part of this wave is still to come: the wave itself goes on
					spawnPart(sp, sp.level(), sp.level().getRandom(), fighters());
				} else {
					startWave(sp);
				}
			}
			return;
		}
		waveTicks += 10;
		if (bossWave) {
			// the boss went away without being beaten (it lost V1, got bored): the wave's over all the same
			if (!UkBosses.busy()) {
				bossWave = false;
				cleared(sp);
			}
			return;
		}
		// stragglers stuck somewhere they can't reach V1: after two minutes the wave is called
		if (left <= 0 || waveTicks > 2400) cleared(sp);
	}

	private static void startWave(ServerPlayer sp) {
		wave++;
		waveTicks = 0;
		ServerLevel level = sp.level();
		RandomSource random = level.getRandom();
		if (wave % BOSS_EVERY == 0 && bossWave(sp, level, random)) return;
		// the budget grows with every wave (and with every V1 fighting it); the biggest enemies come in later
		int fighters = fighters();
		waveBudget = Math.round((4 + wave * 3 + wave * wave / 4) * (1f + 0.6f * (fighters - 1)));
		// split waves: from a boss wave on, the next waves come in more parts (2 up to the second boss, then 3, then 4)
		parts = 1;
		if (splitWaves) parts = Math.min(4, 1 + (wave - 1) / BOSS_EVERY);
		part = 0;
		waveXpPaid = 0;
		waveXp = 5 + wave * 3;
		spawnPart(sp, level, random, fighters);
	}

	/** Jump to a wave by number: the one on is called off (nothing pays out for it), and the one asked for starts at
	 * once, as if the run had got there. For trying out the later waves without grinding up to them. */
	static boolean jumpTo(ServerPlayer sp, int target) {
		if (!running || target < 1) return false;
		ServerPlayer who = runnerPlayer();
		if (who == null) return false;
		// the enemies of the wave being skipped go, wherever they are
		for (ServerPlayer o : sp.level().getServer().getPlayerList().getPlayers()) {
			if (o == sp || (UcNet.isV1(o) && o.level() == sp.level() && o.position().distanceTo(center) < LEAVE + 20)) UcNet.send(o, "GRINDCLEAR");
		}
		if (bossWave && UkBosses.busy()) UkBosses.stop(who, "the Cyber Grind moved on");
		bossWave = false;
		left = 0;
		countdown = -1;
		wave = target - 1;
		spawnPartReset();
		startWave(who);
		return true;
	}

	/** The parts of the wave that is on: cleared before a wave asked for starts. */
	private static void spawnPartReset() {
		parts = 1;
		part = 0;
		waveXpPaid = 0;
	}

	/**
	 * One part of the wave. Every part comes in at three fifths of the whole wave, not a share of it: a split wave is
	 * longer and each part is a wave of its own, only a lighter one, so the number of V1s in front of you grows with
	 * the wave but slower than it would unsplit. A part keeps at least a tenth of its budget for light enemies, so
	 * that the hard ones alone never fill it; the ground stays where it is, only a whole wave shifts the pattern.
	 */
	private static void spawnPart(ServerPlayer sp, ServerLevel level, RandomSource random, int fighters) {
		part++;
		waveTicks = 0;
		int budget = part == 1 || parts == 1 ? waveBudget : Math.max(1, Math.round(waveBudget * 0.6f));
		int most = Math.max(1, Math.round((4 + wave * 2) * (1f + 0.5f * (fighters - 1)) * 0.6f));
		// at least a tenth of the part's budget goes to the lightest enemies, whatever the hard ones would take
		int lightReserve = Math.round(budget * 0.1f);
		List<Kind> spawn = new ArrayList<>();
		// how many of each the wave may hold, as the Cyber Grind caps its rarer enemies (EndlessGrid's
		// CapUncommonsAmount): so many by this wave, and never more than that however far in
		Map<String, Integer> room = new HashMap<>();
		int guard = 0;
		while (budget > 0 && spawn.size() < most && guard++ < 400) {
			int free = budget - lightReserve;
			List<Kind> can = new ArrayList<>();
			for (Kind k : KINDS) {
				if (k.from > wave || k.cost > budget || (spawn.isEmpty() && k.cost > free)) continue;
				if (room.computeIfAbsent(k.type, t -> capped(k, wave)) <= 0) continue;
				can.add(k);
			}
			if (can.isEmpty()) {
				// only the reserve is left: spend it on the lightest the wave allows
				for (Kind k : KINDS) if (k.from <= wave && k.cost <= budget) can.add(k);
				if (can.isEmpty()) break;
			}
			// the newest enemies are the likeliest
			Kind k = can.get(Math.max(0, can.size() - 1 - (int) Math.floor(Math.abs(random.nextGaussian()) * can.size() / 2.0)));
			spawn.add(k);
			room.merge(k.type, -1, Integer::sum);
			budget -= k.cost;
			lightReserve = Math.max(0, lightReserve - k.cost);
		}
		left = 0;
		StringBuilder log = new StringBuilder();
		for (Kind k : spawn) {
			Vec3 at = arenaMode && arena != null ? GrindArenas.enemySpot(random, k.ranged(), sp.position()) : spot(level, random);
			log.append(String.format(Locale.ROOT, " %s@%.0f,%.0f,%.0f", k.type, at.x, at.y, at.z));
			double y = at.y + (k.flies ? 3.0 + random.nextInt(3) : 0.0);
			UcNet.send(sp, String.format(Locale.ROOT, "SPAWNAT %s %.2f %.2f %.2f 2", k.type, at.x, y, at.z));
			left++;
		}
		org.slf4j.LoggerFactory.getLogger("ultracraft").info("Cyber Grind wave {}{} ({} fighting):{}",
			wave, parts > 1 ? " part " + part + "/" + parts : "", fighters, log);
		hud("WAVE " + wave + (parts > 1 ? String.format(Locale.ROOT, "  (%d/%d)", part, parts) : ""));
		sendState();
	}

	/**
	 * How many of one kind a wave may hold. The Cyber Grind's rarer enemies come so many by the wave reached and no
	 * more than a hard cap (EndlessGrid's CapUncommonsAmount); every other kind is left to the budget alone, which is
	 * what keeps the light ones filling a wave.
	 */
	private static int capped(Kind k, int w) {
		return switch (k.type) {
			case "Stalker" -> Math.min(w / 8, 3);
			case "Idol" -> Math.min(w / 8, 5);
			case "Gutterman" -> Math.min(w / 15, 5);
			case "Virtue" -> Math.min(w / 5, 8);
			default -> Integer.MAX_VALUE;
		};
	}

	/**
	 * Somewhere around the arena an enemy can stand, on the ground: 8 to 24 blocks from the middle round a shop,
	 * anywhere but the very edge in one of the Grind's arenas.
	 */
	private static Vec3 spot(ServerLevel level, RandomSource random) {
		double near = arenaMode ? 4.0 : 8.0, far = arenaMode && arena != null ? Math.max(8.0, arena.r() - 4.0) : 24.0;
		for (int attempt = 0; attempt < 40; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2.0, dist = near + random.nextDouble() * (far - near);
			int x = (int) Math.floor(center.x + Math.cos(angle) * dist), z = (int) Math.floor(center.z + Math.sin(angle) * dist);
			BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, (int) Math.floor(center.y) + (arenaMode ? 3 : 6), z);
			for (int y = m.getY(); y > center.y - 10; y--) {
				m.setY(y);
				if (!level.getBlockState(m).isFaceSturdy(level, m, Direction.UP)) continue;
				BlockPos feet = m.above();
				double room = arenaMode ? 1.0 : 0.0;
				if (level.noCollision(new AABB(feet.getX() + 0.1 - room, feet.getY(), feet.getZ() + 0.1 - room, feet.getX() + 0.9 + room, feet.getY() + 3.0, feet.getZ() + 0.9 + room))
					&& level.getFluidState(feet).isEmpty()) {
					return new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
				}
				break;
			}
		}
		return center;
	}

	/** Every 15th wave: a boss, harder the further in (tier 1 at wave 15, up to 5), with the arena's theme. */
	private static boolean bossWave(ServerPlayer sp, ServerLevel level, RandomSource random) {
		if (UkBosses.busy()) return false;
		int tier = Math.min(5, wave / BOSS_EVERY);
		List<String> keys = new ArrayList<>();
		for (int t = tier; t >= 1 && keys.isEmpty(); t--) for (UkBosses.Boss b : UkBosses.ROSTER) if (b.tier() == t) keys.add(b.key());
		if (keys.isEmpty()) return false;
		String key = keys.get(random.nextInt(keys.size()));
		Vec3 at = arenaMode && arena != null ? GrindArenas.enemySpot(random, false, sp.position()) : spot(level, random);
		String layer = arenaMode && arena != null ? layerKey(arena.def().layer()) : "prelude";
		if (!UkBosses.arena(sp, key, at, layer, () -> bossBeaten(sp))) return false;
		bossWave = true;
		left = 1;
		UkBosses.Boss b = UkBosses.byKey(key);
		hud("WAVE " + wave + ": " + (b != null ? b.name() : key.toUpperCase(Locale.ROOT)));
		sendState();
		return true;
	}

	/** The layer an arena is after, as Arenas knows it (for its boss theme). */
	private static String layerKey(String layer) {
		String k = layer.toLowerCase(Locale.ROOT);
		if (k.startsWith("prime")) return "prime";
		return Arenas.layer(k) != null ? k : "prelude";
	}

	/** The wave's boss is beaten. */
	private static void bossBeaten(ServerPlayer sp) {
		if (!running || !bossWave) return;
		bossWave = false;
		left = 0;
		ServerPlayer who = runnerPlayer();
		cleared(who != null ? who : sp);
	}

	/** UKDEAD ... 1: one of the wave's enemies died. */
	static void died(ServerPlayer sp) {
		if (!isRunner(sp) || countdown >= 0) return;
		left--;
		if (left <= 0) cleared(sp);
	}

	private static void cleared(ServerPlayer sp) {
		if (countdown >= 0) return;
		// a part of the wave is done, the wave is not: the next part comes a moment later, the ground stays as it is,
		// and nothing pays out until the wave is whole (a part is not a place to farm, nor to heal and recharge) --
		// only the experience is paid per part, so that the parts together pay what one wave would have
		if (part < parts) {
			// whoever went down in it gets back up
			BossParty.reviveAll();
			int share = Math.max(1, waveXp / parts);
			ExperienceOrb.award(sp.level(), sp.position(), share);
			waveXpPaid += share;
			collectDrops(sp);
			// the part is done, the wave is not: say so, and say how much of the wave is left to come
			hud(String.format(Locale.ROOT, "WAVE %d  (%d/%d) CLEARED", wave, part, parts));
			countdown = 30;
			return;
		}
		// a cleared wave pays out, more the further in: experience, and P on top of the style it took
		ExperienceOrb.award(sp.level(), sp.position(), Math.max(1, waveXp - waveXpPaid));
		int prize = 250 * wave;
		// everyone fighting it is paid
		for (ServerPlayer o : sp.level().getServer().getPlayerList().getPlayers()) {
			if (o == sp || (UcNet.isV1(o) && o.level() == sp.level() && o.position().distanceTo(center) < LEAVE + 20)) {
				UkProgress.get(o).award(prize);
				// as the Cyber Grind does: every cleared wave, V1 whole again (its own health, stamina and charges) -
				// half a second later, once the wave's last enemy is really gone, so nothing still in the air undoes it
				healAt.put(o.getUUID(), ServerOps.ticks() + 10);
				// and nothing the wave left in the air outlives it
				UcNet.send(o, "CLEARSHOTS");
			}
		}
		GrindRecord.reached(sp, wave);
		// what the wave dropped, often inside the columns that just moved, goes to the shop's ledge while the grid
		// settles, so it can be picked up before the next wave
		collectDrops(sp);
		UcNet.send(sp, "GRINDCLEAR");
		// as ULTRAKILL does: every cleared wave, the grid slides into the next pattern (its pads go until it's there)
		String pattern = arenaMode ? GrindArenas.nextPattern(wave + 1) : null;
		if (pattern != null) {
			padsSent = false;
			sendParty("PADS");
		}
		// whoever went down in it gets back up
		BossParty.reviveAll();
		countdown = 100;
		if (arenaMode && ++wavesHere >= WAVES_PER_ARENA) {
			// the arena is cleared: the next one, once the party has had a breather
			nextArenaDue = true;
			countdown = 140;
			int next = nextArena(false);
			hud(next < 0 ? String.format(Locale.ROOT, "WAVE %d CLEARED  +%,d <color=#FF4343>P</color>", wave, prize)
				: String.format(Locale.ROOT, "WAVE %d CLEARED  +%,d <color=#FF4343>P</color>  -  NEXT: %s", wave, prize, GrindArenas.def(next).title()));
		} else {
			hud(String.format(Locale.ROOT, "WAVE %d CLEARED  +%,d <color=#FF4343>P</color>", wave, prize) + (pattern != null ? "  -  " + pattern : ""));
		}
		sendState();
	}

	/** The items and experience the wave dropped, moved to the shop's ledge (the little platform by the terminal)
	 * before the next wave: they often sit inside the columns, which move through where they lie. */
	private static void collectDrops(ServerPlayer sp) {
		if (!arenaMode) return;
		ServerLevel level = sp.level();
		if (level.dimension() != GrindArenas.DIMENSION) return;
		Vec3 at = GrindArenas.ledgeAnchor();
		if (at == null) return;
		int moved = moveDrops(level, level, at.x, at.y, at.z);
		if (moved > 0) {
			// the actionbar, over the wave's own broadcast: it is a note about this wave, and it goes when the next
			// thing the HUD says does
			sp.displayClientMessage(Component.translatable("The wave's drops were moved to the shop's ledge."), true);
			org.slf4j.LoggerFactory.getLogger("ultracraft").info("Cyber Grind: {} drop(s) moved to the shop's ledge", moved);
		}
	}

	/** What the run left lying on the grid: its items and its experience orbs, to (x, y, z) in the given level. */
	private static int moveDrops(ServerLevel from, ServerLevel to, double x, double y, double z) {
		if (from == null || to == null) return 0;
		AABB box = new AABB(GrindArenas.OX - GrindArenas.HALF - 4, GrindArenas.Y - 20, GrindArenas.OZ - GrindArenas.HALF - 4,
			GrindArenas.OX + GrindArenas.HALF + 4, GrindArenas.Y + 40, GrindArenas.OZ + GrindArenas.HALF + 12);
		int moved = 0;
		// what already lies at the target is left alone: moving it again would only reset its pickup delay (and make
		// a wave that dropped nothing look as if it had)
		double clear = 4.0;
		for (ItemEntity item : from.getEntitiesOfClass(ItemEntity.class, box)) {
			if (item.isRemoved()) continue;
			if (item.position().distanceToSqr(x, y, z) < clear * clear) continue;
			item.teleportTo(to, x, y, z, Set.of(), item.getYRot(), item.getXRot(), false);
			item.setDefaultPickUpDelay();
			moved++;
		}
		for (ExperienceOrb orb : from.getEntitiesOfClass(ExperienceOrb.class, box)) {
			if (orb.isRemoved()) continue;
			if (orb.position().distanceToSqr(x, y, z) < clear * clear) continue;
			orb.teleportTo(to, x, y, z, Set.of(), orb.getYRot(), orb.getXRot(), false);
			moved++;
		}
		return moved;
	}

	/** The run is over: what it left on the grid goes to where its V1 comes back out, so a death or a leave does not
	 * strand it in the Grind's own dimension. */
	private static void sendDropsHome(ServerPlayer owner) {
		if (server == null) return;
		ServerPlayer to = owner;
		if (to == null || !party.containsKey(to.getUUID())) {
			to = null;
			for (UUID id : party.keySet()) {
				ServerPlayer o = server.getPlayerList().getPlayer(id);
				if (o != null) {
					to = o;
					break;
				}
			}
		}
		if (to == null) return;
		// where they came in: the same spot leaveArenas puts them back on
		Return r = party.get(to.getUUID());
		if (r == null) return;
		Vec3 at = r.at();
		ServerLevel back = server.getLevel(r.level());
		if (back == null) back = server.overworld();
		int moved = moveDrops(GrindArenas.level(server), back, at.x, at.y, at.z);
		if (moved > 0) to.displayClientMessage(Component.translatable("What the run left behind waits where you came in."), false);
	}

	/** The run is over: V1 died, left, became Steve, or pressed Leave. */
	static void stop(ServerPlayer sp, String why) {
		if (!running) return;
		// the runner owns the run's record and its clean-up, whoever asked for it: a teammate pressing Leave must not
		// take the wave's enemies and the boss away from the runner's game
		ServerPlayer owner = runnerPlayer();
		if (owner == null) owner = sp;
		running = false;
		if (bossWave && UkBosses.busy() && owner != null) UkBosses.stop(owner, "the Cyber Grind is over");
		bossWave = false;
		int reached = Math.max(0, countdown >= 0 ? wave : wave - 1);
		GrindRecord.reached(owner, reached);
		if (owner != null) UcNet.send(owner, "GRINDCLEAR");
		hud("THE CYBER GRIND IS OVER: WAVE " + wave);
		// the broadcast says it is over; the chat line says how it went and how the run stands
		if (sp != null) {
			sp.displayClientMessage(Component.translatable("Wave %s, best %s (%s).", wave, GrindRecord.best(sp), why), false);
		}
		// what the run left on the grid goes back with whoever ran it: dying or leaving would otherwise leave it in
		// the void dimension, where nobody comes back for it
		if (arenaMode) sendDropsHome(owner);
		// before leaveArenas: it empties the party, and the music would then be told to stop for nobody
		sendParty("GRINDMUSIC 0");
		if (arenaMode) leaveArenas();
		parts = 1;
		part = 0;
		sendState();
		runner = null;
	}
	/**
	 * A player joining in the Grind's arenas with no run of theirs going on there (they left mid-run, or the world
	 * closed): out to the world's spawn, not left in an empty arena over the void.
	 */
	static void joined(ServerPlayer sp) {
		if (sp.level().dimension() != GrindArenas.DIMENSION) return;
		if (running && arenaMode && party.containsKey(sp.getUUID())) return;
		if (BossArenas.inParty(sp.getUUID()) && UkBosses.fighting()) return;
		var server = sp.level().getServer();
		var spawn = server.getRespawnData();
		ServerLevel to = server.getLevel(spawn.globalPos().dimension());
		if (to == null) to = server.overworld();
		var pos = spawn.globalPos().pos();
		int y = to.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
		sp.teleportTo(to, pos.getX() + 0.5, Math.max(y, pos.getY()), pos.getZ() + 0.5, Set.of(), spawn.yaw(), 0f, true);
		sp.fallDistance = 0;
	}

	/** Back out of the arenas: the temporary shop goes, and everyone still in there goes back where they came from. */
	private static void leaveArenas() {
		arenaMode = false;
		nextArenaDue = false;
		if (server == null) return;
		ServerLevel level = GrindArenas.level(server);
		if (arena != null && arena.shop() != null) GrindArenas.removeShop(level, arena.shop(), arena.shopFacing());
		arena = null;
		for (Map.Entry<UUID, Return> e : party.entrySet()) {
			ServerPlayer o = server.getPlayerList().getPlayer(e.getKey());
			if (o != null) {
				UcNet.send(o, "SKY -");
				UcNet.send(o, "PADS");
			}
			if (o == null || !o.isAlive() || o.level().dimension() != GrindArenas.DIMENSION) continue;
			Return r = e.getValue();
			ServerLevel back = server.getLevel(r.level());
			if (back == null) back = server.overworld();
			o.teleportTo(back, r.at().x, r.at().y, r.at().z, Set.of(), r.yaw(), r.pitch(), true);
			o.fallDistance = 0;
		}
		GrindArenas.stopped();
		party.clear();
	}

	/** Its banner for everyone. */
	private static void hud(String text) {
		if (server != null) UcNet.sendAll(server, "GRINDHUD " + text);
	}

	/** GRINDSTATE running wave best spawns in: in, whether this player is in the run (else a shop's button joins it). */
	private static String stateLine(ServerPlayer sp) {
		boolean in = running && (isRunner(sp) || (arenaMode ? party.containsKey(sp.getUUID()) : inRun(sp)));
		return "GRINDSTATE " + (running ? 1 : 0) + " " + wave + " " + GrindRecord.best(sp) + " " + (UltracraftConfig.ukSpawns ? 1 : 0) + " " + (in ? 1 : 0);
	}

	/** Every V1's shop screens hear how the Grind stands. */
	static void sendState() {
		if (server != null) sendStateAll(server);
	}

	static void sendState(ServerPlayer sp) {
		UcNet.send(sp, stateLine(sp));
	}

	static void sendStateAll(net.minecraft.server.MinecraftServer s) {
		for (ServerPlayer sp : s.getPlayerList().getPlayers()) if (UcNet.isV1(sp)) sendState(sp);
	}
}
