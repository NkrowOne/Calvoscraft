package rodaje.servidor;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import rodaje.Reloj;
import rodaje.mixin.PantallaAcceso;
import rodaje.mixin.PantallaBloqueAcceso;

/** Parte del servidor: mueve a los actores, levanta las casas y va al paso que le marca la cámara. */
public final class Estudio implements DedicatedServerModInitializer {
	public static final int PUERTO = Integer.getInteger("rodaje.puerto", 25599);
	private static final Logger LOG = LoggerFactory.getLogger("Rodaje");
	private static final Identifier FINAL = Identifier.fromNamespaceAndPath("rodaje", "final");
	private static final Map<String, Actor> REPARTO = new LinkedHashMap<>();
	private static MinecraftServer servidor;
	private static volatile Plano plano;
	private static CompletableFuture<Void> parar;
	private static int pings;

	@Override
	public void onInitializeServer() {
		ServerTickEvents.END_SERVER_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, FINAL);
		ServerTickEvents.START_SERVER_TICK.register(s -> {
			if (plano != null) {
				plano.antes();
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(FINAL, s -> {
			if (plano != null) {
				plano.tick++;
			}
			if (Reloj.manual()) {
				pings++;
				for (ServerPlayer j : s.getPlayerList().getPlayers()) {
					if (!(j instanceof Actor)) {
						j.connection.send(new ClientboundPingPacket(0x52000000 + pings));
					}
				}
			}
			if (parar != null) {
				Reloj.parar();
				pings = 0;
				parar.complete(null);
				parar = null;
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			servidor = s;
			Reloj.instalar();
			Thread h = new Thread(Estudio::escuchar, "Rodaje");
			h.setDaemon(true);
			h.start();
		});
	}

	private static void escuchar() {
		try (ServerSocket puerta = new ServerSocket(PUERTO, 1, InetAddress.getLoopbackAddress())) {
			LOG.info("Estudio listo en el puerto {}", PUERTO);
			while (true) {
				try (Socket c = puerta.accept()) {
					c.setTcpNoDelay(true);
					BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
					PrintWriter out = new PrintWriter(c.getOutputStream(), true, StandardCharsets.UTF_8);
					for (String l; (l = in.readLine()) != null;) {
						JsonObject o = JsonParser.parseString(l).getAsJsonObject();
						if (o.get("q").getAsString().equals("tic")) {
							Reloj.avanzar(50_000_000L);
							LockSupport.unpark(servidor.getRunningThread());
							continue;
						}
						JsonObject r = new JsonObject();
						try {
							r.add("ok", new Gson().toJsonTree(atender(o)));
						} catch (Throwable e) {
							LOG.error("No se pudo atender {}", l.length() > 300 ? l.substring(0, 300) : l, e);
							r.addProperty("error", String.valueOf(e));
						}
						out.println(r);
					}
				} catch (IOException e) {
					LOG.warn("Se cortó la conexión con la cámara", e);
				} finally {
					Reloj.soltar();
				}
			}
		} catch (IOException e) {
			LOG.error("No se pudo abrir el puerto {}", PUERTO, e);
		}
	}

	private static Object atender(JsonObject o) throws Exception {
		switch (o.get("q").getAsString()) {
			case "cmd" -> {
				return enHilo(() -> {
					List<String> r = new ArrayList<>();
					for (JsonElement e : o.getAsJsonArray("v")) {
						cargar(e.getAsString());
						r.add(mandar(e.getAsString()));
					}
					return r;
				});
			}
			case "reparto" -> {
				return enHilo(() -> {
					int nuevos = 0;
					for (JsonElement e : o.getAsJsonArray("v")) {
						Actor a = REPARTO.get(e.getAsString());
						if (a == null || a.isRemoved()) {
							REPARTO.put(e.getAsString(), Actor.crear(servidor, e.getAsString()));
							nuevos++;
						}
					}
					return nuevos;
				});
			}
			case "plano" -> {
				return enHilo(() -> {
					if (plano != null) {
						plano.recoger();
					}
					plano = null;
					Plano p = new Plano(o.getAsJsonObject("v"));
					p.preparar();
					return p.actores.size();
				});
			}
			case "accion" -> {
				return enHilo(() -> {
					plano = Plano.preparado;
					return true;
				});
			}
			case "corten" -> {
				return enHilo(() -> {
					if (plano != null) {
						plano.recoger();
					}
					plano = null;
					return true;
				});
			}
			case "parar" -> {
				CompletableFuture<Void> f = new CompletableFuture<>();
				servidor.execute(() -> parar = f);
				f.get(20, TimeUnit.SECONDS);
				return true;
			}
			case "soltar" -> {
				Reloj.soltar();
				LockSupport.unpark(servidor.getRunningThread());
				return true;
			}
			default -> throw new IllegalArgumentException("¿" + o + "?");
		}
	}

	static boolean rueda(Plano p) {
		return plano == p;
	}

	static boolean quedan() {
		return plano != null && plano.o.has("cadaver");
	}

	private static final java.util.regex.Pattern SITIO = java.util.regex.Pattern.compile("^(?:setblock|fill|summon \\S+) (-?\\d+)(?:\\.\\d+)? -?\\d+(?:\\.\\d+)? (-?\\d+)(?:\\.\\d+)?(?: (-?\\d+) -?\\d+ (-?\\d+) )?");

	/** «setblock» y «fill» fallan si nadie ha cargado antes ese terreno. */
	private static void cargar(String orden) {
		java.util.regex.Matcher m = SITIO.matcher(orden);
		if (!m.find()) {
			return;
		}
		int x = Integer.parseInt(m.group(1)) >> 4, z = Integer.parseInt(m.group(2)) >> 4;
		int x2 = m.group(3) == null ? x : Integer.parseInt(m.group(3)) >> 4, z2 = m.group(4) == null ? z : Integer.parseInt(m.group(4)) >> 4;
		for (int i = Math.min(x, x2); i <= Math.max(x, x2); i++) {
			for (int k = Math.min(z, z2); k <= Math.max(z, z2); k++) {
				servidor.overworld().getChunk(i, k);
			}
		}
	}

	private static <T> T enHilo(java.util.concurrent.Callable<T> c) throws Exception {
		CompletableFuture<T> f = new CompletableFuture<>();
		servidor.execute(() -> {
			try {
				f.complete(c.call());
			} catch (Throwable e) {
				f.completeExceptionally(e);
			}
		});
		LockSupport.unpark(servidor.getRunningThread());
		return f.get(120, TimeUnit.SECONDS);
	}

	static String mandar(String orden) {
		StringBuilder r = new StringBuilder();
		servidor.getCommands().performPrefixedCommand(servidor.createCommandSourceStack().withSource(new CommandSource() {
			@Override
			public void sendSystemMessage(Component m) {
				r.append(m.getString()).append('\n');
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		}), orden);
		return r.toString().strip();
	}

	/** Un plano en marcha. */
	static final class Plano {
		static Plano preparado;
		final Map<String, Actor> actores = new HashMap<>();
		private final JsonObject o;
		private final double antes;
		final ServerLevel mundo;
		int tick;
		private final Deque<JsonObject> sucesos = new ArrayDeque<>();
		private final List<Casa> casas = new ArrayList<>();

		Plano(JsonObject o) {
			this.o = o;
			antes = o.has("antes") ? o.get("antes").getAsDouble() : 1;
			String m = o.has("mundo") ? o.get("mundo").getAsString() : "minecraft:overworld";
			mundo = servidor.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(m)));
			if (o.has("sucesos")) {
				List<JsonObject> l = new ArrayList<>();
				o.getAsJsonArray("sucesos").forEach(e -> l.add(e.getAsJsonObject()));
				l.sort((a, b) -> Double.compare(a.get("t").getAsDouble(), b.get("t").getAsDouble()));
				sucesos.addAll(l);
			}
		}

		double t() {
			return tick / 20.0 - antes;
		}

		void preparar() throws Exception {
			preparado = this;
			if (o.has("actores")) {
				int i = 0;
				for (JsonElement e : o.getAsJsonArray("actores")) {
					JsonObject d = e.getAsJsonObject();
					String nombre = d.get("nombre").getAsString();
					Actor a = REPARTO.get(nombre);
					if (a == null || a.isRemoved() || !a.isAlive()) {
						if (a != null && !a.isRemoved()) {
							a = resucitar(a);
						} else {
							a = Actor.crear(servidor, nombre);
						}
						REPARTO.put(nombre, a);
					}
					vestir(a, d);
					a.papel = new Papel(this, d, 1000 + 77 * i++);
					actores.put(nombre, a);
				}
			}
			if (o.has("casas")) {
				for (JsonElement e : o.getAsJsonArray("casas")) {
					casas.add(new Casa(this, e.getAsJsonObject()));
				}
			}
		}

		private static Actor resucitar(Actor a) {
			a.setHealth(a.getMaxHealth());
			a.deathTime = 0;
			servidor.getPlayerList().remove(a);
			return Actor.crear(servidor, a.getGameProfile().name());
		}

		private void vestir(Actor a, JsonObject d) {
			a.papel = null;
			a.getInventory().clearContent();
			a.removeAllEffects();
			a.setHealth(a.getMaxHealth());
			a.getFoodData().setFoodLevel(20);
			a.clearFire();
			a.setNoGravity(false);
			a.setSprinting(false);
			a.setShiftKeyDown(false);
			a.stopUsingItem();
			a.setGameMode("creativo".equals(d.has("modo") ? d.get("modo").getAsString() : "") ? GameType.CREATIVE : GameType.SURVIVAL);
			JsonArray p = d.getAsJsonArray("p");
			a.llevar(mundo, p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble(), d.has("yaw") ? d.get("yaw").getAsFloat() : 0, d.has("pitch") ? d.get("pitch").getAsFloat() : 0);
			if (d.has("equipo")) {
				for (Map.Entry<String, JsonElement> e : d.getAsJsonObject("equipo").entrySet()) {
					ItemStack i = objeto(e.getValue().getAsString());
					switch (e.getKey()) {
						case "mano" -> a.setItemSlot(EquipmentSlot.MAINHAND, i);
						case "otra" -> a.setItemSlot(EquipmentSlot.OFFHAND, i);
						case "casco" -> a.setItemSlot(EquipmentSlot.HEAD, i);
						case "peto" -> a.setItemSlot(EquipmentSlot.CHEST, i);
						case "pantalon" -> a.setItemSlot(EquipmentSlot.LEGS, i);
						case "botas" -> a.setItemSlot(EquipmentSlot.FEET, i);
						default -> a.getInventory().add(i);
					}
				}
			}
			if (d.has("vida")) {
				a.setHealth(d.get("vida").getAsFloat());
			}
		}

		ItemStack objeto(String s) {
			if (s.isEmpty() || s.equals("nada")) {
				return ItemStack.EMPTY;
			}
			try {
				int n = 1, x = s.lastIndexOf(" x");
				if (x > 0) {
					n = Integer.parseInt(s.substring(x + 2));
					s = s.substring(0, x);
				}
				return new ItemParser(servidor.registryAccess()).parse(new com.mojang.brigadier.StringReader(s)).createItemStack(n);
			} catch (Exception e) {
				throw new IllegalArgumentException("Objeto " + s, e);
			}
		}

		BlockState bloque(String s) {
			try {
				return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, s, false).blockState();
			} catch (Exception e) {
				throw new IllegalArgumentException("Bloque " + s, e);
			}
		}

		void poner(BlockPos b, String s, Entity quien) {
			BlockState e = bloque(s);
			mundo.setBlock(b, e, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			sonar(b, e.getSoundType(), quien);
		}

		void sonar(BlockPos b, SoundType s, Entity quien) {
			mundo.playSound(null, b, s.getPlaceSound(), SoundSource.BLOCKS, (s.getVolume() + 1) / 2, s.getPitch() * 0.8f);
		}

		Entity quien(String nombre) {
			Actor a = actores.get(nombre);
			if (a != null) {
				return a;
			}
			for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
				if (nombre.equals("@camara") ? !(j instanceof Actor) : j.getGameProfile().name().equals(nombre)) {
					return j;
				}
			}
			if (nombre.startsWith("#")) {
				List<? extends Entity> l = mundo.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Entity.class), e -> e.entityTags().contains(nombre.substring(1)));
				return l.isEmpty() ? null : l.getFirst();
			}
			return null;
		}

		void antes() {
			while (!sucesos.isEmpty() && sucesos.peek().get("t").getAsDouble() <= t() + 1e-6) {
				JsonObject s = sucesos.poll();
				if (Propio.hacer(servidor, s)) {
					continue;
				}
				String r = mandar(s.get("cmd").getAsString());
				if (s.has("ver")) {
					LOG.info("{} -> {}", s.get("cmd").getAsString(), r);
				}
			}
			casas.forEach(Casa::tick);
		}

		void recoger() {
			for (Actor a : actores.values()) {
				a.papel = null;
				if (a.isAlive()) {
					a.setGameMode(GameType.SPECTATOR);
					a.llevar(servidor.overworld(), 0, 300, 0, 0, 0);
				}
			}
			casas.forEach(Casa::recoger);
		}
	}

	/** Una construcción que se levanta sola: cada bloque baja del cielo y encaja en su sitio. */
	static final class Casa {
		private record Pieza(BlockPos sitio, BlockState bloque, int sale) {
		}

		private static final int CAIDA = 7;
		private final Plano plano;
		private final List<Pieza> piezas = new ArrayList<>();
		private final Map<BlockPos, BlockState> tapado = new LinkedHashMap<>();
		private final Deque<Pieza> cayendo = new ArrayDeque<>();
		private final Map<Pieza, Display.BlockDisplay> dibujos = new HashMap<>();
		private int siguiente;
		private int pares;

		Casa(Plano plano, JsonObject o) throws IOException {
			this.plano = plano;
			JsonArray e = o.getAsJsonArray("esquina");
			BlockPos esquina = new BlockPos(e.get(0).getAsInt(), e.get(1).getAsInt(), e.get(2).getAsInt());
			JsonObject dibujo = JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("rodaje/casas", o.get("casa").getAsString() + ".json"))).getAsJsonObject();
			double desde = o.get("t").getAsDouble(), dura = o.get("dura").getAsDouble();
			if (dibujo.has("limpiar")) {
				for (JsonElement x : dibujo.getAsJsonArray("limpiar")) {
					JsonArray q = x.getAsJsonArray();
					plano.mundo.setBlock(esquina.offset(q.get(0).getAsInt(), q.get(1).getAsInt(), q.get(2).getAsInt()), plano.bloque(q.get(3).getAsString()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
			JsonArray l = dibujo.getAsJsonArray("bloques");
			double tope = l.size();
			for (int i = 0; i < l.size(); i++) {
				JsonArray q = l.get(i).getAsJsonArray();
				int sale = (int) Math.round((desde + plano.antes + dura * i / tope) * 20) - CAIDA;
				piezas.add(new Pieza(esquina.offset(q.get(0).getAsInt(), q.get(1).getAsInt(), q.get(2).getAsInt()), plano.bloque(q.get(3).getAsString()), sale));
			}
		}

		void tick() {
			while (!cayendo.isEmpty() && cayendo.peek().sale + CAIDA <= plano.tick) {
				Pieza p = cayendo.poll();
				plano.mundo.setBlock(p.sitio, p.bloque, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				if (pares++ % 4 == 0) {
					plano.sonar(p.sitio, p.bloque.getSoundType(), null);
				}
				Display.BlockDisplay d = dibujos.remove(p);
				if (d != null) {
					d.discard();
				}
			}
			while (siguiente < piezas.size() && piezas.get(siguiente).sale <= plano.tick) {
				Pieza p = piezas.get(siguiente++);
				cayendo.add(p);
				Display.BlockDisplay d = EntityTypes.BLOCK_DISPLAY.create(plano.mundo, EntitySpawnReason.COMMAND);
				d.setPos(p.sitio.getX(), p.sitio.getY(), p.sitio.getZ());
				((PantallaBloqueAcceso) d).rodaje$bloque(p.bloque);
				PantallaAcceso f = (PantallaAcceso) d;
				f.rodaje$alcance(8);
				f.rodaje$forma(forma(0));
				plano.mundo.addFreshEntity(d);
				dibujos.put(p, d);
			}
			// Un tick después de aparecer empieza a bajar: si no, el cliente no ve de dónde sale.
			for (Pieza p : cayendo) {
				if (plano.tick == p.sale + 1) {
					PantallaAcceso f = (PantallaAcceso) dibujos.get(p);
					f.rodaje$retraso(0);
					f.rodaje$duracion(CAIDA - 2);
					f.rodaje$forma(forma(1));
				}
			}
		}

		private static Transformation forma(int fin) {
			float s = fin == 1 ? 1 : 0.05f, c = (1 - s) / 2;
			return new Transformation(new Vector3f(c, fin == 1 ? 0 : 3.2f, c), new Quaternionf().rotateY(0), new Vector3f(s, s, s), new Quaternionf());
		}

		void recoger() {
			dibujos.values().forEach(Entity::discard);
			dibujos.clear();
			cayendo.clear();
		}
	}
}
